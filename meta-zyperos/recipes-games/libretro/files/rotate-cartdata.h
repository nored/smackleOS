/* SPDX-License-Identifier: MIT
 * fake08's 64 32-bit words. Keep the existing PICO-8 text format.
 * The VM runs the read and close callbacks on a single thread. */
#ifndef ROTATE_CARTDATA_H
#define ROTATE_CARTDATA_H
#include <cerrno>
#include <cstdio>
#include <fcntl.h>
#include <map>
#include <string>
#include <sys/stat.h>
#include <unistd.h>

namespace rotate_cart {
using std::string;

inline bool valid(const string &bytes)
{
    size_t digits = 0;
    for (unsigned char c : bytes) {
        if (c == '\r' || c == '\n') continue;
        if (!(('0' <= c && c <= '9') || ('a' <= c && c <= 'f') ||
              ('A' <= c && c <= 'F'))) return false;
        ++digits;
    }
    return digits == 512 && bytes.size() <= 1024;
}

// First key is active. The on-disk bytes at bind time distinguish a
// newer shared save from progress captured only in the state.
struct Binding {
    string keys[4], base;
    int count = 0;
    bool parse(const string &bytes) {
        if (bytes.empty()) return true;
        auto colon = bytes.find(':');
        if (colon == string::npos || colon > 259) return false;
        base = bytes.substr(colon + 1);
        if (!base.empty() && !valid(base)) return false;
        size_t pos = 0;
        for (;;) {
            auto stop = bytes.find_first_of("|:", pos);
            if (count == 4 || stop == pos || stop - pos > 64) return false;
            string key = bytes.substr(pos, stop - pos);
            if (key.find_first_not_of("abcdefghijklmnopqrstuvwxyz0123456789_-") != string::npos)
                return false;
            for (int i = 0; i < count; ++i) if (keys[i] == key) return false;
            keys[count++] = key;
            if (stop == colon) return true;
            pos = stop + 1;
        }
    }
};

inline bool read_slot(int dir, const string &name, string &bytes)
{
    bytes.clear();
    int fd = openat(dir, name.c_str(), O_RDONLY | O_NONBLOCK | O_CLOEXEC | O_NOFOLLOW);
    if (fd < 0) return errno == ENOENT;
    struct stat st;
    bool ok = !fstat(fd, &st) && S_ISREG(st.st_mode) && st.st_size >= 512 && st.st_size <= 1024;
    char data[1025];
    while (ok && bytes.size() <= 1024) {
        ssize_t n = read(fd, data, sizeof data);
        if (n < 0 && errno == EINTR) continue;
        if (n <= 0) { ok = n == 0; break; }
        bytes.append(data, static_cast<size_t>(n));
    }
    return close(fd) == 0 && ok && static_cast<off_t>(bytes.size()) == st.st_size && valid(bytes);
}

using Writer = ssize_t (*)(int, const void *, size_t);
inline bool publish(int dir, const string &name, const string &bytes, Writer writer)
{
    string tmp;
    int fd = -1;
    for (int i = 0; i < 32; ++i) {
        tmp = ".rotate-cart-" + std::to_string(getpid()) + "-" + std::to_string(i);
        fd = openat(dir, tmp.c_str(), O_WRONLY | O_CLOEXEC | O_CREAT | O_EXCL | O_NOFOLLOW, 0600);
        if (fd >= 0) break;
        if (errno != EEXIST) return false;
    }
    if (fd < 0) return false;
    size_t done = 0;
    while (done < bytes.size()) {
        ssize_t n = writer(fd, bytes.data() + done, bytes.size() - done);
        if (n < 0 && errno == EINTR) continue;
        if (n <= 0) break;
        done += static_cast<size_t>(n);
    }
    bool ready = done == bytes.size() && fsync(fd) == 0;
    if (close(fd) || !ready || renameat(dir, tmp.c_str(), dir, name.c_str())) {
        unlinkat(dir, tmp.c_str(), 0);
        return false;
    }
    return fsync(dir) == 0;
}

class Store {
    // A missing file has an empty value. An unreadable slot has no entry.
    std::map<string, string> seen;
public:
    bool access_slot(const string &folder, const string &key, string &data,
                     bool save, Writer writer = ::write)
    {
        if (key.empty() || key.size() > 64 || key.find('/') != string::npos ||
            key.find('\0') != string::npos) return false;
        string name = key + ".p8d.txt";
        string path = folder + "/" + name;
        if (!save) seen.erase(path);
        int dir = open(folder.c_str(), O_DIRECTORY | O_CLOEXEC | O_RDONLY | O_NOFOLLOW);
        if (dir < 0) return false;
        string current;
        bool ok = read_slot(dir, name, current);
        if (ok && save) {
            auto it = seen.find(path);
            ok = it != seen.end() && it->second == current && valid(data);
            if (ok && data != current) ok = publish(dir, name, data, writer);
        } else if (ok) data = current;
        if (close(dir)) ok = false;
        if (ok) seen[path] = data;
        return ok;
    }
};

inline void report_error()
{
    int fd = open("/run/rotate-session.save-error",
                  O_CREAT | O_WRONLY | O_CLOEXEC | O_NOFOLLOW, 0600);
    if (fd >= 0) close(fd);
    fprintf(stderr, "fake08: cart save incomplete\n");
}
}
#endif
