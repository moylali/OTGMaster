/*
 * LOCAL PATCH (docs/VENDOR_FIXES.md V32): USB Attached SCSI over usbfs, for UasNative.
 *
 * At SuperSpeed, UAS sends each command's status and data on a bulk stream whose ID is
 * the command's tag. Android's UsbDeviceConnection has no streams, so the URBs are
 * submitted here on the connection's file descriptor: USBDEVFS_ALLOC_STREAMS, then one
 * USBDEVFS_SUBMITURB per pipe with stream_id set, reaped with poll() and
 * USBDEVFS_REAPURBNDELAY so a drive that does not answer cannot block the caller.
 */
#include <jni.h>
#include <sys/ioctl.h>
#include <linux/usbdevice_fs.h>
#include <errno.h>
#include <poll.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include <android/log.h>

#define TAG "native_uas"
#define LOG_E(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

/* Indexes of the three URBs, and of their results in the Java int[6]. */
enum { U_STATUS = 0, U_DATA = 1, U_COMMAND = 2, U_COUNT = 3 };

/* Returned when the exchange timed out; the URBs were discarded and reaped. */
#define UAS_TIMEOUT (-ETIMEDOUT)

static long long now_ms(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (long long) ts.tv_sec * 1000 + ts.tv_nsec / 1000000;
}

static int streams_ioctl(JNIEnv *env, int fd, unsigned long request, jint num_streams, jintArray eps) {
    jsize n = (*env)->GetArrayLength(env, eps);
    struct usbdevfs_streams *s = calloc(1, sizeof(*s) + (size_t) n);
    if (!s) return -ENOMEM;
    s->num_streams = (unsigned int) num_streams;
    s->num_eps = (unsigned int) n;
    jint *e = (*env)->GetIntArrayElements(env, eps, NULL);
    for (jsize i = 0; i < n; i++) s->eps[i] = (unsigned char) e[i];
    (*env)->ReleaseIntArrayElements(env, eps, e, JNI_ABORT);
    int ret = ioctl(fd, request, s);
    int err = errno;
    free(s);
    return ret < 0 ? -err : ret;
}

/* The number of streams allocated on every endpoint in eps, or -errno. */
JNIEXPORT jint JNICALL
Java_me_jahnen_libaums_core_uas_UasNative_allocStreams(JNIEnv *env, jobject thiz, jint fd, jint num_streams, jintArray eps) {
    return streams_ioctl(env, fd, USBDEVFS_ALLOC_STREAMS, num_streams, eps);
}

JNIEXPORT jint JNICALL
Java_me_jahnen_libaums_core_uas_UasNative_freeStreams(JNIEnv *env, jobject thiz, jint fd, jintArray eps) {
    return streams_ioctl(env, fd, USBDEVFS_FREE_STREAMS, 0, eps);
}

JNIEXPORT jint JNICALL
Java_me_jahnen_libaums_core_uas_UasNative_clearHalt(JNIEnv *env, jobject thiz, jint fd, jint endpoint) {
    unsigned int ep = (unsigned int) endpoint;
    return ioctl(fd, USBDEVFS_CLEAR_HALT, &ep) < 0 ? -errno : 0;
}

JNIEXPORT jint JNICALL
Java_me_jahnen_libaums_core_uas_UasNative_resetDevice(JNIEnv *env, jobject thiz, jint fd) {
    return ioctl(fd, USBDEVFS_RESET) < 0 ? -errno : 0;
}

/* Reaps every completed URB; marks ours done. Returns 0, or -errno other than EAGAIN. */
static int reap_ready(int fd, struct usbdevfs_urb *urbs, int *pending) {
    for (;;) {
        void *p = NULL;
        if (ioctl(fd, USBDEVFS_REAPURBNDELAY, &p) < 0) {
            return errno == EAGAIN ? 0 : -errno;
        }
        for (int i = 0; i < U_COUNT; i++) {
            if (p == &urbs[i] && pending[i]) { pending[i] = 0; break; }
        }
    }
}

static int any_pending(const int *pending) {
    return pending[0] || pending[1] || pending[2];
}

/* Discards what is still queued and waits (bounded) for the kernel to give it back. */
static void discard_all(int fd, struct usbdevfs_urb *urbs, int *pending) {
    /* EINVAL means the URB has already completed: it is reaped below like the rest. */
    for (int i = 0; i < U_COUNT; i++) {
        if (pending[i]) ioctl(fd, USBDEVFS_DISCARDURB, &urbs[i]);
    }
    long long deadline = now_ms() + 2000;
    while (any_pending(pending) && now_ms() < deadline) {
        struct pollfd pfd = { .fd = fd, .events = POLLOUT | POLLWRNORM };
        poll(&pfd, 1, 100);
        if (reap_ready(fd, urbs, pending) < 0) break;
    }
    if (any_pending(pending)) LOG_E("URBs still queued after discard: %d %d %d; their memory is leaked", pending[0], pending[1], pending[2]);
}

/*
 * One UAS command: status and data URBs on stream stream_id (0 = no streams), then the
 * Command IU. result[0..5]: status pipe (status, length), data pipe, command pipe.
 * Returns 0 when every URB completed (each with its own status), UAS_TIMEOUT, or
 * -errno when a submit or reap failed; result[6] says which URB a submit failed on.
 */
