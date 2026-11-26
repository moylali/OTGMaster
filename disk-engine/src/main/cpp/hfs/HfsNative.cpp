/*
 * JNI bridge between OTG Master and libfshfs (read-only HFS+ and HFSX), the HFS+ sibling of
 * apfs/ApfsNative.cpp and built the same way: the volume is reached through a libbfio handle
 * whose read and seek call back into Kotlin's HfsNative.pread on the RawBlockDevice the HFS+
 * partition sits on, so libfshfs never sees a file descriptor.
 *
 * Every entry point names a file by its catalog node ID (the root folder is 2), looks it up,
 * does one thing and frees it again, except one cached entry for readFile, so a sequential
 * read of a large file does not repeat the catalog lookup for every chunk; it is freed on
 * unmount. Files HFS+ compresses (decmpfs: zlib, LZVN, LZFSE) are decompressed by libfshfs
 * through libfmos. Built without libyal's multi-threading: HfsFileSystem serialises every call.
 */

#include <jni.h>
#include <android/log.h>
#include <errno.h>
#include <string.h>
#include <sys/stat.h>
#include <string>
#include <vector>

extern "C" {
#include <common.h>
#include <types.h>
#include <libfshfs/definitions.h>
#include "libfshfs_volume.h"
#include "libfshfs_file_entry.h"
#include "libfshfs_libbfio.h"
#include "libfshfs_libcerror.h"
}

#define LOG_TAG "hfs-jni"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

/* The root folder's catalog node ID (kHFSRootFolderID). */
static const uint32_t ROOT_ID = 2;
/* Seconds from HFS+'s epoch (1904-01-01 UTC) to the Unix epoch. */
static const int64_t HFS_TO_UNIX = 2082844800LL;

struct otg_io {
    JavaVM *vm;
    jobject blockDevice;     /* global ref to the RawBlockDevice */
    jclass nativeClass;      /* global ref to HfsNative */
    jmethodID preadId;
    int64_t size;            /* partition size in bytes */
    int64_t pos;
    bool open;
};

struct otg_hfs {
    otg_io *io;
    libbfio_handle_t *bfio;
    libfshfs_volume_t *volume;
    /* One-entry cache for readFile (see the header comment). */
    uint32_t cachedId;
    libfshfs_file_entry_t *cached;
};

static thread_local int g_lastErrno = 0;

static JNIEnv *envFor(JavaVM *vm) {
    JNIEnv *env = nullptr;
    if (vm->GetEnv((void **) &env, JNI_VERSION_1_6) != JNI_OK) {
#ifdef __ANDROID__
        vm->AttachCurrentThread(&env, nullptr);
#else   /* the desktop JDK's jni.h takes void** (host unit tests) */
        vm->AttachCurrentThread((void **) &env, nullptr);
#endif
    }
    return env;
}

/* Logs libyal's error backtrace, then frees it. */
static void logError(const char *what, libcerror_error_t **error) {
    if (error == nullptr || *error == nullptr) {
        LOGE("%s", what);
        return;
    }
    char buf[1024];
    if (libcerror_error_backtrace_sprint(*error, buf, sizeof(buf)) > 0) LOGE("%s: %s", what, buf);
    else LOGE("%s", what);
    libcerror_error_free(error);
}

/* ------------------------------------------------------------------------ */
/* libbfio I/O handle over the Kotlin block device                          */
/* ------------------------------------------------------------------------ */

static int io_free(intptr_t **io_handle, libcerror_error_t **) {
    /* otg_io belongs to struct otg_hfs, which frees it after the volume. */
    *io_handle = nullptr;
    return 1;
}

static int io_clone(intptr_t **, intptr_t *, libcerror_error_t **) {
    return -1;   /* libfshfs never clones the handle it is given */
}

static int io_open(intptr_t *io_handle, int, libcerror_error_t **) {
    otg_io *io = (otg_io *) io_handle;
    io->open = true;
    io->pos = 0;
    return 1;
}

static int io_close(intptr_t *io_handle, libcerror_error_t **) {
    ((otg_io *) io_handle)->open = false;
    return 0;
}

