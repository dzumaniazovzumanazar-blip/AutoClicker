
#define _GNU_SOURCE
// Diagnostika: UI_ABS_SETUP xatosida ABS kodi va parametrlarini chiqaradi.
#include <errno.h>
#include <fcntl.h>
#include <linux/uinput.h>
#include <poll.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <time.h>
#include <unistd.h>

#define HAS(a, b) ((a)[(b) / 8] & (1 << ((b) % 8)))

static int in = -1, out = -1, rslot, base, held[64], tid = 50000;
static struct input_absinfo abi[ABS_CNT];
static struct { int ms, x, y, down; long next, up; } c[2];

static long now(void) {
    struct timespec t;
    clock_gettime(CLOCK_MONOTONIC, &t);
    return t.tv_sec * 1000L + t.tv_nsec / 1000000;
}

static void die(const char *m) {
    printf("ERR %s: %s\n", m, strerror(errno));
    fflush(stdout);
    exit(1);
}

static void ev(int type, int code, int val) {
    struct input_event e = {0};
    e.type = type; e.code = code; e.value = val;
    if (write(out, &e, sizeof e) != sizeof e) exit(3);
}

static void end_frame(void) {
    int any = c[0].down || c[1].down;
    for (int i = 0; i < base; i++) any |= held[i];
    ev(EV_KEY, BTN_TOUCH, any);
    ev(EV_SYN, SYN_REPORT, 0);
}

static void contact(int i, int d) {
    ev(EV_ABS, ABS_MT_SLOT, base + i);
    if (d) {
        tid = tid >= 60000 ? 50000 : tid + 1;
        ev(EV_ABS, ABS_MT_TRACKING_ID, tid);
        ev(EV_ABS, ABS_MT_POSITION_X, c[i].x);
        ev(EV_ABS, ABS_MT_POSITION_Y, c[i].y);
        if (abi[ABS_MT_TOUCH_MAJOR].maximum)
            ev(EV_ABS, ABS_MT_TOUCH_MAJOR, 5);
        if (abi[ABS_MT_PRESSURE].maximum)
            ev(EV_ABS, ABS_MT_PRESSURE,
               abi[ABS_MT_PRESSURE].maximum / 4 + 1);
    } else {
        ev(EV_ABS, ABS_MT_TRACKING_ID, -1);
    }
    c[i].down = d;
    end_frame();
}

static int find(void) {
    for (int n = 0; n < 32; n++) {
        char p[64];
        unsigned char ab[ABS_CNT / 8 + 1] = {0};
        unsigned char pr[INPUT_PROP_CNT / 8 + 1] = {0};
        snprintf(p, sizeof p, "/dev/input/event%d", n);
        int f = open(p, O_RDONLY | O_NONBLOCK);
        if (f < 0) continue;
        if (ioctl(f, EVIOCGBIT(EV_ABS, sizeof ab), ab) >= 0 &&
            ioctl(f, EVIOCGPROP(sizeof pr), pr) >= 0 &&
            HAS(ab, ABS_MT_SLOT) &&
            HAS(ab, ABS_MT_POSITION_X) &&
            HAS(pr, INPUT_PROP_DIRECT))
            return f;
        close(f);
    }
    return -1;
}

static void create(void) {
    unsigned char ab[ABS_CNT / 8 + 1] = {0};
    struct uinput_setup us = {0};

    if ((out = open("/dev/uinput", O_WRONLY)) < 0)
        die("uinput");

    ioctl(out, UI_SET_EVBIT, EV_KEY);
    ioctl(out, UI_SET_EVBIT, EV_ABS);
    ioctl(out, UI_SET_KEYBIT, BTN_TOUCH);
    ioctl(out, UI_SET_PROPBIT, INPUT_PROP_DIRECT);

    ioctl(in, EVIOCGBIT(EV_ABS, sizeof ab), ab);

    for (int a = ABS_MT_SLOT; a < ABS_CNT; a++) {
        if (!HAS(ab, a)) continue;

        ioctl(in, EVIOCGABS(a), &abi[a]);

        struct uinput_abs_setup s = {0};
        s.code = a;
        s.absinfo = abi[a];
        s.absinfo.value = 0;

        if (a == ABS_MT_SLOT) {
            base = abi[a].maximum + 1;
            rslot = abi[a].value;
            s.absinfo.maximum += 2;
        }

        if (ioctl(out, UI_ABS_SETUP, &s) < 0) {
            fprintf(stderr,
                "ABS_SETUP failed: code=%d min=%d max=%d "
                "value=%d errno=%d (%s)\n",
                a,
                s.absinfo.minimum,
                s.absinfo.maximum,
                s.absinfo.value,
                errno,
                strerror(errno));
            fflush(stderr);
            die("abs");
        }
    }

    if (base > 62) die("slot");

    ioctl(in, EVIOCGID, &us.id);
    us.id.bustype = BUS_VIRTUAL;
    strcpy(us.name, "autoclicker-touch");

    if (ioctl(out, UI_DEV_SETUP, &us) < 0 ||
        ioctl(out, UI_DEV_CREATE) < 0)
        die("yaratish");
}

