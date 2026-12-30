/* SPDX-License-Identifier: MIT */
#include "rotate-cartdata.h"
#include <cstdlib>

static ssize_t full(int fd, const void *buf, size_t count)
{
    if (count == 520) return write(fd, buf, 25);
    errno = ENOSPC;
    return -1;
}

int main()
{
    char dir[] = "./rotate-cart-XXXXXX";
    if (!mkdtemp(dir)) return 1;
    std::string old, next, readback;
    for (int i = 0; i < 8; ++i) {
        old += std::string(64, '0') + "\n";
        next += std::string(64, 'a') + "\n";
    }
    rotate_cart::Binding resume;
    if (!resume.parse("game-3|game_2|b|a:" + old) || resume.count != 4 ||
        resume.keys[0] != "game-3" || resume.base != old ||
        !rotate_cart::Binding().parse("") || !rotate_cart::Binding().parse("a:")) return 1;
    for (auto bad : {":", "a", "a|a:", "a||b:", "a|b|c|d|e:", "a:123", "../x:", "A:"})
        if (rotate_cart::Binding().parse(bad)) return 1;
    if (rotate_cart::Binding().parse(std::string(65, 'a') + ":")) return 1;
    rotate_cart::Store first, second;
    if (!first.access_slot(dir, "game", readback, false) || !readback.empty() ||
        !first.access_slot(dir, "game", old, true) ||
        first.access_slot(dir, "game", next, true, full) ||
        !second.access_slot(dir, "game", readback, false) || readback != old ||
        !second.access_slot(dir, "game", next, true) ||
        first.access_slot(dir, "game", old, true) ||
        !first.access_slot(dir, "game", readback, false) || readback != next ||
        first.access_slot(dir, "../escape", readback, false)) return 1;
    std::string slot = std::string(dir) + "/game.p8d.txt";
    if (truncate(slot.c_str(), 30) || first.access_slot(dir, "game", readback, false) ||
        first.access_slot(dir, "game", next, true)) return 1;
    struct stat st;
    if (lstat(slot.c_str(), &st) || st.st_size != 30 || unlink(slot.c_str())) return 1;
    // The exFAT games partition has no links, so none can stand there.
    if (symlink("missing", slot.c_str())) {
        if (errno != EPERM) return 1;
    } else if (first.access_slot(dir, "game", readback, false) || unlink(slot.c_str())) return 1;
    if (rmdir(dir)) return 1;
    puts("PASS shared cart data");
    return 0;
}
