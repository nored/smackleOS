// SPDX-License-Identifier: MIT
// macOS host. Fixed OEM service loaders in RAM. No flash write dispatcher.
#define USE_LIBUSB 1
#define LIBUSB_DETACH 0
#include "framing.h"
#include <CommonCrypto/CommonDigest.h>
#include <unistd.h>
#include <sys/stat.h>
#include <time.h>

enum { window = 4194304, step = 4096 };
static uint8_t stock1[60068], stock2[895364];

static void verified_input(uint8_t *bytes, size_t count, const char *expected)
{
    uint8_t digest[CC_SHA256_DIGEST_LENGTH];
    char s[2 * sizeof(digest) + 1];
    if (fread(bytes, 1, count, stdin) != count) ERR_EXIT("Missing OEM loader\n");
    CC_SHA256(bytes, (CC_LONG)count, digest);
    for (size_t i = 0; i < sizeof(digest); i++) snprintf(s + 2*i, 3, "%02x", digest[i]);
    if (strcmp(s, expected)) ERR_EXIT("Unexpected OEM loader\n");
}

static libusb_device_handle *single_port(int claim, int *seen)
{
    static int last_rev = -1;
    libusb_device **list, *match = NULL;
    libusb_device_handle *port = NULL;
    ssize_t n = libusb_get_device_list(NULL, &list);
    if (n < 0) ERR_EXIT("USB inventory failed\n");
    for (ssize_t i = 0; i < n; i++) {
        struct libusb_device_descriptor d;
        if (libusb_get_device_descriptor(list[i], &d)) ERR_EXIT("Cannot identify a USB device\n");
        if (d.idVendor != 0x1782 || d.idProduct != 0x4d00) continue;
        if (match) ERR_EXIT("Ambiguous download port\n");
        match = list[i];
    }
    if (claim && match) {
        struct libusb_device_descriptor d;
        if (libusb_get_device_descriptor(match, &d)) ERR_EXIT("Lost port\n");
        if (last_rev != d.bcdDevice) {
            fprintf(stderr, "Download ID revision %04x class %02x\n", d.bcdDevice, d.bDeviceClass);
            last_rev = d.bcdDevice;
        }
        // Stock U-Boot's Gadget Serial presents the same vendor/product ID.
        if ((d.bcdDevice & 0xff00) != 0x2400 && d.bDeviceClass == 0) {
            if (libusb_open(match, &port)) ERR_EXIT("Cannot open USB port\n");
        }
    } else if (!match) last_rev = -1;
    if (seen) *seen = match != NULL;
    if (!claim && !seen) puts(match ? "One download port visible" : "No download port visible");
    libusb_free_device_list(list, 1);
    return port;
}

static void version(spdio_t *io, int width)
{
    const char *stage = width == 1 ? "ROM" : "FDL1";
    for (int attempt = 1; ; attempt++) {
        fprintf(stderr, "%s version request %d\n", stage, attempt);
        encode_msg(io, BSL_CMD_CHECK_BAUD, NULL, width);
        send_msg(io);
        if (recv_msg(io)) break;
        if (attempt == (width == 1 ? 3 : 10)) ERR_EXIT("%s not responding\n",stage);
    }
    if (recv_type(io) != BSL_REP_VER || io->raw_len <= 6)
        ERR_EXIT("%s unexpected response %04x length %d\n", stage, recv_type(io), io->raw_len);
    if (width == 1 && (io->raw_len < 10 || memcmp(io->raw_buf + 4, "SPRD", 4)))
        ERR_EXIT("Unrecognized ROM version\n");
    static const char stock[] = "Spreadtrum Boot Block version 1.1";
    if (width == 4 && (io->raw_len < (int)sizeof(stock)+5 ||
                       memcmp(io->raw_buf + 4, stock, sizeof(stock)-1)))
        ERR_EXIT("Unexpected FDL1 version\n");
    fprintf(stderr,"%s version received\n", stage);
    encode_msg(io, BSL_CMD_CONNECT, NULL, 0);
    send_and_check(io);
}

static void stock_session(spdio_t *io)
{
    if (libusb_control_transfer(io->dev_handle, 0x21, 34, 0x601, 0, NULL, 0, 1000))
        ERR_EXIT("Unexpected port handshake\n");
    version(io, 1);
    fprintf(stderr, "Sending verified FDL1 to RAM\n");
    send_buf(io, 0x5500, 1, 528, stock1, sizeof stock1);
    encode_msg(io, BSL_CMD_EXEC_DATA, NULL, 0);
    send_and_check(io);
    io->flags = FLAGS_TRANSCODE;
    version(io, 4);
    fprintf(stderr, "Sending verified FDL2 to RAM\n");
    send_buf(io, 0x9efffe00, 1, 528, stock2, sizeof stock2);
    encode_msg(io, BSL_CMD_EXEC_DATA, NULL, 0);
    send_msg(io);
    if (!recv_msg_timeout(io, 15000)) ERR_EXIT("No response from service loader\n");
    int type = recv_type(io);
    if (type != BSL_REP_ACK && type != BSL_REP_INCOMPATIBLE_PARTITION)
        ERR_EXIT("Service loader unavailable (%x)\n", type);
    if (type == BSL_REP_INCOMPATIBLE_PARTITION)
        fprintf(stderr, "Service loader reported incompatible partition at startup\n");
}

