package app.fayaz.otgmaster.usb

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.util.Log
import app.fayaz.otgmaster.block.RawBlockDevice
import me.jahnen.libaums.core.driver.BlockDeviceDriver
import me.jahnen.libaums.core.driver.BlockDeviceDriverFactory
import me.jahnen.libaums.core.driver.scsi.ScsiBlockDevice
import me.jahnen.libaums.core.driver.scsi.TransportGaveUp
import me.jahnen.libaums.core.uas.UasBlockDevice
import me.jahnen.libaums.core.uas.UasCommunication
import me.jahnen.libaums.core.uas.UasDescriptors
import me.jahnen.libaums.core.usb.UsbCommunication
import me.jahnen.libaums.core.usb.UsbCommunicationFactory
import java.io.IOException

class LibaumsRawBlockDeviceOpener(private val context: Context) {
    private val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
    private val quirks = UsbTransferQuirks(context)

    init {
        // libaums' own retries, Reset Recoveries and port resets, one line each, into
        // the app's log so "Report issue" carries them (libaums V22). Capped per open,
        // like LibaumsRawBlockDevice's own lines, so a drive failing in a loop cannot
        // push the rest of the history out of the report's budget.
        me.jahnen.libaums.core.usb.UsbDiagnostics.sink = { line ->
            if (libaumsLines.incrementAndGet() <= MAX_LIBAUMS_LINES) app.fayaz.otgmaster.OtgMasterState.log(line)
        }
    }

    /**
     * Opens every attached mass-storage device not already in [excludeDeviceKeys] (e.g.
     * already-mounted devices, keyed by [UsbDeviceDescriber.stableKey]), so the UI can let
     * the user pick which one to unlock instead of only ever surfacing a single "next" device.
     */
    fun openAllAvailable(excludeDeviceKeys: Set<String> = emptySet()): List<OpenedUsbBlockDevice> {
        val opened = mutableListOf<OpenedUsbBlockDevice>()
        notOpened.clear()
        for (device in usbManager.deviceList.values) {
            val name = UsbDeviceDescriber.friendlyName(device, 0)
            val supportedInterfaces = device.supportedMassStorageInterfaces()
            if (supportedInterfaces.isEmpty()) {
                notOpened += "$name: " + if (app.fayaz.otgmaster.mtp.MtpSession.isMtpDevice(device))
                    "a phone or camera (MTP/PTP), not a USB drive; it is opened as one instead"
                else "no USB mass-storage interface (${UsbDeviceDescriber.interfaceSummary(device)})"
                continue
            }
            val hasPermission = usbManager.hasPermission(device)
            if (UsbDeviceDescriber.stableKey(device, hasPermission) in excludeDeviceKeys) continue
            if (!hasPermission) {
                Log.w(TAG, "${device.deviceName}: missing USB permission")
                notOpened += "$name: no USB permission yet"
                continue
            }

            val errors = mutableListOf<String>()
            for (candidate in supportedInterfaces) {
                try {
                    Log.i(TAG, "Opening ${device.deviceName} interface ${candidate.usbInterface.id}")
                    val blockDevice = open(device, candidate)
                    opened += OpenedUsbBlockDevice(device, candidate.usbInterface, blockDevice)
                    errors.clear()
                    break
                } catch (error: Exception) {
                    Log.e(TAG, "Failed opening ${device.deviceName}", error)
                    errors += "interface ${candidate.usbInterface.id}: ${app.fayaz.otgmaster.reasonOf(error)}"
                }
            }
            if (errors.isNotEmpty()) notOpened += "$name: ${errors.joinToString("; ")}"
        }
        return opened
    }

    /**
     * Why each attached device the last [openAllAvailable] skipped or failed was not opened,
     * one line per device, for the app's log: "Could not open" alone left every report
     * asking the reporter for more (#71, #87, #97).
     */
    val notOpened = mutableListOf<String>()

