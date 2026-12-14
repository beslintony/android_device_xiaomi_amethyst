// touchmode: replicate the Xiaomi touch HAL boot-mode sequence in recovery.
//
// The FocalTech FT3683G driver (focaltech_touch.ko) registers its input
// device in recovery but the IC never reports touches: the driver only
// exits its fw-upgrade/bootloader state and starts normal reporting after
// the touch HAL writes a specific mode sequence over /dev/xiaomi-touch
// (xiaomi_touch.ko ioctl nr=0). No HAL service runs in recovery, so this
// helper replays the exact boot sequence observed from
// libtouchreport_hal.so on Android:
//
//   1011=120 (report rate), 1004=1 (hal init ready -> schedules fwupg
//   work), 1103=1, [~350ms fwupg], 1071=1, 1000=1 (enter HTC idle),
//   1103=1, 1103=1
//
// ABI (from framework + HAL): struct { u8 id; u8 cmd=0; u16 mode;
// u32 value; u8 data[1024]; }, ioctl _IOW('T', 0, 1032) on
// /dev/xiaomi-touch. Runs as a oneshot init service in the recovery
// domain; logs to /tmp/touchmode.log for agent debugging over adb.

#include <errno.h>
#include <fcntl.h>
#include <sys/stat.h>
#include <stdarg.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include <sys/ioctl.h>
#include <time.h>
#include <unistd.h>

struct xiaomi_touch_cmd {
    uint8_t id;
    uint8_t cmd;
    uint16_t mode;
    uint32_t value;
    uint8_t data[1024];
};

// _IOW('T', 0, 1032) == 0x44085400. Hardcoded: bionic's _IOW() evaluates
// the size argument as sizeof(size)==8 for a sizeof() expression, which
// the kernel rejects with EINVAL (observed on device). Encoding verified
// against libtouchreport_hal.so's xiaomi_touch_ioctl() wrapper.
#define XIAOMI_TOUCH_SET_MODE 0x44085400UL
#define DEV_PATH "/dev/xiaomi-touch"
#define LOG_PATH "/tmp/touchmode.log"

static FILE* log_fp;

static void logmsg(const char* fmt, ...) {
    char buf[512];
    va_list ap;
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    va_start(ap, fmt);
    vsnprintf(buf, sizeof(buf), fmt, ap);
    va_end(ap);
    fprintf(stderr, "[%5ld.%03ld] touchmode: %s\n", (long)ts.tv_sec,
            (long)(ts.tv_nsec / 1000000), buf);
    if (log_fp) {
        fprintf(log_fp, "[%5ld.%03ld] touchmode: %s\n", (long)ts.tv_sec,
                (long)(ts.tv_nsec / 1000000), buf);
        fflush(log_fp);
    }
}

static bool set_mode(int fd, uint16_t mode, uint32_t value) {
    struct xiaomi_touch_cmd cmd;
    memset(&cmd, 0, sizeof(cmd));
    cmd.mode = mode;
    cmd.value = value;
    for (int attempt = 0; attempt < 50; attempt++) {
        if (ioctl(fd, XIAOMI_TOUCH_SET_MODE, &cmd) == 0) {
            logmsg("mode %u = %u OK", mode, value);
            return true;
        }
        if (attempt == 0) {
            logmsg("mode %u = %u: %s (retrying)", mode, value, strerror(errno));
        }
        usleep(100 * 1000);
    }
    logmsg("mode %u = %u FAILED after retries: %s", mode, value, strerror(errno));
    return false;
}

int main(void) {
    log_fp = fopen(LOG_PATH, "w");
    if (log_fp) {
        // Shell-user adb must be able to read this (tmpfs type already
        // allows it in sepolicy; default 0600 DAC would block).
        fchmod(fileno(log_fp), 0644);
    }
    logmsg("start: sizeof(cmd)=%zu ioctl=0x%lx", sizeof(struct xiaomi_touch_cmd),
           (unsigned long)XIAOMI_TOUCH_SET_MODE);

    // Give the late-insmodded touch probe time to register the panel.
    sleep(2);

    int fd = -1;
    for (int attempt = 0; attempt < 100; attempt++) {
        fd = open(DEV_PATH, O_RDWR);
        if (fd >= 0) break;
        if (attempt == 0) logmsg("open %s: %s (retrying)", DEV_PATH, strerror(errno));
        usleep(100 * 1000);
    }
    if (fd < 0) {
        logmsg("open %s FAILED: %s", DEV_PATH, strerror(errno));
        return 1;
    }
    logmsg("opened %s", DEV_PATH);

    // Android HAL boot sequence (dmesg-observed).
    set_mode(fd, 1011, 120);
    set_mode(fd, 1004, 1);
    set_mode(fd, 1103, 1);
    usleep(350 * 1000);  // hal-init fwupg work runs in this window
    set_mode(fd, 1071, 1);
    usleep(100 * 1000);
    set_mode(fd, 1000, 1);
    usleep(170 * 1000);
    set_mode(fd, 1103, 1);
    set_mode(fd, 1103, 1);

    close(fd);
    logmsg("done");
    return 0;
}
