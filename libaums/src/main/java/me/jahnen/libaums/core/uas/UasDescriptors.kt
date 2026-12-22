package me.jahnen.libaums.core.uas

/**
 * LOCAL PATCH (docs/VENDOR_FIXES.md V32): the four pipes of a UAS interface, found in the
 * device's raw descriptors.
 *
 * UAS names its pipes with a class-specific Pipe Usage descriptor (type 0x24, UAS 1.0
 * 5.3.3.1) after each endpoint, and Android's UsbEndpoint does not expose it, so it is
 * read from UsbDeviceConnection.getRawDescriptors(). At SuperSpeed every bulk endpoint
 * also has a SuperSpeed Endpoint Companion descriptor (type 0x30), whose low five bits
 * say how many streams the endpoint supports (2^n). UAS needs streams at SuperSpeed and
 * none below it, so [maxStreams] 0 means the drive is not running at SuperSpeed.
 */
data class UasPipes(
    val interfaceNumber: Int,
    val alternateSetting: Int,
    val command: Int,
    val status: Int,
    val dataIn: Int,
    val dataOut: Int,
    /** The smallest stream count the status and data pipes all support; 0 for none. */
    val maxStreams: Int,
)

object UasDescriptors {
    const val PROTOCOL_UAS = 0x62

    private const val TYPE_INTERFACE = 0x04
    private const val TYPE_ENDPOINT = 0x05
    private const val TYPE_PIPE_USAGE = 0x24
    private const val TYPE_SS_COMPANION = 0x30

    private const val PIPE_COMMAND = 1
    private const val PIPE_STATUS = 2
    private const val PIPE_DATA_IN = 3
    private const val PIPE_DATA_OUT = 4

    /**
     * The UAS pipes of [interfaceNumber], or null with the reason in [why] when the
     * descriptors do not describe a complete UAS setting there.
     */
    fun parse(raw: ByteArray, interfaceNumber: Int, why: (String) -> Unit = {}): UasPipes? {
        var i = 0
        var inUas = false
        var alt = -1
        var lastEndpoint = -1
        var lastEndpointStreams = 0
        val pipes = HashMap<Int, Int>()          // pipe ID -> endpoint address
        val streams = HashMap<Int, Int>()        // endpoint address -> max streams
        while (i + 1 < raw.size) {
            val len = raw[i].toInt() and 0xFF
            val type = raw[i + 1].toInt() and 0xFF
            if (len < 2 || i + len > raw.size) break
            when (type) {
                TYPE_INTERFACE -> if (len >= 9) {
                    if (inUas && pipes.size == 4) break      // a complete setting was read
                    val number = raw[i + 2].toInt() and 0xFF
                    val protocol = raw[i + 7].toInt() and 0xFF
                    val cls = raw[i + 5].toInt() and 0xFF
                    inUas = number == interfaceNumber && cls == 0x08 && protocol == PROTOCOL_UAS
                    if (inUas) {
                        alt = raw[i + 3].toInt() and 0xFF
                        pipes.clear(); streams.clear()
                    }
                    lastEndpoint = -1
                }
                TYPE_ENDPOINT -> if (inUas && len >= 7) {
                    lastEndpoint = raw[i + 2].toInt() and 0xFF
                    lastEndpointStreams = 0
                    streams[lastEndpoint] = 0
                }
                TYPE_SS_COMPANION -> if (inUas && lastEndpoint >= 0 && len >= 4) {
                    val n = raw[i + 3].toInt() and 0x1F
                    lastEndpointStreams = if (n == 0) 0 else 1 shl n
                    streams[lastEndpoint] = lastEndpointStreams
                }
                TYPE_PIPE_USAGE -> if (inUas && lastEndpoint >= 0 && len >= 3) {
                    pipes[raw[i + 2].toInt() and 0xFF] = lastEndpoint
                }
            }
            i += len
        }
        if (alt < 0) { why("no UAS setting on interface $interfaceNumber"); return null }
        val command = pipes[PIPE_COMMAND]
        val status = pipes[PIPE_STATUS]
        val dataIn = pipes[PIPE_DATA_IN]
        val dataOut = pipes[PIPE_DATA_OUT]
        if (command == null || status == null || dataIn == null || dataOut == null) {
            why("UAS setting $alt names pipes ${pipes.keys.sorted()}, not all of 1 to 4")
            return null
        }
        if (command and 0x80 != 0 || status and 0x80 == 0 || dataIn and 0x80 == 0 || dataOut and 0x80 != 0) {
            why("UAS setting $alt has a pipe on an endpoint of the wrong direction")
            return null
        }
        val maxStreams = listOf(status, dataIn, dataOut).minOf { streams[it] ?: 0 }
        return UasPipes(interfaceNumber, alt, command, status, dataIn, dataOut, maxStreams)
    }
}