static ssize_t io_read(intptr_t *io_handle, uint8_t *buffer, size_t size, libcerror_error_t **error) {
    otg_io *io = (otg_io *) io_handle;
    if (size == 0 || io->pos >= io->size) return 0;
    int64_t count = (int64_t) size;
    if (io->pos + count > io->size) count = io->size - io->pos;
    JNIEnv *env = envFor(io->vm);
    jbyteArray jbuf = env->NewByteArray((jsize) count);
    if (!jbuf) {
        env->ExceptionClear();
        libcerror_error_set(error, LIBCERROR_ERROR_DOMAIN_MEMORY, LIBCERROR_MEMORY_ERROR_INSUFFICIENT,
                            "io_read: cannot allocate %lld bytes", (long long) count);
        return -1;
    }
    jint n = env->CallStaticIntMethod(io->nativeClass, io->preadId, io->blockDevice,
                                      (jlong) io->pos, (jint) count, jbuf);
    if (env->ExceptionCheck()) { env->ExceptionClear(); n = -1; }
    if (n > 0) env->GetByteArrayRegion(jbuf, 0, n, (jbyte *) buffer);
    env->DeleteLocalRef(jbuf);
    if (n < 0) {
        libcerror_error_set(error, LIBCERROR_ERROR_DOMAIN_IO, LIBCERROR_IO_ERROR_READ_FAILED,
                            "io_read: %lld bytes at %lld failed", (long long) count, (long long) io->pos);
        return -1;
    }
    io->pos += n;
    return n;
}

static ssize_t io_write(intptr_t *, const uint8_t *, size_t, libcerror_error_t **error) {
    libcerror_error_set(error, LIBCERROR_ERROR_DOMAIN_IO, LIBCERROR_IO_ERROR_WRITE_FAILED,
                        "io_write: HFS+ is mounted read-only");
    return -1;
}

static off64_t io_seek(intptr_t *io_handle, off64_t offset, int whence, libcerror_error_t **error) {
    otg_io *io = (otg_io *) io_handle;
    int64_t base = whence == SEEK_SET ? 0 : whence == SEEK_CUR ? io->pos : io->size;
    int64_t next = base + offset;
    if (next < 0) {
        libcerror_error_set(error, LIBCERROR_ERROR_DOMAIN_IO, LIBCERROR_IO_ERROR_SEEK_FAILED,
                            "io_seek: negative offset");
        return -1;
    }
    io->pos = next;
    return next;
}

static int io_exists(intptr_t *, libcerror_error_t **) { return 1; }

static int io_is_open(intptr_t *io_handle, libcerror_error_t **) {
    return ((otg_io *) io_handle)->open ? 1 : 0;
}

static int io_get_size(intptr_t *io_handle, size64_t *size, libcerror_error_t **) {
    *size = (size64_t) ((otg_io *) io_handle)->size;
    return 1;
}

/* ------------------------------------------------------------------------ */
/* Handle lifecycle                                                          */
/* ------------------------------------------------------------------------ */

static void freeHandle(JNIEnv *env, otg_hfs *h) {
    libcerror_error_t *error = nullptr;
    if (h->cached) libfshfs_file_entry_free(&h->cached, nullptr);
    if (h->volume) {
        libfshfs_volume_close(h->volume, nullptr);
        libfshfs_volume_free(&h->volume, nullptr);
    }
    if (h->bfio) {
        if (libbfio_handle_free(&h->bfio, &error) != 1) logError("libbfio_handle_free", &error);
    }
    if (h->io) {
        if (h->io->blockDevice) env->DeleteGlobalRef(h->io->blockDevice);
        if (h->io->nativeClass) env->DeleteGlobalRef(h->io->nativeClass);
        delete h->io;
    }
    delete h;
}

/* Opens the HFS+ or HFSX volume on `device`; null with g_lastErrno set if it does not open. */
static otg_hfs *openVolume(JNIEnv *env, jclass clazz, jobject device, jlong size) {
    libcerror_error_t *error = nullptr;
    otg_hfs *h = new otg_hfs();
    h->io = new otg_io();
    env->GetJavaVM(&h->io->vm);
    h->io->blockDevice = env->NewGlobalRef(device);
    h->io->nativeClass = (jclass) env->NewGlobalRef(clazz);
    h->io->preadId = env->GetStaticMethodID(clazz, "pread",
            "(Lapp/fayaz/otgmaster/block/RawBlockDevice;JI[B)I");
    h->io->size = size;
    if (!h->io->preadId) { env->ExceptionClear(); g_lastErrno = EINVAL; freeHandle(env, h); return nullptr; }

    if (libbfio_handle_initialize(&h->bfio, (intptr_t *) h->io, io_free, io_clone, io_open, io_close,
                                  io_read, io_write, io_seek, io_exists, io_is_open, io_get_size,
                                  LIBBFIO_FLAG_IO_HANDLE_MANAGED, &error) != 1) {
        logError("libbfio_handle_initialize", &error);
        g_lastErrno = ENOMEM; freeHandle(env, h); return nullptr;
    }
    if (libfshfs_volume_initialize(&h->volume, &error) != 1) {
        logError("libfshfs_volume_initialize", &error);
        g_lastErrno = ENOMEM; freeHandle(env, h); return nullptr;
    }
    if (libfshfs_volume_open_file_io_handle(h->volume, h->bfio, LIBFSHFS_OPEN_READ, &error) != 1) {
        logError("libfshfs_volume_open_file_io_handle", &error);
        g_lastErrno = EINVAL; freeHandle(env, h); return nullptr;
    }
    return h;
}