    private fun open(device: UsbDevice, candidate: InterfaceCandidate): RawBlockDevice {
        val communication = UsbCommunicationFactory.createUsbCommunication(
            usbManager,
            device,
            candidate.usbInterface,
            candidate.outEndpoint,
            candidate.inEndpoint,
        )

        // The drive's UAS setting on the same interface, if it has one. See openOverUas.
        val uasSetting = device.uasSettingOf(candidate.usbInterface.id)
        var lunCount = 0
        try {
            val maxLun = ByteArray(1)
            communication.controlTransfer(0xA1, 0xFE, 0, candidate.usbInterface.id, maxLun, 1)
            // Bulk-Only allows LUNs 0 to 15; anything else in this byte is noise.
            lunCount = maxLun[0].toInt().coerceIn(0, 15)

            return pickLun(
                lunCount + 1,
                open = { lun ->
                    val driver = BlockDeviceDriverFactory.createBlockDevice(communication, lun.toByte())
                    Log.i(TAG, "Initializing LUN $lun")
                    val scsi = driver as? ScsiBlockDevice
                    if (uasSetting != null && lunCount == 0 && scsi != null) {
                        // A UAS drive to fall back on: a short Bulk-Only budget, so one
                        // that does not answer gets to UAS in about 10 s rather than 27.
                        scsi.initTransferAttempts = QUICK_INIT_ATTEMPTS
                        try { scsi.init() } finally { scsi.initTransferAttempts = null }
                    } else {
                        driver.init()
                    }
                    Log.i(TAG, "Initialized LUN $lun: blockSize=${driver.blockSize}, blocks=${driver.blocks}")
                    wrap(device, driver, communication, lun, lunCount + 1,
                        "bulk in/out %d/%d B".format(candidate.inEndpoint.maxPacketSize, candidate.outEndpoint.maxPacketSize))
                },
                // Before the device is handed out, so the size is settled with
                // nothing mounted on top of it. See probeTransferSize.
                reads = { it.probeTransferSize() },
                log = { app.fayaz.otgmaster.OtgMasterState.log(it) },
            )
        } catch (error: Exception) {
            communication.close()
            if (error is TransportGaveUp && lunCount == 0 && uasSetting != null) {
                return openOverUas(device, uasSetting, error)
            }
            throw error
        }
    }

    /**
     * Logs the drive's identity and wraps [driver] for the app. In the app's own log, so a
     * feedback report carries it. The USB failures in #29, #71 and #88 could not be
     * compared against each other for want of this: the drive's identity, the endpoint
     * sizes and the phone's kernel were all missing. No serial number — see
     * UsbTransferQuirks and FeedbackPayload on why.
     */
    private fun wrap(
        device: UsbDevice, driver: BlockDeviceDriver, communication: UsbCommunication,
        lun: Int, luns: Int, transport: String,
    ): LibaumsRawBlockDevice {
        libaumsLines.set(0)
        app.fayaz.otgmaster.OtgMasterState.log(
            "USB: %04x:%04x %s %s, LUN %d of %d, %d blocks of %d B; %s; %s %s, Android %s, kernel %s"
                .format(
                    device.vendorId, device.productId,
                    device.manufacturerName ?: "?", device.productName ?: "?",
                    lun, luns, driver.blocks, driver.blockSize, transport,
                    android.os.Build.MANUFACTURER, android.os.Build.MODEL,
                    android.os.Build.VERSION.RELEASE, System.getProperty("os.version"),
                )
        )
        return LibaumsRawBlockDevice(
            driver,
            communication,
            rememberedTransferBytes = quirks.transferBytes(device.vendorId, device.productId),
            onTransferSizeLowered = { quirks.remember(device.vendorId, device.productId, it) },
            describeWhenStuck = { describeStuck(device) },
        )
    }

    /**
     * Opens the drive over USB Attached SCSI, after Bulk-Only got no answer at all.
     *
     * Issue #304 (Kingston XS1000 0951:1780, Retroid Pocket 6): Android's uas driver binds
     * the drive at every plug-in and talks UAS to it, and after that the drive answers no
     * Bulk-Only command until a USB reset. A reset does not help on Android: the uas driver
     * binds again during it (usbfs has no reset hooks) and uses the drive before the app can
     * claim it back. So the app speaks UAS too. Bulk-Only stays the first choice, since it is
     * the transport every other drive has been opened with, and Linux keeps a long list of
     * bridges whose UAS is broken.
     *
     * Single-unit drives only, like the rest of this fallback. If UAS fails as well, its error
     * is thrown, with the Bulk-Only one beside it.
     */
    private fun openOverUas(device: UsbDevice, setting: UsbInterface, bulkOnly: TransportGaveUp): RawBlockDevice {
        val log = { line: String -> app.fayaz.otgmaster.OtgMasterState.log(line) }
        log("USB: no answer over Bulk-Only; the drive also offers UAS (interface ${setting.id}, " +
            "setting ${setting.alternateSetting}), trying that")
        val raw = usbManager.openDevice(device)?.let { c -> try { c.rawDescriptors } finally { c.close() } }
        var why = "no descriptors"
        val pipes = raw?.let { UasDescriptors.parse(it, setting.id) { reason -> why = reason } }
        if (pipes == null) {
            log("USB: UAS not usable: $why")
            throw bulkOnly
        }
        if (pipes.maxStreams == 0) {
            // Below SuperSpeed, UAS has no streams and uses Read/Write Ready IUs instead,
            // which UasBlockDevice does not implement yet.
            log("USB: UAS not usable: the drive is not at SuperSpeed (no streams)")
            throw bulkOnly
        }
        val communication = try {
            UasCommunication(usbManager, device, setting, pipes)
        } catch (e: Exception) {
            log("USB: UAS could not be set up: ${app.fayaz.otgmaster.reasonOf(e)}")
            e.addSuppressed(bulkOnly)
            throw e
        }
        try {
            val driver = UasBlockDevice(communication, 0)
            driver.init()
            val opened = wrap(device, driver, communication, 0, 1,
                "UAS, %d streams, max packet %d B".format(communication.streams, communication.inEndpoint.maxPacketSize))
            opened.probeTransferSize()
            return opened
        } catch (e: Exception) {
            communication.close()
            log("USB: UAS failed too: ${app.fayaz.otgmaster.reasonOf(e)}")
            e.addSuppressed(bulkOnly)
            throw e
        }
    }

