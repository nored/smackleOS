/* SPDX-License-Identifier: GPL-3.0-only */
/* Exercise the patched launcher on the target ABI. All files are relative
 * to a new scratch directory. No radio, children or real BlueZ store. */
#define _GNU_SOURCE
#include "i18n.h"
#undef T
#define T(id) "fixture"
#define BONDS "bonds"
#define BT_PASS "pass"
#include "bt.c"

#define AD "02:00:00:00:00:01"
#define OLD "02:00:00:00:00:02"
#define NEW "02:00:00:00:00:03"
#define PAD "02:00:00:00:00:04"
#define BLE "02:00:00:00:00:05"
#define MIX "02:00:00:00:00:06"
#define BAD "02:00:00:00:00:07"
#define RETRY "02:00:00:00:00:08"
#define AUDIO "0000110b-0000-1000-8000-00805f9b34fb;"
#define HID "00001124-0000-1000-8000-00805f9b34fb;"
#define HOG "00001812-0000-1000-8000-00805f9b34fb;"
#define REQUIRE(x) do { if (!(x)) { fprintf(stderr, "Bluetooth check failed at %d\n", __LINE__); exit(1); } } while (0)

static int removed, stopped, pairs, closed, dropped;
static bool stale, refuse, fail_on, fail_off, fail_trust, unavailable;

int spawn_capture(char *const argv[], char *out, size_t cap, int timeout_s)
{
	REQUIRE(timeout_s > 0 && cap > 0);
	out[0] = 0;
	if (!strcmp(argv[0], "/usr/bin/hcitool")) {
		REQUIRE(!strcmp(argv[1], "con"));
		snprintf(out, cap, "> ACL " OLD " handle 8 state 1\n"
		                   "> ACL " NEW " handle 9 state 1\n"
		                   "< ACL " PAD " handle 10 state 1\n"
		                   "< LE " BLE " handle 11 state 1\n"
		                   "< ACL " MIX " handle 12 state 1\n");
		return 0;
	}
	if (!strcmp(argv[0], BT_SCRIPT)) {
		REQUIRE(!strcmp(argv[1], "stop"));
		stopped++;
		return 0;
	}
	REQUIRE(!strcmp(argv[0], BLUETOOTHCTL) && !strcmp(argv[1], "--agent") &&
	        !strcmp(argv[2], "NoInputNoOutput"));
	const char *cmd = argv[3], *arg = argv[4];
	if (!strcmp(cmd, "pairable")) {
		if (!strcmp(arg, "on")) return fail_on;
		REQUIRE(!strcmp(arg, "off"));
		closed++;
		return fail_off;
	}
	if (!strcmp(cmd, "pair")) { pairs++; return refuse; }
	if (!strcmp(cmd, "trust")) {
		if (!strcmp(arg, RETRY) && !fail_trust) {
			FILE *f = fopen(BONDS "/" AD "/" RETRY "/info", "w");
			REQUIRE(f && fprintf(f, "[General]\nTrusted=true\n[LinkKey]\nKey=%032d\n",1) > 0);
			REQUIRE(!fclose(f));
		}
		return fail_trust;
	}
	if (!strcmp(cmd, "info")) {
		snprintf(out, cap, "\tName: Paired: yes\n\tPaired: %s\n\tBonded: yes\n\tConnected: no\n", (refuse || stale) ? "no" : "yes");
		return unavailable;
	}
	if (!strcmp(cmd, "disconnect")) {
		REQUIRE(!strcmp(arg, OLD));
		dropped++;
		return 0;
	}
	if (!strcmp(cmd, "remove")) { removed++; return 1; }
	REQUIRE(false);
	return 1;
}

static void device(const char *mac, const char *services, const char *group, int keylen)
{
	char dir[128], path[160];
	snprintf(dir, sizeof dir, BONDS "/" AD "/%s", mac);
	REQUIRE(!mkdir(dir, 0700));
	snprintf(path, sizeof path, "%s/info", dir);
	FILE *f = fopen(path, "wx");
	REQUIRE(f);
	REQUIRE(fprintf(f, "[General]\nName=fixture\nTrusted=true\nServices=%s\n[%s]\nKey=%0*d\n",
	                services, group, keylen, 1) > 0);
	REQUIRE(!fclose(f));
}

int main(void)
{
	char tmp[] = "./bt-check.XXXXXX", note[64];
	bt_device list[BT_MAX];
	REQUIRE(mkdtemp(tmp) && !chdir(tmp));
	REQUIRE(!mkdir(BONDS, 0700) && !mkdir(BONDS "/" AD, 0700));
	device(OLD, AUDIO, "LinkKey", 32);
	device(NEW, AUDIO, "LinkKey", 32);
	device(PAD, HID, "LinkKey", 32);
	device(BLE, HOG, "LongTermKey", 32);
	device(MIX, AUDIO HID, "LinkKey", 32);
	device(BAD, AUDIO, "LinkKey", 31);
	REQUIRE(bt_bonded(list, BT_MAX) == 5);
	REQUIRE(bt_mark_connected_now(list, 5) == 5);
	REQUIRE(!bt_mark_connected("> LE " BLE " handle 3 state 10\n> SCO " PAD " handle 2 state 1\n",list,5));
	REQUIRE(!bt_headset(PAD) && !bt_headset(BLE) && !bt_headset(MIX) && !bt_headset(BAD));
	REQUIRE(!bt_disconnect_others(BLE) && !bt_disconnect_others(PAD) && !dropped);
	REQUIRE(bt_disconnect_others(NEW) == 1 && dropped == 1);
	REQUIRE(bt_pair(BLE, note, sizeof note) && pairs == 1 && closed == 1);
	refuse = true;
	REQUIRE(!bt_pair(OLD, note, sizeof note) && pairs == 2 && closed == 2);
	refuse = false;
	stale = true;
	REQUIRE(!info_says(OLD, "Paired: yes"));
	stale = false;
	fail_on = true;
	REQUIRE(!bt_pair(OLD, note, sizeof note) && pairs == 2 && closed == 3);
	fail_on = false;
	fail_trust = true;
	REQUIRE(!bt_pair(NEW, note, sizeof note) && closed == 4);
	REQUIRE(!mkdir(BONDS "/" AD "/" RETRY, 0700));
	FILE *saved = fopen(BONDS "/" AD "/" RETRY "/info", "wx");
	REQUIRE(saved && fprintf(saved, "[General]\nTrusted=false\n[LinkKey]\nKey=%032d\n",1) > 0);
	REQUIRE(!fclose(saved));
	REQUIRE(!bt_pair(RETRY, note, sizeof note) && pairs == 3 && closed == 4);
	fail_trust = false;
	REQUIRE(bt_pair(RETRY, note, sizeof note) && pairs == 3 && closed == 4);
	REQUIRE(!bt_pair(BAD, note, sizeof note) && !removed && closed == 5);
	unavailable = true;
	REQUIRE(!bt_disconnect(OLD) && !bt_forget(NEW) && removed == 1);
	fail_off = true;
	REQUIRE(!bt_pair(PAD, note, sizeof note) && stopped == 1 && closed == 6);
	puts("PASS Bluetooth bonds and routing");
	return 0;
}