static otg_hfs *H(jlong handle) { return (otg_hfs *) (intptr_t) handle; }

/* Looks up a file entry by catalog node ID; ENOENT if there is none. */
static libfshfs_file_entry_t *entryById(otg_hfs *h, jlong id) {
    libcerror_error_t *error = nullptr;
    libfshfs_file_entry_t *entry = nullptr;
    if ((uint32_t) id == ROOT_ID) {
        if (libfshfs_volume_get_root_directory(h->volume, &entry, &error) != 1) {
            logError("libfshfs_volume_get_root_directory", &error);
            g_lastErrno = EIO;
            return nullptr;
        }
        return entry;
    }
    int rc = libfshfs_volume_get_file_entry_by_identifier(h->volume, (uint32_t) id, &entry, &error);
    if (rc != 1) {
        if (rc < 0) logError("libfshfs_volume_get_file_entry_by_identifier", &error);
        g_lastErrno = rc == 0 ? ENOENT : EIO;
        return nullptr;
    }
    return entry;
}

static jlong hfsMillis(uint32_t t) { return t == 0 ? 0 : (jlong) (((int64_t) t - HFS_TO_UNIX) * 1000); }

/* Builds an HfsNode for `entry`; null with g_lastErrno set on failure. */
static jobject toNode(JNIEnv *env, libfshfs_file_entry_t *entry, const char *nameOverride) {
    libcerror_error_t *error = nullptr;
    uint32_t id = 0, ctime = 0, mtime = 0, atime = 0;
    size64_t size = 0;
    uint16_t mode = 0;
    if (libfshfs_file_entry_get_identifier(entry, &id, &error) != 1 ||
        libfshfs_file_entry_get_file_mode(entry, &mode, &error) != 1 ||
        libfshfs_file_entry_get_size(entry, &size, &error) != 1) {
        logError("file entry attributes", &error);
        g_lastErrno = EIO;
        return nullptr;
    }
    /* A missing time reads as 0, not an error. */
    libfshfs_file_entry_get_creation_time(entry, &ctime, nullptr);
    libfshfs_file_entry_get_modification_time(entry, &mtime, nullptr);
    libfshfs_file_entry_get_access_time(entry, &atime, nullptr);

    std::string name;
    if (nameOverride) {
        name = nameOverride;
    } else {
        size_t nameSize = 0;
        if (libfshfs_file_entry_get_utf8_name_size(entry, &nameSize, &error) == 1 && nameSize > 0) {
            std::vector<uint8_t> buf(nameSize);
            if (libfshfs_file_entry_get_utf8_name(entry, buf.data(), nameSize, &error) == 1)
                name.assign((const char *) buf.data());
            else logError("libfshfs_file_entry_get_utf8_name", &error);
        } else if (error) {
            logError("libfshfs_file_entry_get_utf8_name_size", &error);
        }
    }

    jclass cls = env->FindClass("app/fayaz/otgmaster/hfs/HfsNode");
    jmethodID ctor = env->GetMethodID(cls, "<init>", "(JLjava/lang/String;ZJJJJ)V");
    jstring jname = env->NewStringUTF(name.c_str());
    if (!jname) { env->ExceptionClear(); jname = env->NewStringUTF("?"); }
    bool dir = S_ISDIR(mode);
    jobject node = env->NewObject(cls, ctor, (jlong) id, jname, (jboolean) dir,
                                  (jlong) (dir ? 0 : size), hfsMillis(ctime), hfsMillis(mtime), hfsMillis(atime));
    env->DeleteLocalRef(jname);
    env->DeleteLocalRef(cls);
    return node;
}

/* ------------------------------------------------------------------------ */
/* JNI                                                                       */
/* ------------------------------------------------------------------------ */

