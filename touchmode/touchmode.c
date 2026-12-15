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

#include <dirent.h>
#include <errno.h>
#include <fcntl.h>
#include <linux/input.h>
#include <poll.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <sys/statvfs.h>
#include <sys/klog.h>
#include <stdarg.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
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
// THP frame-ring ioctls (xiaomi_touch_dev_ioctl nr 1/2/4), encodings
// verified against libtouchreport_hal.so's xiaomi_touch_ioctl wrapper.
#define XIAOMI_GET_PARAM 0x80d65401UL   // _IOR('T',1,214)
#define XIAOMI_SELECT_AREA 0x40005402UL  // _IOW('T',2,0), arg=1 frame area
#define XIAOMI_GET_FRAME 0x80005404UL   // _IOR('T',4,0), returns slot idx
// 0 = log-only detection calibration (no point injection; synthetic
// tap still emitted). LE misread caused phantom storm + auto-reboot
// to OS on 2026-12-15; re-enable only after BE tap signatures tuned.
#define DECODER_INJECT 0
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

// ---------------------------------------------------------------------------
// Minimal THP frame decoder (recovery substitute for the Android HAL).
//
// The FT3683G firmware only emits THP raw frames (kernel normal parser
// rejects them as "unknown touch event(5)"); Android decodes them in
// libtouchreport_hal.so and writes input events to the evdev node.
// Recovery has no HAL, so this daemon: polls the xiaomi_touch frame ring
// (mmap area 1), baseline-subtracts the 17x38 mutual array, finds touch
// components, and injects ABS_MT events into focaltech_ts evdev.
//
// Frame slot: 8192-byte stride, THP frame at slot+0x18 (24-byte kernel
// metadata header precedes it). Mutual array: 646 BE u16 at frame+0x40.
// ---------------------------------------------------------------------------

#define THP_ROWS 17
#define THP_COLS 38
#define THP_NODES (THP_ROWS * THP_COLS)  // 646
#define FRAME_SLOTS 10
#define SLOT_STRIDE 8192
#define FRAME_MAP_SIZE (FRAME_SLOTS * SLOT_STRIDE)

// Node->display mapping from o16u_fts_thp_config_00.ini (default_mapping).
static const int kMapX[THP_ROWS] = {36, 108, 179, 251, 323, 395, 466, 538, 610,
                                    682, 754, 825, 897, 969, 1041, 1112, 1184};
static const int kMapY[THP_COLS] = {36,  107, 178, 250, 321, 393, 464, 535, 607, 678,
                                    749, 821, 892, 963, 1035, 1106, 1178, 1249, 1320, 1392,
                                    1463, 1534, 1606, 1677, 1749, 1820, 1891, 1963, 2034, 2105,
                                    2177, 2248, 2319, 2391, 2462, 2534, 2605, 2676};
#define EV_MAX_X 121999
#define EV_MAX_Y 271199

static uint16_t be16(const uint8_t* p) { return (uint16_t)((p[0] << 8) | p[1]); }

static int interp(const int* table, int n, double f) {
    if (f <= 0) return table[0];
    if (f >= n - 1) return table[n - 1];
    int i = (int)f;
    double frac = f - i;
    return (int)(table[i] + (table[i + 1] - table[i]) * frac + 0.5);
}

// Injection (Kimi-For-Coding no-device analysis): the Android HAL does
// NOT use /dev/xiaomi-touch ts_event writes (framework input_dev is
// NULL by design - register_xiaomi_input_dev has no callers). It writes
// 24-byte input_event records directly to the focaltech_ts evdev fd,
// which injects via evdev_write -> input_inject_event. Mirror that.

static int open_evdev_by_name(const char* want) {
    for (int attempt = 0; attempt < 100; attempt++) {
        for (int n = 0; n < 16; n++) {
            char name_path[128], dev_path[64], name[64] = {0};
            snprintf(name_path, sizeof(name_path), "/sys/class/input/event%d/device/name", n);
            FILE* f = fopen(name_path, "r");
            if (!f) continue;
            char* got = fgets(name, sizeof(name), f);
            fclose(f);
            if (!got) continue;
            name[strcspn(name, "\n")] = 0;
            if (strcmp(name, want) == 0) {
                snprintf(dev_path, sizeof(dev_path), "/dev/input/event%d", n);
                int efd = open(dev_path, O_RDWR | O_NONBLOCK);
                if (efd >= 0) {
                    logmsg("evdev %s (%s) opened", dev_path, want);
                    return efd;
                }
                logmsg("open %s: %s", dev_path, strerror(errno));
            }
        }
        usleep(200 * 1000);
    }
    return -1;
}