static void read_area(spdio_t *io, unsigned index)
{
    const char *name = index ? "splloader_bak" : "splloader";
    fprintf(stderr, "Reading %s\n", name);
    uint8_t select[76] = {0};
    for (size_t i = 0; name[i]; i++) select[2*i] = name[i];
    uint32_t count = window;
    WRITE32_LE(select + 72, count);
    encode_msg(io, BSL_CMD_READ_START, select, sizeof select);
    send_and_check(io);
    for (unsigned off = 0; off < window; off += step) {
        uint8_t request[8];
        WRITE32_LE(request, step);
        WRITE32_LE(request + 4, off);
        encode_msg(io, BSL_CMD_READ_MIDST, request, sizeof request);
        send_msg(io);
        if (!recv_msg_timeout(io, 4000) || recv_type(io) != BSL_REP_READ_FLASH ||
                READ16_BE(io->raw_buf + 2) != step || io->raw_len != step + 6)
            ERR_EXIT("Incomplete boot-area response at %u\n", off);
        if (fwrite(io->raw_buf + 4, 1, step, stdout) != step) ERR_EXIT("Short output\n");
    }
    encode_msg(io, BSL_CMD_READ_END, NULL, 0);
    send_and_check(io);
}

int main(int argc, char **argv)
{
    if (argc != 2) return 2;
    if (!strcmp(argv[1], "inventory")) {
        if (libusb_init(NULL)) return 1;
        single_port(0, NULL);
        libusb_exit(NULL);
        return 0;
    }
    if (!strcmp(argv[1], "version")) {
        if (libusb_init(NULL)) return 1;
        libusb_device_handle *h = single_port(1, NULL);
        if (!h) ERR_EXIT("No port\n");
        spdio_t *io = spdio_init(h, FLAGS_TRANSCODE | FLAGS_CRC16);
        fprintf(stderr, "Bulk IN %02x OUT %02x sizes %d %d\n", io->endp_in,
                io->endp_out, io->endp_in_blk, io->endp_out_blk);
        if (libusb_control_transfer(h, 0x21, 34, 0x601, 0, NULL, 0, 1000))
            ERR_EXIT("Port handshake failed\n");
        usleep(100000);
        encode_msg(io, BSL_CMD_CHECK_BAUD, NULL, 1);
        send_msg(io);
        if (!recv_msg_timeout(io, 2000)) ERR_EXIT("No version response\n");
        fprintf(stderr, "Version check response %04x length %d\n", recv_type(io), io->raw_len);
        spdio_free(io);
        libusb_exit(NULL);
        return 0;
    }
    if (strcmp(argv[1],"check") && strcmp(argv[1],"read-pair") &&
        strcmp(argv[1],"rescan")) return 2;
    verified_input(stock1, sizeof stock1, "367f85f177e17b5568677f18da047e6f9bf320804591dd5e5ab32f9bee03ec43");
    verified_input(stock2, sizeof stock2, "8ee9dde679aeb0e6b3cf065bcc790364aa6b2b53535124716c56a0bef777ce7c");
    if (getc(stdin) != EOF || ferror(stdin)) return 1;
    if (!strcmp(argv[1],"check")) return 0;
    struct stat dest;
    if (fstat(STDOUT_FILENO, &dest) || !S_ISFIFO(dest.st_mode)) return 2;
    if (libusb_init(NULL)) return 1;
    libusb_device_handle *port = NULL;
    for (int i = 0; i < 3000 && strcmp(argv[1],"rescan"); i++) {
        int present;
        single_port(0, &present);
        if (!present) break;
        if (!i) fprintf(stderr, "Waiting for a fresh connection\n");
        if (i == 2999) ERR_EXIT("Previous device still connected\n");
        usleep(100000);
    }
    fprintf(stderr, "Waiting for download mode\n");
    for (int i = 0; i < (!strcmp(argv[1],"rescan") ? 1000 : 60000) && !port; i++) {
        port = single_port(1, NULL);
        if (!port) usleep(5000);
    }
    if (!port) ERR_EXIT("No USB download port\n");
    spdio_t *io = spdio_init(port, FLAGS_TRANSCODE | FLAGS_CRC16);
    stock_session(io);
    read_area(io, 0);
    read_area(io, 1);
    spdio_free(io);
    libusb_exit(NULL);
    return fflush(stdout) ? 1 : 0;
}
