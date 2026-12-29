// Runs on the bench handheld. Takes one file in small numbered UDP packets,
// checks it with sha256sum and hands it to an installer. Neither direction
// needs a packet above 512 bytes.
//   receive <address> <chunks> <sha256> <output> [installer...]
#define _GNU_SOURCE
#include <arpa/inet.h>
#include <fcntl.h>
#include <poll.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <sys/wait.h>
#include <unistd.h>
#define SIZE 400
#define MISSING 88

// Exit status and the end of the output of a command.
static int run(char **command, char *text, size_t room)
{
    int fd[2], status = -1;
    size_t have = 0;
    if (pipe2(fd, O_CLOEXEC))
        return -1;
    pid_t child = fork();
    if (!child) {
        dup2(fd[1], 1);
        dup2(fd[1], 2);
        execvp(command[0], command);
        _exit(127);
    }
    close(fd[1]);
    char part[256];
    ssize_t n;
    while ((n = read(fd[0], part, sizeof(part))) > 0)
        for (ssize_t i = 0; i < n; i++) {
            if (have == room - 1)
                memmove(text, text + 1, --have);
            text[have++] = part[i];
        }
    text[have] = 0;
    close(fd[0]);
    if (child < 0 || waitpid(child, &status, 0) < 0)
        return -1;
    return status;
}

static int store(const char *name, const uint8_t *data, size_t size)
{
    int fd = open(name, O_CREAT | O_TRUNC | O_WRONLY | O_CLOEXEC, 0600);
    while (fd >= 0 && size) {
        ssize_t n = write(fd, data, size);
        if (n <= 0)
            break;
        data += n;
        size -= n;
    }
    return fd < 0 || size || fsync(fd) || close(fd);
}

int main(int argc, char **argv)
{
    uint8_t tag[8], in[2048], out[69 + 4 * MISSING];
    char state[61] = "receiving", text[128];
    struct sockaddr_in here = {.sin_family = AF_INET, .sin_port = htons(5599)}, peer;
    if (argc < 5 || strlen(argv[3]) != 64 || inet_pton(AF_INET, argv[1], &here.sin_addr) != 1)
        return 2;
    uint32_t count = strtoul(argv[2], NULL, 10);
    if (!count || count > 1000000)
        return 2;
    for (int i = 0; i < 8; i++)
        if (sscanf(argv[3] + 2 * i, "%2hhx", &tag[i]) != 1)
            return 2;
    uint8_t *data = calloc(count, SIZE), *have = calloc(count, 1);
    size_t size = 0;
    int line = socket(AF_INET, SOCK_DGRAM | SOCK_CLOEXEC, 0), room = 4 << 20;
    setsockopt(line, SOL_SOCKET, SO_RCVBUFFORCE, &room, sizeof(room));
    if (!data || !have || line < 0 || bind(line, (void *)&here, sizeof(here))) {
        perror("receive");
        return 1;
    }
    struct pollfd wait = {.fd = line, .events = POLLIN};
    while (poll(&wait, 1, 180000) > 0) {
        socklen_t length = sizeof(peer);
        ssize_t n = recvfrom(line, in, sizeof(in), 0, (void *)&peer, &length);
        if (n < 13 || memcmp(in, tag, 8))
            continue;
        uint32_t number;
        memcpy(&number, in + 9, 4);
        number = ntohl(number);
        if (in[8] == 'D' && number < count && n - 13 <= SIZE && !strcmp(state, "receiving")) {
            memcpy(data + (size_t)number * SIZE, in + 13, n - 13);
            have[number] = 1;
            if (number == count - 1)
                size = (size_t)number * SIZE + n - 13;
        } else if (in[8] == '?') {
            // State, then the first missing packets from the given number on.
            size_t used = 69;
            for (; number < count && used < sizeof(out); number++)
                if (!have[number]) {
                    uint32_t be = htonl(number);
                    memcpy(out + used, &be, 4);
                    used += 4;
                }
            memcpy(out, tag, 8);
            out[8] = 'M';
            memset(out + 9, ' ', 60);
            memcpy(out + 9, state, strlen(state));
            sendto(line, out, used, 0, (void *)&peer, length);
            if (used > 69 || strcmp(state, "receiving"))
                continue;
            char *check[] = {"sha256sum", argv[4], NULL};
            if (store(argv[4], data, size))
                strcpy(state, "failed: cannot store the file");
            else if (run(check, text, sizeof(text)) || strncmp(text, argv[3], 64))
                strcpy(state, "checksum wrong");
            else if (argc == 5)
                strcpy(state, "received");
            else {
                int status = run(argv + 5, text, 46);
                text[strcspn(text, "\n")] = 0;
                snprintf(state, sizeof(state), "%s %.45s", status ? "failed" : "installed", text);
            }
            puts(state);
            fflush(stdout);
        }
    }
    return 0;
}