JNIEXPORT jint JNICALL
Java_me_jahnen_libaums_core_uas_UasNative_exchange(JNIEnv *env, jobject thiz, jint fd,
        jint command_ep, jbyteArray command,
        jint status_ep, jbyteArray status,
        jint data_ep, jbyteArray data, jint data_offset, jint data_length,
        jint stream_id, jint timeout_ms, jintArray result) {
    jsize command_length = (*env)->GetArrayLength(env, command);
    jsize status_length = (*env)->GetArrayLength(env, status);
    int data_in = (data_ep & 0x80) != 0;
    /*
     * The kernel writes a URB's status, and an IN URB's data, into this memory when the
     * URB is reaped, not when it completes. So the URBs and their buffers live on the
     * heap, and are freed only once every URB is reaped. See the end of this function.
     */
    struct usbdevfs_urb *urbs = calloc(U_COUNT, sizeof(struct usbdevfs_urb));
    unsigned char *cbuf = malloc((size_t) command_length);
    unsigned char *sbuf = calloc(1, (size_t) status_length);
    unsigned char *dbuf = data_length > 0 ? malloc((size_t) data_length) : NULL;
    if (!urbs || !cbuf || !sbuf || (data_length > 0 && !dbuf)) {
        free(urbs); free(cbuf); free(sbuf); free(dbuf);
        return -ENOMEM;
    }
    (*env)->GetByteArrayRegion(env, command, 0, command_length, (jbyte *) cbuf);
    if (dbuf && !data_in) (*env)->GetByteArrayRegion(env, data, data_offset, data_length, (jbyte *) dbuf);

    int pending[U_COUNT] = { 0, 0, 0 };
    urbs[U_STATUS].type = USBDEVFS_URB_TYPE_BULK;
    urbs[U_STATUS].endpoint = (unsigned char) status_ep;
    urbs[U_STATUS].buffer = sbuf;
    urbs[U_STATUS].buffer_length = status_length;
    urbs[U_STATUS].stream_id = (unsigned int) stream_id;
    urbs[U_DATA].type = USBDEVFS_URB_TYPE_BULK;
    urbs[U_DATA].endpoint = (unsigned char) data_ep;
    urbs[U_DATA].buffer = dbuf;
    urbs[U_DATA].buffer_length = data_length;
    urbs[U_DATA].stream_id = (unsigned int) stream_id;
    urbs[U_COMMAND].type = USBDEVFS_URB_TYPE_BULK;
    urbs[U_COMMAND].endpoint = (unsigned char) command_ep;
    urbs[U_COMMAND].buffer = cbuf;
    urbs[U_COMMAND].buffer_length = command_length;

    jint out[7] = { 0, 0, 0, 0, 0, 0, -1 };
    int ret = 0;
    /* The order Linux's uas driver uses: status, then data, then the command. */
    for (int i = 0; i < U_COUNT; i++) {
        if (i == U_DATA && data_length <= 0) continue;
        if (ioctl(fd, USBDEVFS_SUBMITURB, &urbs[i]) < 0) {
            ret = -errno;
            out[6] = i;
            LOG_E("SUBMITURB %d (ep 0x%02x, stream %d) failed: %d %s", i, urbs[i].endpoint, stream_id, errno, strerror(errno));
            break;
        }
        pending[i] = 1;
    }

    if (ret == 0) {
        long long deadline = now_ms() + timeout_ms;
        while (any_pending(pending)) {
            long long left = deadline - now_ms();
            if (left <= 0) { ret = UAS_TIMEOUT; break; }
            struct pollfd pfd = { .fd = fd, .events = POLLOUT | POLLWRNORM };
            int p = poll(&pfd, 1, (int) left);
            if (p < 0 && errno != EINTR) { ret = -errno; break; }
            if (pfd.revents & (POLLERR | POLLHUP)) { ret = -ENODEV; break; }
            int r = reap_ready(fd, urbs, pending);
            if (r < 0) { ret = r; break; }
        }
    }
    if (any_pending(pending)) discard_all(fd, urbs, pending);

    out[0] = urbs[U_STATUS].status;  out[1] = urbs[U_STATUS].actual_length;
    out[2] = urbs[U_DATA].status;    out[3] = urbs[U_DATA].actual_length;
    out[4] = urbs[U_COMMAND].status; out[5] = urbs[U_COMMAND].actual_length;
    (*env)->SetIntArrayRegion(env, result, 0, 7, out);
    if (ret == 0) {
        (*env)->SetByteArrayRegion(env, status, 0, status_length, (jbyte *) sbuf);
        if (dbuf && data_in && urbs[U_DATA].actual_length > 0) {
            (*env)->SetByteArrayRegion(env, data, data_offset, urbs[U_DATA].actual_length, (jbyte *) dbuf);
        }
    }
    if (any_pending(pending)) {
        /* The kernel still holds these URBs and will write into them when they are
         * reaped, by a later call's REAPURBNDELAY. Freeing them would let it write into
         * memory that has been reused, so they are leaked instead: at most a few KiB
         * per drive that has stopped answering altogether. */
        if (ret == 0) ret = UAS_TIMEOUT;
        return ret;
    }
    free(urbs); free(cbuf); free(sbuf); free(dbuf);
    return ret;
}

/*
 * The name of the kernel driver bound to interface, or NULL when none is (ENODATA) or
 * the call fails. Read before the app claims the interface: "uas" means Android's own
 * driver had the drive, which it binds only when the host has streams and the drive is
 * not on the kernel's list of devices whose UAS is broken.
 */
JNIEXPORT jstring JNICALL
Java_me_jahnen_libaums_core_uas_UasNative_kernelDriver(JNIEnv *env, jobject thiz, jint fd, jint interface) {
    struct usbdevfs_getdriver gd;
    memset(&gd, 0, sizeof(gd));
    gd.interface = (unsigned int) interface;
    if (ioctl(fd, USBDEVFS_GETDRIVER, &gd) < 0) return NULL;
    gd.driver[USBDEVFS_MAXDRIVERNAME] = 0;
    return (*env)->NewStringUTF(env, gd.driver);
}
