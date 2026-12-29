// SPDX-License-Identifier: MIT
// Test-only adapter. No device discovery or USB operations.
#include <assert.h>
#include <libusb-1.0/libusb.h>
static int fake_transfer(libusb_device_handle *, unsigned char, unsigned char *, int, int *, unsigned);
static int fake_control(libusb_device_handle *, uint8_t, uint8_t, uint16_t, uint16_t, unsigned char *, uint16_t, unsigned);
#define libusb_bulk_transfer fake_transfer
#define libusb_control_transfer fake_control
#define main unused_reader_entry
#include "stock-reader.c"
#undef main

static uint8_t in[32768], frame[32768], answer[8192];
static int left, cursor, phase, captured;
static unsigned off, loaded;
static int fake_control(libusb_device_handle *h, uint8_t req, uint8_t cmd, uint16_t v, uint16_t i,
                        unsigned char *p, uint16_t size, unsigned wait)
{
    assert(!h && req == 0x21 && cmd == 34 && v == 0x601 && !i && !p && !size && wait);
    return 0;
}

static int fake_transfer(libusb_device_handle *h, unsigned char ep, unsigned char *buf,
                         int len, int *done, unsigned wait)
{
    assert(!h && wait);
    if (ep == 0x81) {
        assert(left > 0);
        if (len > 251) len = 251;
        *done = left < len ? left : len;
        memcpy(buf, in + cursor, *done);
        cursor += *done;
        left -= *done;
        return 0;
    }
    assert(ep == 2 && !left && len > 0);
    *done = len;
    int type = BSL_REP_ACK, n = 0, prev = phase;
    if (phase == 0 || phase == 5) {
        assert(len == (phase == 0 ? 1 : 4));
        for (int j = 0; j < len; j++) assert(buf[j] == 0x7e);
        type = BSL_REP_VER;
        const char *version = phase ? "Spreadtrum Boot Block version 1.1" : "SPRD4";
        n = strlen(version)+1;
        memcpy(answer, version, n);
        phase++;
    } else {
        assert(buf[0] == 0x7e && buf[len-1] == 0x7e);
        int k = 0;
        for (int j = 1; j < len-1; j++)
            frame[k++] = buf[j] == 0x7d ? (buf[++j] ^ 0x20) : buf[j];
        unsigned code = READ16_BE(frame), size = READ16_BE(frame+2);
        assert(k == (int)size + 6);
        uint8_t *p = frame + 4;
        if (phase < 10) {
            unsigned total = phase < 5 ? sizeof(stock1) : sizeof(stock2);
            uint8_t *stock = phase < 5 ? stock1 : stock2;
            if (phase % 5 == 1) {
                assert(code == 0 && !size);
                phase++;
            } else if (phase % 5 == 2) {
                uint32_t address = phase < 5 ? 0x5500 : 0x9efffe00;
                uint8_t expected[8];
                WRITE32_BE(expected, address);
                WRITE32_BE(expected+4, total);
                assert(code == 1 && size == 8 && !memcmp(p, expected, 8));
                loaded = 0;
                phase++;
            } else if (phase % 5 == 3 && code == 2) {
                assert(size && size <= 528 && loaded+size <= total);
                assert(!memcmp(p, stock+loaded, size));
                loaded += size;
            } else if (phase % 5 == 3) {
                assert(code == 3 && loaded == total && !size);
                phase++;
            } else {
                assert(code == 4 && !size);
                phase++;
            }
        } else if (phase == 10) {
            const char *name = captured ? "splloader_bak" : "splloader";
            assert(code == 0x10 && size == 76 && captured < 2);
            for (int j = 0; j < 72; j++)
                assert(p[j] == (j%2 || (size_t)j/2 >= strlen(name) ? 0 : name[j/2]));
            assert(READ32_LE(p+72) == window);
            off = 0;
            phase++;
        } else if (phase == 11) {
            assert(code == 0x11 && size == 8 && READ32_LE(p) == step);
            assert((unsigned)READ32_LE(p+4) == off && off < window);
            n = getenv("SIM_SHORT") ? step-2 : step;
            type = 0x93;
            memset(answer, captured ? 0x7d : 0x7e, n);
            if (!off) memcpy(answer,"DHTB",4);
            off += step;
            if (off == window) phase++;
        } else {
            assert(code == 0x12 && !size);
            captured++;
            phase = 10;
        }
    }
    spdio_t sim = {0};
    sim.raw_buf = frame;
    sim.enc_buf = in;
    sim.flags = FLAGS_TRANSCODE | (prev < 5 ? FLAGS_CRC16 : 0);
    encode_msg(&sim, type, answer, n);
    cursor = 0;
    left = sim.enc_len;
    if (getenv("SIM_BAD_CRC") && prev == 11) in[8] ^= 1;
    return 0;
}

int main(void)
{
    spdio_t bus = {0};
    uint8_t raw[65542], enc[131086], rx[RECV_BUF_LEN];
    bus.recv_buf = rx;
    bus.enc_buf = enc;
    bus.raw_buf = raw;
    bus.flags = FLAGS_TRANSCODE | FLAGS_CRC16;
    bus.endp_in = 0x81;
    bus.endp_out = 2;
    bus.timeout = 1000;
    memset(stock1, 0x7d, sizeof stock1);
    memset(stock2, 0x7e, sizeof stock2);
    stock_session(&bus);
    read_area(&bus, 0);
    read_area(&bus, 1);
    assert(captured == 2 && !left);
    return 0;
}
