/* SPDX-License-Identifier: GPL-3.0-only */
#include "rotate-timing.h"

/* G4 uses the launcher's own database, option resolver and RUN serializer.
 * A private temporary database is reopened to check persistence. */
static int rotate_timing_check(const char *path)
{
	char device[] = "/tmp/rotate-timing.XXXXXX";
	char keys[1536];
	const char *file = "A (1).zip";
	int status = 1, pace = 0, skip = 0;
	systems_cfg *cfg = calloc(1, sizeof *cfg);
	int fd = mkstemp(device);

	if (fd < 0) { free(cfg); return 1; }
	close(fd);
	if (!cfg || !cfg_load_systems(path, cfg) || !db_init(device, ":memory:", NULL)) goto out;
	for (int k = 0; k < cfg->count; k++) {
		const system_cfg *s = &cfg->systems[k];
		bool dual = two_screens(s);

		if (s->pace[0]) {
			pace++;
			if (strcmp(rotate_game_pace(s, file), "smooth") ||
			    rotate_game_option(s, file, false, -1) != 2) goto out;
			db_shutdown();
			if (!db_init(device, ":memory:", NULL) ||
			    strcmp(rotate_game_pace(s, file), "exact") ||
			    strcmp(rotate_game_pace(s, "B.zip"), "smooth")) goto out;
			cfg_game_keys_at(s, dual, rotate_game_pace(s, file), 50, false, keys, sizeof keys);
			if (!strstr(keys, "pace=exact") || !strstr(keys, "rumble=50")) goto out;
			if (rotate_game_option(s, file, false, 1) != 0 ||
			    strcmp(rotate_game_pace(s, file), "smooth")) goto out;
		}
		if (dual || s->late_skip) {
			skip++;
			if (rotate_game_option(s, file, true, 0)) goto out;
			cfg_game_keys_at(s, dual, rotate_game_pace(s, file), 100, false, keys, sizeof keys);
			if (strstr(keys, "frameskip=") || !!strstr(keys, "screens=2") != dual) goto out;
			if (!rotate_game_option(s, file, true, 1) ||
			    rotate_game_option(s, "B.zip", true, 0)) goto out;
			cfg_game_keys_at(s, dual, rotate_game_pace(s, file), 100,
			                 rotate_game_option(s, file, true, 0), keys, sizeof keys);
			if (!strstr(keys, "frameskip=late") || !!strstr(keys, "screens=2") != dual ||
			    rotate_game_option(s, file, true, -1)) goto out;
		}
	}
	status = pace != 5 || skip != 2;
out:
	db_shutdown();
	unlink(device);
	free(cfg);
	return status;
}
