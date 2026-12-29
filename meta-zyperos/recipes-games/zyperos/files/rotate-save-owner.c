/* SPDX-License-Identifier: MIT */
/* Installed setuid root. The test login cannot write to the exFAT games
 * partition, whose files all belong to root. Start the one fixed save check
 * there, with fixed arguments and nothing of the caller's environment. */
#include <grp.h>
#include <string.h>
#include <sys/stat.h>
#include <unistd.h>

#ifndef CHECK
#define CHECK "/usr/bin/rotate-save-check"
#endif

int main(int argc, char **argv)
{
    static char *const env[] = {"PATH=/usr/sbin:/usr/bin:/sbin:/bin", "LC_ALL=C", NULL};
    char *mode = NULL;
    if (argc > 2) return 2;
    if (argc == 2) {
        if (!strcmp(argv[1], "--prepare")) mode = "--prepare";
        else if (!strcmp(argv[1], "--verify")) mode = "--verify";
        else return 2;
    }
    char *const args[] = {CHECK, mode, NULL};
    umask(077);
    if (chdir("/") || setgroups(0, NULL) || setgid(0) || setuid(0)) return 2;
    execve(CHECK, args, env);
    return 2;
}
