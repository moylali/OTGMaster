package me.jahnen.libaums.core.uas

import java.io.IOException

/**
 * LOCAL PATCH (docs/VENDOR_FIXES.md V32): one UAS command exchange: the status and data
 * transfers are queued on stream [tag], then the Command IU is sent, and the call returns
 * when all of them have completed or [timeoutMs] has passed.
 *
 * An interface, so UasBlockDevice can be tested without a device.
 */
interface UasTransport {
    /** Streams allocated on the status and data pipes; tags run from 1 to this. */
    val streams: Int

    /**
     * @param data the data phase's buffer, or null for a command without one
     * @param dataIn the direction of the data phase
     * @param status receives the IU the status pipe returned
     * @throws UasTimeout if the exchange did not complete in time
     * @throws IOException for a transfer that failed (the message says which pipe)
     */
    @Throws(IOException::class)
    fun exchange(
        tag: Int,
        commandIu: ByteArray,
        data: ByteArray?, dataOffset: Int, dataLength: Int, dataIn: Boolean,
        status: ByteArray,
        timeoutMs: Int,
    ): Result

    /** How many bytes each pipe moved. */
    class Result(val statusLength: Int, val dataLength: Int)

    /** Clears a halt on a pipe after a stall. */
    @Throws(IOException::class)
    fun clearHalt(endpointAddress: Int)
}

class UasTimeout(message: String) : IOException(message)

/** A pipe stalled; [endpointAddress] needs a CLEAR_FEATURE(ENDPOINT_HALT). */
class UasStall(val endpointAddress: Int, message: String) : IOException(message)