    /** The UAS alternate setting of interface [id], as Android lists it, or null. */
    private fun UsbDevice.uasSettingOf(id: Int): UsbInterface? =
        (0 until interfaceCount).map { getInterface(it) }.firstOrNull {
            it.id == id && it.interfaceClass == UsbConstants.USB_CLASS_MASS_STORAGE &&
                it.interfaceProtocol == UasDescriptors.PROTOCOL_UAS
        }

    /**
     * What Android sees of [device] once it has stopped answering: whether it is still
     * attached at the same address, whether Android itself has a removable volume mounted
     * (its own mount takes the drive back), and the drive's USB version and interfaces (a
     * UAS interface beside Bulk-Only says the kernel could have claimed it). No names or
     * serial numbers: the count and states are enough to tell the cases apart.
     */
    private fun describeStuck(device: UsbDevice): String {
        val now = usbManager.deviceList.values
        val same = now.any { it.deviceName == device.deviceName }
        val sameModel = now.count { it.vendorId == device.vendorId && it.productId == device.productId }
        val attached = when {
            same -> "still attached at the same address"
            sameModel > 0 -> "attached again at a new address"
            else -> "no longer attached"
        }
        val volumes = runCatching {
            context.getSystemService(android.os.storage.StorageManager::class.java).storageVolumes
                .filter { it.isRemovable }.map { it.state }
        }.getOrDefault(emptyList())
        val androidVolumes = if (volumes.isEmpty()) "no removable volume" else
            "removable volumes ${volumes.joinToString()}"
        return "after the failure Android says: the drive is $attached; $androidVolumes; " +
            "USB ${device.version}, ${UsbDeviceDescriber.interfaceSummary(device)}"
    }

    private fun UsbDevice.supportedMassStorageInterfaces(): List<InterfaceCandidate> {
        return (0 until interfaceCount).mapNotNull { index ->
            val usbInterface = getInterface(index)
            if (usbInterface.interfaceClass != UsbConstants.USB_CLASS_MASS_STORAGE ||
                usbInterface.interfaceSubclass != INTERFACE_SUBCLASS_SCSI ||
                usbInterface.interfaceProtocol != INTERFACE_PROTOCOL_BULK_ONLY
            ) {
                return@mapNotNull null
            }

            var inEndpoint: UsbEndpoint? = null
            var outEndpoint: UsbEndpoint? = null
            for (endpointIndex in 0 until usbInterface.endpointCount) {
                val endpoint = usbInterface.getEndpoint(endpointIndex)
                if (endpoint.type != UsbConstants.USB_ENDPOINT_XFER_BULK) continue
                if (endpoint.direction == UsbConstants.USB_DIR_IN) {
                    inEndpoint = endpoint
                } else if (endpoint.direction == UsbConstants.USB_DIR_OUT) {
                    outEndpoint = endpoint
                }
            }

            val input = inEndpoint ?: return@mapNotNull null
            val output = outEndpoint ?: return@mapNotNull null
            InterfaceCandidate(usbInterface, input, output)
        }
    }

    private data class InterfaceCandidate(
        val usbInterface: UsbInterface,
        val inEndpoint: UsbEndpoint,
        val outEndpoint: UsbEndpoint,
    )

    data class OpenedUsbBlockDevice(
        val usbDevice: UsbDevice,
        val usbInterface: UsbInterface,
        val blockDevice: RawBlockDevice,
    ) {
        // Permission was already confirmed before this was constructed (see openAllAvailable).
        val deviceKey: String get() = UsbDeviceDescriber.stableKey(usbDevice, hasPermission = true)
    }

    private companion object {
        const val TAG = "OTGMaster"
        /** See the init block. About one failing request's worth, as in LibaumsRawBlockDevice. */
        const val MAX_LIBAUMS_LINES = 12
        val libaumsLines = java.util.concurrent.atomic.AtomicInteger(0)
        const val INTERFACE_SUBCLASS_SCSI = 6
        const val INTERFACE_PROTOCOL_BULK_ONLY = 80
        /**
         * Bulk-Only attempts per command on the first open of a drive that also offers UAS.
         * Two keeps the one Reset Recovery that issue #284's drive needed ("recovered after
         * 1 failed attempt"), and costs about 10 s on a drive that does not answer, where
         * the full six cost about 27 s in #304.
         */
        const val QUICK_INIT_ATTEMPTS = 2
    }
}
