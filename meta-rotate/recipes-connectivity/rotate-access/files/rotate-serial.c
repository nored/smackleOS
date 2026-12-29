// SPDX-License-Identifier: MIT
// One CDC-ACM client, independent of network and launcher availability.
// The wake sequence filters modem probes. Only sshd authenticates the peer.
#define _DEFAULT_SOURCE
#include <errno.h>
#include <fcntl.h>
#include <signal.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/stat.h>
#include <sys/wait.h>
#include <termios.h>
#include <unistd.h>

static int prepare_line(int fd)
{
    struct termios t;
    if (tcgetattr(fd, &t) < 0 || ioctl(fd, TIOCEXCL) < 0)
        return -1;
    cfmakeraw(&t);
    t.c_iflag &= ~(IXOFF | IXANY);
    t.c_cflag &= ~CRTSCTS;
    t.c_cflag |= CLOCAL | CREAD;
    t.c_cc[VMIN] = 1;
    t.c_cc[VTIME] = 0;
    if (cfsetispeed(&t, B115200) || cfsetospeed(&t, B115200))
        return -1;
    return tcsetattr(fd, TCSANOW, &t);
}

static int wake_request(int fd)
{
    static const char request[] = "\005SSH!";
    size_t pos = 0;
    char c;
    while (pos < sizeof(request) - 1) {
        ssize_t n = read(fd, &c, 1);
        if (n < 0 && errno == EINTR)
            continue;
        if (n != 1)
            return -1;
        pos = c == request[pos] ? pos + 1 : (size_t)(c == request[0]);
    }
    return 0;
}

static int provisioned(void)
{
    const char *files[] = {
        "/etc/ssh/ssh_host_ed25519_key", "/etc/ssh/rotate_authorized_keys",
        "/etc/ssh/sshd_config", "/etc/ssh/sshd_config.d/10-rotate.conf",
        "/etc/rotate-developer" // Developer Mode
    };
    struct stat s;
    if (!lstat("/etc/ssh/sshd_not_to_be_run", &s) || errno != ENOENT)
        return 0;
    for (size_t i = 0; i < sizeof(files)/sizeof(files[0]); ++i)
        if (lstat(files[i], &s) || !S_ISREG(s.st_mode) || s.st_uid ||
            (s.st_mode & 022) || !s.st_size)
            return 0;
    return 1;
}

static void login_session(int fd)
{
    // Serial becomes the SSH transport only. Keep diagnostics off the wire.
    if (dup2(fd, STDIN_FILENO) < 0 || dup2(fd, STDOUT_FILENO) < 0)
        _exit(1);
    close(fd);
    if (write(STDOUT_FILENO, "\006", 1) != 1)
        _exit(1);
    execl("/usr/sbin/sshd", "/usr/sbin/sshd", "-i",
          "-o", "LoginGraceTime=20", "-o", "ClientAliveInterval=10",
          "-o", "ClientAliveCountMax=2", (char *)NULL);
    _exit(1);
}

int main(void)
{
    if (geteuid() != 0)
        return 1;
    for (;;) {
        int fd = open("/dev/ttyGS0", O_RDWR | O_NOCTTY | O_NOFOLLOW | O_CLOEXEC);
        if (fd < 3) {
            if (fd >= 0)
                return 1;
            sleep(3);
            continue;
        }
        // Block in read between sessions, even when no computer is attached.
        if (!prepare_line(fd) && !wake_request(fd) && provisioned()) {
            pid_t pid = fork();
            if (pid == 0)
                login_session(fd);
            if (pid > 0) {
                while (waitpid(pid, NULL, 0) < 0 && errno == EINTR)
                    continue;
            }
        }
        close(fd);
        // Bound retries on a missing host key, a bad TTY or early disconnect.
        sleep(1);
    }
}