static void emit_ev(struct input_event* evs, int* n, int type, int code, int value) {
    memset(&evs[*n], 0, sizeof(struct input_event));
    evs[*n].type = type;
    evs[*n].code = code;
    evs[*n].value = value;
    (*n)++;
}

struct slot_state {
    bool active;
    int tracking_id;
    int x, y;  // evdev units
};

struct touchpoint {
    int x, y;  // evdev units
};

static int run_decoder(int fd) {
    uint8_t param[214];
    memset(param, 0, sizeof(param));
    if (ioctl(fd, XIAOMI_GET_PARAM, param) != 0) {
        logmsg("get param: %s (continuing with defaults)", strerror(errno));
    } else {
        // hardware_param u16 fields are little-endian.
        logmsg("param: xres=%d yres=%d super=%d frame_page=%d frame_buf=%d",
               param[0] | (param[1] << 8), param[2] | (param[3] << 8), param[8], param[9],
               param[10]);
    }
    if (ioctl(fd, XIAOMI_SELECT_AREA, (void*)(uintptr_t)1) != 0) {
        logmsg("select frame area: %s", strerror(errno));
        return 1;
    }
    uint8_t* ring = mmap(NULL, FRAME_MAP_SIZE, PROT_READ, MAP_SHARED, fd, 0);
    if (ring == MAP_FAILED) {
        logmsg("mmap frame ring: %s", strerror(errno));
        return 1;
    }
    int evfd = open_evdev_by_name("focaltech_ts");
    if (evfd < 0) {
        logmsg("focaltech_ts evdev not found");
        return 1;
    }
    logmsg("decoder running (mmap=%d, inject via evdev fd=%d)", FRAME_MAP_SIZE, evfd);

    // Diagnostics bypassing the (currently failing) Save-log export:
    // inspect /metadata state (62MiB partition; exports accumulate).
    // Kernel log snapshot uses klogctl(3) below (/dev/kmsg is denied).
    {
        struct statvfs sv;
        if (statvfs("/metadata", &sv) == 0) {
            logmsg("metadata free=%llu total=%llu", (unsigned long long)sv.f_bfree * sv.f_bsize,
                   (unsigned long long)sv.f_blocks * sv.f_bsize);
        } else {
            logmsg("statvfs /metadata: %s", strerror(errno));
        }
        DIR* d = opendir("/metadata/recovery");
        if (d) {
            struct dirent* e;
            while ((e = readdir(d)) != nullptr) {
                if (e->d_name[0] == '.') continue;
                char p[256];
                snprintf(p, sizeof(p), "/metadata/recovery/%s", e->d_name);
                struct stat st;
                long long sz = (stat(p, &st) == 0) ? (long long)st.st_size : -1;
                logmsg("meta file %s size=%lld", e->d_name, sz);
            }
            closedir(d);
        } else {
            logmsg("opendir /metadata/recovery: %s", strerror(errno));
        }
    }

    static int32_t baseline[THP_NODES];
    static int16_t raw[THP_NODES];
    static int32_t diff[THP_NODES];
    bool have_baseline = false;
    struct slot_state slots[10] = {{.tracking_id = -1}};
    for (int i = 0; i < 10; i++) slots[i].tracking_id = -1;
    int next_tracking_id = 100;
    unsigned long frame_count = 0;

    struct pollfd pfd = {.fd = fd, .events = POLLPRI};
    for (;;) {
        // Periodic kernel-log snapshot via klogctl (see /tmp/kmsg.log).
        if ((frame_count % 1200) == 1199) {
            static char kbuf[1 << 20];
            int kr = klogctl(3, kbuf, sizeof(kbuf) - 1);
            if (kr > 0) {
                FILE* kf = fopen("/tmp/kmsg.log", "w");
                if (kf) {
                    fchmod(fileno(kf), 0644);
                    fwrite(kbuf, 1, kr, kf);
                    fclose(kf);
                }
            }
        }
        int pr = poll(&pfd, 1, -1);
        if (pr < 0 && errno == EINTR) continue;
        if (pr < 0) {
            logmsg("poll: %s", strerror(errno));
            usleep(50 * 1000);
            continue;
        }
        long idx;
        while ((idx = ioctl(fd, XIAOMI_GET_FRAME, NULL)) >= 0) {
            if (idx >= FRAME_SLOTS) continue;
            const uint8_t* F = ring + idx * SLOT_STRIDE + 0x18;
            // Soft header sanity: body length must cover the mutual array.
            uint16_t body_len = be16(F + 0x2c);
            if (body_len < 0x40 + 2 * THP_NODES) continue;
            // Mutual array is BIG-endian on the wire (HAL swaps BE->host
            // when big_little_convert=1). LE reading produced phantom
            // components everywhere (10 slots, random taps, auto-reboot
            // to OS on 2026-12-15) - BE idle noise is ~150 maxdiff.
            for (int i = 0; i < THP_NODES; i++) raw[i] = (int16_t)be16(F + 0x40 + 2 * i);
            if (!have_baseline) {
                // Average the first 30 frames: a single first frame can
                // be captured mid-disturbance (fwupg/lockdown cycle).
                static int32_t accum[THP_NODES];
                static int accum_count;
                for (int i = 0; i < THP_NODES; i++) accum[i] += raw[i];
                if (++accum_count >= 30) {
                    for (int i = 0; i < THP_NODES; i++) baseline[i] = accum[i] / 30;
                    have_baseline = true;
                    logmsg("baseline captured (avg30)");
                    logmsg("hdr: proto=0x%02x sub=0x%02x len44=%d col=%d row=%d len2c=%d",
                           F[0], F[1], be16(F + 44), F[48], F[49], be16(F + 0x2c));
                    // Synthetic tap self-test (top-center header area,
                    // no menu items): verifies evdev injection works.
                    {
                        struct input_event sev[16];
                        int sn = 0;
                        emit_ev(sev, &sn, EV_ABS, ABS_MT_SLOT, 0);
                        emit_ev(sev, &sn, EV_ABS, ABS_MT_TOOL_TYPE, 0);
                        emit_ev(sev, &sn, EV_KEY, BTN_TOUCH, 1);
                        emit_ev(sev, &sn, EV_KEY, BTN_TOOL_FINGER, 1);
                        emit_ev(sev, &sn, EV_ABS, ABS_MT_TRACKING_ID, 100);
                        emit_ev(sev, &sn, EV_ABS, ABS_MT_PRESSURE, 1);
                        emit_ev(sev, &sn, EV_ABS, ABS_MT_POSITION_X, 61000);
                        emit_ev(sev, &sn, EV_ABS, ABS_MT_POSITION_Y, 3000);
                        emit_ev(sev, &sn, EV_SYN, SYN_REPORT, 0);
                        ssize_t w = write(evfd, sev, sn * sizeof(struct input_event));
                        logmsg("synthetic down write=%zd (%s)", w, strerror(errno));
                        usleep(120 * 1000);
                        sn = 0;
                        emit_ev(sev, &sn, EV_ABS, ABS_MT_SLOT, 0);
                        emit_ev(sev, &sn, EV_ABS, ABS_MT_TRACKING_ID, -1);
                        emit_ev(sev, &sn, EV_KEY, BTN_TOUCH, 0);
                        emit_ev(sev, &sn, EV_KEY, BTN_TOOL_FINGER, 0);
                        emit_ev(sev, &sn, EV_SYN, SYN_REPORT, 0);
                        w = write(evfd, sev, sn * sizeof(struct input_event));
                        logmsg("synthetic up write=%zd (%s)", w, strerror(errno));
                    }
                }
                continue;
            }
            int32_t maxdiff = 0, mindiff = 0;
            int argmax = -1;
            for (int i = 0; i < THP_NODES; i++) {
                diff[i] = (int32_t)raw[i] - baseline[i];
                if (diff[i] > maxdiff) {
                    maxdiff = diff[i];
                    argmax = i;
                }
                if (diff[i] < mindiff) mindiff = diff[i];
                // Drift tracking only on quiet nodes; freeze active
                // nodes so a held finger is not absorbed (stock alg
                // behaves the same). Persistent offset nodes still
                // converge because their diff falls below the freeze
                // threshold only after... guard: if |diff| < 60 update.
                if (diff[i] > -60 && diff[i] < 60) {
                    baseline[i] += ((int32_t)raw[i] - baseline[i]) >> 6;
                }
            }
            // Self-channel witness (55 BE s16 at F+0x54c, TX38+RX17).
            int32_t self_max = 0;
            for (int i = 0; i < 55; i++) {
                int16_t sv = (int16_t)be16(F + 0x54c + 2 * i);
                int32_t ad = sv < 0 ? -(int32_t)sv : sv;
                if (ad > self_max) self_max = ad;
            }
            // Connected components over diff>150 seeded by diff>220 peaks.
            struct touchpoint pts[10];
            int npts = 0;
            static uint8_t visited[THP_NODES];
            memset(visited, 0, sizeof(visited));
            for (int s = 0; s < THP_NODES && npts < 10; s++) {
                if (visited[s] || diff[s] <= 220) continue;
                // BFS
                int stack[THP_NODES], sp = 0;
                double wsum = 0, rsum = 0, csum = 0;
                int cnt = 0;
                stack[sp++] = s;
                visited[s] = 1;
                while (sp > 0) {
                    int cur = stack[--sp];
                    int r = cur / THP_COLS, c = cur % THP_COLS;
                    double w = (double)diff[cur];
                    wsum += w;
                    rsum += w * r;
                    csum += w * c;
                    cnt++;
                    const int dr[4] = {-1, 1, 0, 0}, dc[4] = {0, 0, -1, 1};
                    for (int k = 0; k < 4; k++) {
                        int nr = r + dr[k], nc = c + dc[k];
                        if (nr < 0 || nr >= THP_ROWS || nc < 0 || nc >= THP_COLS) continue;
                        int ni = nr * THP_COLS + nc;
                        if (!visited[ni] && diff[ni] > 150) {
                            visited[ni] = 1;
                            stack[sp++] = ni;
                        }
                    }
                }
                if (cnt < 3 || wsum <= 0) continue;
                double row_f = rsum / wsum, col_f = csum / wsum;
                int x = interp(kMapX, THP_ROWS, row_f) * 100;
                int y = interp(kMapY, THP_COLS, col_f) * 100;
                if (x < 0) x = 0;
                if (x > EV_MAX_X) x = EV_MAX_X;
                if (y < 0) y = 0;
                if (y > EV_MAX_Y) y = EV_MAX_Y;
                pts[npts].x = x;
                pts[npts].y = y;
                npts++;
            }
            {
                static int prev_npts;
                if (npts > 0 && prev_npts == 0) {
                    logmsg("touch down x=%d y=%d (peak diff=%d @r%d c%d)", pts[0].x, pts[0].y,
                           (int)maxdiff, argmax >= 0 ? argmax / THP_COLS : -1,
                           argmax >= 0 ? argmax % THP_COLS : -1);
                }
                prev_npts = npts;
            }
            // Persistence filter: accept a point immediately only when
            // its peak is strong (>=400); weaker peaks must overlap the
            // previous frame's detection (rejects 1-frame noise spikes).
            {
                static struct touchpoint prev_pts[10];
                static int prev_npts;
                struct touchpoint kept[10];
                int nkept = 0;
                for (int p = 0; p < npts; p++) {
                    bool persistent = false;
                    for (int q = 0; q < prev_npts; q++) {
                        long dx = pts[p].x - prev_pts[q].x, dy = pts[p].y - prev_pts[q].y;
                        if (dx * dx + dy * dy < 300L * 100 * 300 * 100) persistent = true;
                    }
                    if (persistent || maxdiff >= 400) kept[nkept++] = pts[p];
                }
                memcpy(pts, kept, nkept * sizeof(struct touchpoint));
                memcpy(prev_pts, pts, nkept * sizeof(struct touchpoint));
                prev_npts = nkept;
                npts = nkept;
            }
            // Match points to slots (nearest neighbour), emit HAL-style
            // Protocol-B events to focaltech_ts evdev.
            struct input_event evs[128];
            int nev = 0;
            bool used[10] = {false};
            uint32_t bitmap_before = 0;
            for (int i = 0; i < 10; i++)
                if (slots[i].active) bitmap_before |= (1u << i);
            for (int p = 0; p < npts; p++) {
                int best = -1;
                long bestd = 1L << 60;
                for (int i = 0; i < 10; i++) {
                    if (!slots[i].active || used[i]) continue;
                    long dx = slots[i].x - pts[p].x, dy = slots[i].y - pts[p].y;
                    long d = dx * dx + dy * dy;
                    if (d < bestd) {
                        bestd = d;
                        best = i;
                    }
                }
                int slot;
                if (best >= 0 && bestd < 300L * 100 * 300 * 100) {
                    slot = best;
                } else {
                    slot = -1;
                    for (int i = 0; i < 10; i++)
                        if (!slots[i].active) {
                            slot = i;
                            break;
                        }
                    if (slot < 0) continue;
                }
                bool was_active = slots[slot].active;
                emit_ev(evs, &nev, EV_ABS, ABS_MT_SLOT, slot);
                if (!was_active && bitmap_before == 0) {
                    emit_ev(evs, &nev, EV_ABS, ABS_MT_TOOL_TYPE, 0);
                    emit_ev(evs, &nev, EV_KEY, BTN_TOUCH, 1);
                    emit_ev(evs, &nev, EV_KEY, BTN_TOOL_FINGER, 1);
                }
                if (!was_active) {
                    slots[slot].tracking_id = next_tracking_id++;
                    if (next_tracking_id < 0) next_tracking_id = 100;
                    emit_ev(evs, &nev, EV_ABS, ABS_MT_TRACKING_ID, slots[slot].tracking_id);
                }
                emit_ev(evs, &nev, EV_ABS, ABS_MT_PRESSURE, 1);
                emit_ev(evs, &nev, EV_ABS, ABS_MT_POSITION_X, pts[p].x);
                emit_ev(evs, &nev, EV_ABS, ABS_MT_POSITION_Y, pts[p].y);
                slots[slot].active = true;
                slots[slot].x = pts[p].x;
                slots[slot].y = pts[p].y;
                used[slot] = true;
            }
            uint32_t bitmap_after = bitmap_before;
            for (int i = 0; i < 10; i++) {
                if (slots[i].active && !used[i]) {
                    emit_ev(evs, &nev, EV_ABS, ABS_MT_SLOT, i);
                    emit_ev(evs, &nev, EV_ABS, ABS_MT_TRACKING_ID, -1);
                    slots[i].active = false;
                    slots[i].tracking_id = -1;
                    bitmap_after &= ~(1u << i);
                } else if (slots[i].active) {
                    bitmap_after |= (1u << i);
                }
            }
            if (bitmap_before != 0 && bitmap_after == 0) {
                emit_ev(evs, &nev, EV_KEY, BTN_TOUCH, 0);
                emit_ev(evs, &nev, EV_KEY, BTN_TOOL_FINGER, 0);
            }
            if (nev > 0) {
                emit_ev(evs, &nev, EV_SYN, SYN_REPORT, 0);
#if DECODER_INJECT
                ssize_t w = write(evfd, evs, nev * sizeof(struct input_event));
                if (w < 0 || w != (ssize_t)(nev * sizeof(struct input_event))) {
                    static bool write_logged;
                    if (!write_logged) {
                        logmsg("evdev write: %zd (%s)", w, strerror(errno));
                        write_logged = true;
                    }
                }
#else
                (void)evfd;
#endif
            }
            {
                // Cheap header-consistency counters (kernel already
                // validated before notify; expect ~always ok).
                static unsigned long hdr_ok, hdr_bad;
                if (be16(F + 0x0e) == (uint16_t)~be16(F + 0x06) &&
                    be16(F + 0x2e) != 0 && be16(F + 0x2e) != 0xffff) {
                    hdr_ok++;
                } else {
                    hdr_bad++;
                }
                if ((++frame_count % 120) == 0) {
                    logmsg("frame %lu max=%d min=%d self=%d @(r%d c%d) pts=%d hdr ok=%lu bad=%lu",
                           frame_count, (int)maxdiff, (int)mindiff, (int)self_max,
                           argmax >= 0 ? argmax / THP_COLS : -1,
                           argmax >= 0 ? argmax % THP_COLS : -1, npts, hdr_ok, hdr_bad);
                }
            }
        }
    }
    return 0;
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
    set_mode(fd, 1000, 1);
    usleep(170 * 1000);
    set_mode(fd, 1103, 1);
    set_mode(fd, 1103, 1);
    // Keep THP raw mode ON: the IC firmware only emits THP frames
    // (kernel normal parser rejects them as type 5; no host switch to
    // legacy format exists - DeepSeek/Muse analysis). Android decodes
    // THP in its HAL; run_decoder() below is the recovery substitute.
    write_path("/sys/class/touch/touch_dev/enable_touch_raw", "1");
    dump_path("/sys/class/touch/touch_dev/enable_touch_raw");

    int rc = run_decoder(fd);
    logmsg("decoder exited rc=%d", rc);
    close(fd);
    return rc;
}
