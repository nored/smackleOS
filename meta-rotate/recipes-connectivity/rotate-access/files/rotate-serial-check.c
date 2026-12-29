// SPDX-License-Identifier: MIT
// Headless G4 test. Use a disposable PTY and never enter the login path.
#define main unused_console_entry
#include "rotate-serial.c"
#undef main
#include <pty.h>
#include <stdio.h>
#include <stdlib.h>

#define CHECK(test) do { if (!(test)) { fprintf(stderr, "serial check at %d\n", __LINE__); exit(1); } } while (0)
int main(void)
{
    int host, dev;
    struct termios state;
    static const char packet[] = "AT\r\n\005SS\005SSH!SSH-2.0-test\r\n\000\003\023\377";
    static const char payload[] = "SSH-2.0-test\r\n\000\003\023\377";
    char out[sizeof(payload) - 1];
    size_t n = 0;
    alarm(5);
    CHECK(!openpty(&host, &dev, NULL, NULL, NULL));
    CHECK(!prepare_line(dev));
    CHECK(!tcgetattr(dev, &state));
    CHECK(!(state.c_lflag & (ISIG | ICANON | ECHO)));
    CHECK(!(state.c_iflag & (ICRNL | IXON | IXOFF)));
    CHECK(!(state.c_oflag & OPOST));
    CHECK(write(host, packet, sizeof(packet)-1) == (ssize_t)sizeof(packet)-1);
    CHECK(!wake_request(dev));
    while (n < sizeof(out)) {
        ssize_t got = read(dev, out + n, sizeof(out)-n);
        CHECK(got > 0);
        n += got;
    }
    CHECK(!memcmp(out, payload, sizeof(out)));
    close(host);
    CHECK(wake_request(dev) < 0);
    close(dev);
    puts("PASS raw USB serial transport");
    return 0;
}