extern "C" {

JNIEXPORT jlong JNICALL
Java_app_fayaz_otgmaster_hfs_HfsNative_mount(JNIEnv *env, jclass clazz, jobject device, jlong size) {
    otg_hfs *h = openVolume(env, clazz, device, size);
    return h ? (jlong) (intptr_t) h : 0;
}

JNIEXPORT jint JNICALL
Java_app_fayaz_otgmaster_hfs_HfsNative_unmount(JNIEnv *env, jclass, jlong handle) {
    if (handle) freeHandle(env, H(handle));
    return 0;
}

JNIEXPORT jint JNICALL
Java_app_fayaz_otgmaster_hfs_HfsNative_lastErrno(JNIEnv *, jclass) {
    return g_lastErrno;
}

JNIEXPORT jstring JNICALL
Java_app_fayaz_otgmaster_hfs_HfsNative_volumeLabel(JNIEnv *env, jclass, jlong handle) {
    size_t n = 0;
    std::string name;
    if (libfshfs_volume_get_utf8_name_size(H(handle)->volume, &n, nullptr) == 1 && n > 0) {
        std::vector<uint8_t> buf(n);
        if (libfshfs_volume_get_utf8_name(H(handle)->volume, buf.data(), n, nullptr) == 1)
            name.assign((const char *) buf.data());
    }
    return env->NewStringUTF(name.c_str());
}

JNIEXPORT jobject JNICALL
Java_app_fayaz_otgmaster_hfs_HfsNative_root(JNIEnv *env, jclass, jlong handle) {
    libfshfs_file_entry_t *entry = entryById(H(handle), (jlong) ROOT_ID);
    if (!entry) return nullptr;
    jobject node = toNode(env, entry, "");
    libfshfs_file_entry_free(&entry, nullptr);
    return node;
}

JNIEXPORT jobjectArray JNICALL
Java_app_fayaz_otgmaster_hfs_HfsNative_readDir(JNIEnv *env, jclass, jlong handle, jlong id) {
    libcerror_error_t *error = nullptr;
    otg_hfs *h = H(handle);
    libfshfs_file_entry_t *dir = entryById(h, id);
    if (!dir) return nullptr;
    int count = 0;
    if (libfshfs_file_entry_get_number_of_sub_file_entries(dir, &count, &error) != 1) {
        logError("libfshfs_file_entry_get_number_of_sub_file_entries", &error);
        libfshfs_file_entry_free(&dir, nullptr);
        g_lastErrno = ENOTDIR;
        return nullptr;
    }
    std::vector<jobject> nodes;
    nodes.reserve(count);
    for (int i = 0; i < count; i++) {
        libfshfs_file_entry_t *child = nullptr;
        if (libfshfs_file_entry_get_sub_file_entry_by_index(dir, i, &child, &error) != 1) {
            logError("libfshfs_file_entry_get_sub_file_entry_by_index", &error);
            continue;   /* one unreadable entry should not hide the rest of the folder */
        }
        jobject node = toNode(env, child, nullptr);
        libfshfs_file_entry_free(&child, nullptr);
        if (node) nodes.push_back(node);
    }
    libfshfs_file_entry_free(&dir, nullptr);
    jclass cls = env->FindClass("app/fayaz/otgmaster/hfs/HfsNode");
    jobjectArray out = env->NewObjectArray((jsize) nodes.size(), cls, nullptr);
    for (size_t i = 0; i < nodes.size(); i++) {
        env->SetObjectArrayElement(out, (jsize) i, nodes[i]);
        env->DeleteLocalRef(nodes[i]);
    }
    env->DeleteLocalRef(cls);
    return out;
}

JNIEXPORT jint JNICALL
Java_app_fayaz_otgmaster_hfs_HfsNative_readFile(JNIEnv *env, jclass, jlong handle, jlong id, jlong offset,
                                                jint size, jbyteArray buffer, jint bufferOffset) {
    libcerror_error_t *error = nullptr;
    otg_hfs *h = H(handle);
    if (size <= 0) return 0;
    if (!h->cached || h->cachedId != (uint32_t) id) {
        if (h->cached) libfshfs_file_entry_free(&h->cached, nullptr);
        h->cached = entryById(h, id);
        if (!h->cached) return -g_lastErrno;
        h->cachedId = (uint32_t) id;
    }
    std::vector<uint8_t> buf(size);
    ssize_t n = libfshfs_file_entry_read_buffer_at_offset(h->cached, buf.data(), (size_t) size,
                                                          (off64_t) offset, &error);
    if (n < 0) {
        logError("libfshfs_file_entry_read_buffer_at_offset", &error);
        /* Drop the cached entry: a failed read may have left its state behind. */
        libfshfs_file_entry_free(&h->cached, nullptr);
        return -EIO;
    }
    if (n > 0) env->SetByteArrayRegion(buffer, bufferOffset, (jsize) n, (const jbyte *) buf.data());
    return (jint) n;
}

} /* extern "C" */
