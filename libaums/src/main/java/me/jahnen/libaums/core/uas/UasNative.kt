package me.jahnen.libaums.core.uas

/**
 * LOCAL PATCH (docs/VENDOR_FIXES.md V32): the usbfs calls in src/c/uas.c. Each returns 0
 * or a count on success and a negative errno on failure.
 *
 * The JNI names are Java_me_jahnen_libaums_core_uas_UasNative_*: the release build keeps
 * this class's name and its native methods (proguard-rules.pro keeps every class with
 * native methods).
 */
object UasNative {
    init {
        System.loadLibrary("usb-lib")
    }

    const val ETIMEDOUT = 110
    const val EPIPE = 32
    const val ENODEV = 19

    external fun allocStreams(fd: Int, numStreams: Int, endpoints: IntArray): Int
    external fun freeStreams(fd: Int, endpoints: IntArray): Int
    external fun clearHalt(fd: Int, endpoint: Int): Int
    external fun resetDevice(fd: Int): Int

    /** The kernel driver bound to [interfaceNumber] ("uas", "usb-storage"), or null for none. */
    external fun kernelDriver(fd: Int, interfaceNumber: Int): String?

    /**
     * @param result receives, in order: the status URB's status and length, the data
     *   URB's, the command URB's, and the index of the URB a submit failed on (or -1)
     */
    external fun exchange(
        fd: Int,
        commandEndpoint: Int, command: ByteArray,
        statusEndpoint: Int, status: ByteArray,
        dataEndpoint: Int, data: ByteArray?, dataOffset: Int, dataLength: Int,
        streamId: Int, timeoutMs: Int, result: IntArray,
    ): Int
}
