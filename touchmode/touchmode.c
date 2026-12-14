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

// ABI from xiaomi_touch_set_mode_value(): id@0 (i8), cmd@1, mode@2 (u16),
// value-count@4 (u16, HAL stores its int-count arg), value@8 (u32 — the
// framework reads the driver value from +8, NOT +4; HAL memcpy's the
// caller's int buffer there). Getting +8 wrong made every mode value 0
// on device (e.g. report rate 0).
struct xiaomi_touch_cmd {
    uint8_t id;
    uint8_t cmd;
    uint16_t mode;
    uint16_t count;
    uint32_t value;
    uint8_t data[1020];
};

// _IOW('T', 0, 1032) == 0x44085400. Hardcoded: bionic's _IOW() evaluates
// the size argument as sizeof(size)==8 for a sizeof() expression, which
// the kernel rejects with EINVAL (observed on device). Encoding verified
// against libtouchreport_hal.so's xiaomi_touch_ioctl() wrapper.
#define XIAOMI_TOUCH_SET_MODE 0x44085400UL
// Bind step: _IOW('T', 3, 0) with arg = touch id value. The framework's
// open() leaves the per-open common-data id at 0xFF and mode ioctls fail
// -EPERM ("client id is not equal common data id") until this binds it.
#define XIAOMI_TOUCH_BIND_ID 0x40005403UL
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

static uint8_t touch_id;

static bool set_mode_once(int fd, uint8_t id, uint16_t mode, uint32_t value) {
    struct xiaomi_touch_cmd cmd;
    memset(&cmd, 0, sizeof(cmd));
    cmd.id = id;
    cmd.mode = mode;
    cmd.count = 1;
    cmd.value = value;
    return ioctl(fd, XIAOMI_TOUCH_SET_MODE, &cmd) == 0;
}

static bool set_mode(int fd, uint16_t mode, uint32_t value) {
    for (int attempt = 0; attempt < 50; attempt++) {
        if (set_mode_once(fd, touch_id, mode, value)) {
            logmsg("mode %u = %u OK (id %u)", mode, value, touch_id);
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

static bool bind_touch_id(int fd) {
    // arg is the touch id passed by value (kernel: xiaomi_touch_dev_ioctl
    // nr=3, requires id < 2 and a registered panel). This device has the
    // single panel at id 0.
    touch_id = 0;
    for (int attempt = 0; attempt < 50; attempt++) {
        if (ioctl(fd, XIAOMI_TOUCH_BIND_ID, (void*)(uintptr_t)touch_id) == 0) {
            logmsg("bound touch id %u", touch_id);
            return true;
        }
        if (attempt == 0) {
            logmsg("bind id %u: %s (retrying)", touch_id, strerror(errno));
        }
        usleep(100 * 1000);
    }
    logmsg("bind id %u FAILED: %s", touch_id, strerror(errno));
    return false;
}

static void write_path(const char* path, const char* payload) {
    for (int attempt = 0; attempt < 10; attempt++) {
        int pfd = open(path, O_WRONLY);
        if (pfd >= 0) {
            ssize_t n = write(pfd, payload, strlen(payload));
            int saved = errno;
            close(pfd);
            if (n == (ssize_t)strlen(payload)) {
                logmsg("wrote '%s' to %s", payload, path);
                return;
            }
            logmsg("write %s: %s (retrying)", path, strerror(saved));
            errno = saved;
        } else if (attempt == 0) {
            logmsg("open %s for write: %s (retrying)", path, strerror(errno));
        }
        usleep(200 * 1000);
    }
    logmsg("write %s FAILED: %s", path, strerror(errno));
}

static void dump_path(const char* path) {
    char buf[256];
    int pfd = open(path, O_RDONLY);
    if (pfd < 0) {
        logmsg("open %s for read: %s", path, strerror(errno));
        return;
    }
    ssize_t n = read(pfd, buf, sizeof(buf) - 1);
    close(pfd);
    if (n < 0) {
        logmsg("read %s: %s", path, strerror(errno));
        return;
    }
    buf[n] = 0;
    logmsg("%s = %s", path, buf);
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

    // Bind this open to touch id 0, then replay the Android HAL boot
    // sequence (dmesg-observed).
    if (!bind_touch_id(fd)) {
        close(fd);
        return 1;
    }
    set_mode(fd, 1011, 120);
    set_mode(fd, 1004, 1);
    // Android HAL writes its version string to /proc/tp_fw_version right
    // after mode 1004 (proc_tp_write:179). The hal-init delayed fwupg
    // work apparently requires this stash to be non-empty: without it
    // the third fwupg cycle (exit-bootloader into work mode) never ran
    // in recovery and the IC never sensed touches.
    {
        static const char hal_version[] =
            "core-24.08.22.001;hal-24.09.26.001;Focal-O16U-alg-24.12.13.001;"
            "ini-2025.02.08.001";
        for (int attempt = 0; attempt < 50; attempt++) {
            int pfd = open("/proc/tp_fw_version", O_WRONLY);
            if (pfd >= 0) {
                ssize_t n = write(pfd, hal_version, strlen(hal_version));
                close(pfd);
                if (n == (ssize_t)strlen(hal_version)) {
                    logmsg("wrote hal version to /proc/tp_fw_version");
                    break;
                }
                if (attempt == 0) logmsg("tp_fw_version write: %s (retrying)", strerror(errno));
            } else if (attempt == 0) {
                logmsg("open /proc/tp_fw_version: %s (retrying)", strerror(errno));
            }
            usleep(100 * 1000);
        }
    }
    set_mode(fd, 1103, 1);
    // Reading tp_lockdown_info synchronously runs a fwupg/lockdown
    // cycle in the driver (Android toucheventcheck does the same at
    // boot). Keep it before the remaining modes.
    dump_path("/proc/tp_lockdown_info");
    usleep(350 * 1000);
    set_mode(fd, 1071, 1);
    usleep(100 * 1000);
    // Mode 1000 (htc_enter_idle) writes THP interface reg 0xA5=1; with
    // raw mode off that leaves the IC sending THP-format frames (normal
    // parser: "unknown touch event(5)"). Omit 1000 and explicitly
    // program 120 Hz via mode 202=0 (reg 0x92=1) instead.
    set_mode(fd, 202, 0);
    usleep(170 * 1000);
    set_mode(fd, 1103, 1);
    set_mode(fd, 1103, 1);
    // Root cause of dead recovery touch (DeepSeek V4.1 Flash analysis):
    // fts_fwupg_work leaves enable_touch_raw=1, so the IRQ handler takes
    // the THP raw-data path and never calls the kernel touch parser.
    // Android works because its HAL decodes raw frames in userspace and
    // injects evdev events itself; recovery has no such HAL. Switch the
    // driver to its normal kernel reporting path as the final step
    // (after any fwupg cycle that might re-set raw mode).
    write_path("/sys/class/touch/touch_dev/enable_touch_raw", "0");
    dump_path("/sys/class/touch/touch_dev/enable_touch_raw");
    // Clear THP interface reg 0xA5 (set by probe init / mode 1000) via
    // the raw reg sysfs; readback via show verifies parse ("Write Reg:
    // [A5]-[00]"). Log-only if the format is rejected.
    // fts_wr_reg format: [mode '0'=write][reg 2hex][count 2hex][data]\n
    write_path("/sys/bus/spi/devices/spi0.0/fts_wr_reg", "0a50100\n");
    dump_path("/sys/bus/spi/devices/spi0.0/fts_wr_reg");

    close(fd);
    logmsg("done");
    return 0;
}