int main(void) {
    if ((in = find()) < 0) die("sensor topilmadi");

    create();
    usleep(700000);

    for (int k = 0; ; k++) {
        unsigned char key[KEY_CNT / 8 + 1] = {0};
        ioctl(in, EVIOCGKEY(sizeof key), key);
        if (!HAS(key, BTN_TOUCH)) break;
        if (k > 150) die("ekrandan qo'lni oling");
        usleep(20000);
    }

    if (ioctl(in, EVIOCGRAB, 1) < 0) die("grab");

    struct input_absinfo s;
    ioctl(in, EVIOCGABS(ABS_MT_SLOT), &s);
    rslot = s.value;

    puts("OK");
    fflush(stdout);

    struct pollfd p[2] = {{in, POLLIN, 0}, {0, POLLIN, 0}};
    struct input_event f[256], e;
    char buf[512];
    int n = 0, len = 0;
    long beat = now();

    for (;;) {
        long t = now(), wait = 500;

        for (int i = 0; i < 2; i++) {
            if (c[i].ms || c[i].down) {
                long d = (c[i].down ? c[i].up : c[i].next) - t;
                if (d < wait) wait = d < 0 ? 0 : d;
            }
        }

        if (poll(p, 2, wait) < 0) break;

        if (p[1].revents) {
            int r = read(0, buf + len, sizeof buf - 1 - len);
            if (r <= 0) break;

            len += r;
            buf[len] = 0;

            char *line = buf, *nl;

            while ((nl = strchr(line, '\n'))) {
                int i, ms, x, y;
                *nl = 0;

                if (sscanf(line, "%d %d %d %d",
                           &i, &ms, &x, &y) != 4)
                    goto end;

                beat = now();

                if (i == 0 || i == 1) {
                    if (c[i].down) contact(i, 0);

                    struct input_absinfo *ax =
                        &abi[ABS_MT_POSITION_X];
                    struct input_absinfo *ay =
                        &abi[ABS_MT_POSITION_Y];

                    c[i].ms = ms;
                    c[i].next = beat;
                    c[i].x = ax->minimum +
                        (long)x * (ax->maximum - ax->minimum) / 10000;
                    c[i].y = ay->minimum +
                        (long)y * (ay->maximum - ay->minimum) / 10000;
                }

                line = nl + 1;
            }

            len = strlen(line);
            memmove(buf, line, len);
        }

        if (now() - beat > 3000) break;
        if (p[0].revents & (POLLERR | POLLHUP)) break;

        while (read(in, &e, sizeof e) == sizeof e) {
            if (e.type == EV_SYN && e.code == SYN_DROPPED)
                goto end;

            if (e.type == EV_SYN && e.code == SYN_REPORT) {
                ev(EV_ABS, ABS_MT_SLOT, rslot);

                for (int k = 0; k < n; k++) {
                    if (f[k].code == ABS_MT_SLOT)
                        rslot = f[k].value;
                    if (f[k].code == ABS_MT_TRACKING_ID)
                        held[rslot] = f[k].value >= 0;

                    ev(f[k].type, f[k].code, f[k].value);
                }

                end_frame();
                n = 0;
            } else if (e.type == EV_ABS && n < 256) {
                f[n++] = e;
            }
        }

        t = now();

        for (int i = 0; i < 2; i++) {
            if (c[i].down) {
                if (t >= c[i].up) contact(i, 0);
            } else if (c[i].ms && t >= c[i].next) {
                contact(i, 1);
                c[i].up = t + 20;
                c[i].next = t + c[i].ms;
            }
        }
    }

end:
    for (int i = 0; i < 2; i++)
        if (c[i].down) contact(i, 0);

    ioctl(out, UI_DEV_DESTROY);
    ioctl(in, EVIOCGRAB, 0);
    return 0;
}
