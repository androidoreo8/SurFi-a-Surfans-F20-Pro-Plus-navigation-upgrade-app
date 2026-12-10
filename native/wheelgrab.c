// Takes exclusive control of the scroll wheel and prints one key code per tick.
// Build: aarch64-linux-gnu-gcc -static -Os -s wheelgrab.c -o ../app/src/main/jniLibs/arm64-v8a/libwheelgrab.so
#include <fcntl.h>
#include <linux/input.h>
#include <poll.h>
#include <stdio.h>
#include <string.h>
#include <sys/ioctl.h>
#include <unistd.h>

static int open_wheel(void) {
    for (int i = 0; i < 32; i++) {
        char path[32], name[80] = "";
        snprintf(path, sizeof(path), "/dev/input/event%d", i);
        int fd = open(path, O_RDONLY);
        if (fd < 0) continue;
        ioctl(fd, EVIOCGNAME(sizeof(name) - 1), name);
        if (strcmp(name, "odm:rotary@0") == 0) return fd;
        close(fd);
    }
    return -1;
}

int main(void) {
    int fd = open_wheel();
    if (fd < 0) return 1;
    if (ioctl(fd, EVIOCGRAB, 1) < 0) return 2;
    setvbuf(stdout, NULL, _IOLBF, 0);
    puts("OK");

    struct pollfd p[2] = { { fd, POLLIN, 0 }, { 0, POLLIN, 0 } };
    for (;;) {
        if (poll(p, 2, -1) < 0) break;
        if (p[1].revents) {              // the app closed its end: let go of the wheel
            char c;
            if (read(0, &c, 1) <= 0) break;
        }
        if (p[0].revents & (POLLERR | POLLHUP)) break;
        if (p[0].revents & POLLIN) {
            struct input_event e;
            if (read(fd, &e, sizeof(e)) != sizeof(e)) break;
            if (e.type == EV_KEY && e.value == 1 && printf("%d\n", e.code) < 0) break;
        }
    }
    return 0;                            // closing fd releases the grab
}
