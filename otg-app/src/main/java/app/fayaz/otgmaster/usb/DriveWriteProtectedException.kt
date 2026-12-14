package app.fayaz.otgmaster.usb

import java.io.IOException

/**
 * The drive refused a write with SCSI DATA PROTECT: it is write-protected, by a lock
 * switch or, in a worn-out flash drive, by its own controller. Thrown at the first refusal,
 * without retries, so Format, Encrypt and file writes stop with a reason the user can act on.
 */
class DriveWriteProtectedException(cause: Throwable) :
    IOException("the drive is write-protected: it refuses every write", cause)
