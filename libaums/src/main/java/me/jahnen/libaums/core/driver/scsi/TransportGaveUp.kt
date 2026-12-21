package me.jahnen.libaums.core.driver.scsi

import java.io.IOException

/**
 * LOCAL PATCH (docs/VENDOR_FIXES.md V32): a command got no usable answer over the bulk
 * pipes after every attempt and Reset Recovery. The drive never replied at the transport
 * level, which is different from a SCSI error, where the drive did reply.
 *
 * It is a subclass of IOException with the message upstream used, so every caller that
 * matched on either still does. The opener catches this type to decide when to try the
 * drive over UAS instead (issue #304).
 */
class TransportGaveUp(message: String, cause: Throwable?) : IOException(message, cause)
