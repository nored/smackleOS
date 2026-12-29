/* SPDX-License-Identifier: GPL-3.0-only */
#ifndef ROTATE_SSH_H
#define ROTATE_SSH_H
#include <stdbool.h>
#include <stdio.h>
#include <string.h>
#include <unistd.h>

/* SysV owns both SSH transports on Rotate. Never probe from the frame loop. */
static inline bool rotate_system_ssh(void)
{
    static int enabled = -1;
    if (enabled < 0)
        enabled = access("/usr/libexec/rotate/serial-login", X_OK) == 0;
    return enabled != 0;
}

/* Developer Mode as the system keeps it, over restarts and new cards. */
static inline bool rotate_developer_on(void)
{
    return access("/etc/rotate-developer", F_OK) == 0;
}

/* The 51-byte SSH Ed25519 public blob has 68 base64 symbols. No comment,
 * hostname, private key or user key enters the view. sshd checks the key. */
static inline bool rotate_key_parts(const char *line, char parts[7][11])
{
    static const char prefix[] = "ssh-ed25519 ";
    static const char symbols[] = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
    if (strncmp(line, prefix, sizeof prefix - 1)) return false;
    const char *key = line + sizeof prefix - 1;
    if (strncmp(key, "AAAAC3NzaC1lZDI1NTE5AAAAI", 25) ||
        strspn(key, symbols) != 68 || (key[68] && !strchr(" \t\r\n", key[68]))) return false;
    for (int i = 0; i < 7; ++i)
        snprintf(parts[i], 11, "%.*s", i == 6 ? 8 : 10, key + i*10);
    return true;
}

static inline bool rotate_public_host_key(char parts[7][11])
{
    FILE *f = fopen("/etc/ssh/ssh_host_ed25519_key.pub", "re");
    char line[128];
    if (!f) return false;
    bool ok = fgets(line, sizeof line, f) && rotate_key_parts(line, parts);
    fclose(f);
    return ok;
}
#endif
