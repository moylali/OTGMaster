package app.fayaz.otgmaster.engine

import android.content.Context
import android.net.Uri
import app.fayaz.otgmaster.MountedDrive
import app.fayaz.otgmaster.MountedDriveService
import app.fayaz.otgmaster.driveTitle
import app.fayaz.otgmaster.OtgMasterState
import app.fayaz.otgmaster.R
import app.fayaz.otgmaster.block.RawBlockDevice
import app.fayaz.otgmaster.fs.DetectedFilesystem
import app.fayaz.otgmaster.fs.FilesystemDetector
import app.fayaz.otgmaster.PlainPartition
import app.fayaz.otgmaster.reason
import app.fayaz.otgmaster.veracrypt.ContainerType
import app.fayaz.otgmaster.veracrypt.VeraCryptUnlocker
import app.fayaz.otgmaster.veracrypt.VolumeCandidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The work that changes what is mounted, outside MainActivity (architecture proposal,
 * Milestone 2b step 1; docs/ENGINE_SPLIT.md).
 *
 * The screen asks for an operation and gets its result; the coordinator does the device
 * work, adds or removes the drive in [OtgMasterState], and writes the log through
 * [OtgMasterState.log], which reaches the screen's log while one is alive and the report's
 * history always. What the screen shows about it (toasts, the form, the cards, saved
 * passwords) stays in the screen. Same process for now: step 2 puts the screens in `:ui`
 * and these calls behind a door, as Container Master's EngineProvider is.
 */
object MountCoordinator {
    private lateinit var appContext: Context

    /** Called once from OtgMasterApp.onCreate, before any activity. */
    fun init(context: Context) {
        appContext = context.applicationContext
        ScreenRelay.init(appContext)
        registerUsbReceiver()
        if (inMainProcess()) {
            followOperations()
            OtgMasterState.mountRequest = mountRequest
            // The hooks MainActivity used to install while it was alive (5c): the engine answers
            // them with or without a screen, and the screen moves to ":ui" in slice 6.
            OtgMasterState.unmountAllRequest = unmountAllRequest
            OtgMasterState.detachRequest = detachRequest
            OtgMasterState.onMountedChanged = ::mountedChanged
            // Read grants a previous process extended and could not revoke (it crashed or was killed).
            if (OtgMasterState.mountedDrives.isEmpty()) {
                app.fayaz.otgmaster.provider.VeraCryptDocumentProvider.revokeLeftoverGrants(appContext)
            }
        }
    }

    private val mainHandler by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }

    /**
     * After every change to the mounted list: MountedDriveService keeps the process unfrozen
     * while anything is mounted, the grants the provider extended for a drive that went are
     * revoked, and a partition mounting again closes its disconnected card (its history stays).
     */
    private fun mountedChanged(drives: List<MountedDrive>) {
        MountedDriveService.update(appContext, drives.map(::driveTitle))
        app.fayaz.otgmaster.provider.VeraCryptDocumentProvider.revokeExtendedGrants(appContext, drives.map { it.id }.toSet())
        OtgMasterState.clearDisconnectedFor(drives)
    }

    /**
     * Drives mounted without the service, because Android refused to start it (an OEM's rules,
     * or a race with the lock screen): asked again when a screen is up, which is when Android allows it.
     */
    fun ensureService() {
        val drives = OtgMasterState.mountedDrives.toList()
        if (drives.isNotEmpty() && !MountedDriveService.isRunning) MountedDriveService.update(appContext, drives.map(::driveTitle))
    }

    /**
     * Unmounts every drive (the benchmark and the E2E suite). Timed because an unmount on a
     * Huawei P20 Lite took over 90 s to be observed by the benchmark, with no app log at all
     * in that window and everything firing at once the moment the wait expired. removeDrive is
     * synchronous, so the mount list should empty the instant this body runs, which means the
     * body was not running. These timestamps say whether the delay is before the post is
     * serviced (main thread busy) or inside the unmount itself.
     */
    private val unmountAllRequest: () -> Unit = {
        val posted = System.currentTimeMillis()
        android.util.Log.i("OTGMaster", "unmountAll: posted to main thread")
        mainHandler.post {
            val entered = System.currentTimeMillis()
            android.util.Log.i("OTGMaster", "unmountAll: main thread entered after ${entered - posted}ms")
            OtgMasterState.mountedDrives.toList().forEach { unmount(it) }
            android.util.Log.i("OTGMaster", "unmountAll: done in ${System.currentTimeMillis() - entered}ms, " +
                "${OtgMasterState.mountedDrives.size} drive(s) still listed")
        }
    }

    /** A USB device going away as Android's detach broadcast would say it; see [OtgMasterState.detachRequest]. */
    private val detachRequest: (String) -> Unit = { deviceKey -> mainHandler.post { usbGone(null) { it == deviceKey } } }

    private fun log(line: String) = OtgMasterState.log(line)

    // ── Device state (2b step 2) ─────────────────────────────────────────────────────────────
    // What MainActivity kept per instance and the engine owns: the USB connections, the form's
    // candidates and the work in flight. Moved here unchanged; the screen still drives them, and
    // reads them through properties of the old names. They outlive an activity instance now, which
    // is why MainActivity.onDestroy leaves them to a successor that is already up.

    /** USB connections by device key, kept open while their partitions are offered or mounted. */
    val openedDevices: MutableMap<String, RawBlockDevice> = java.util.Collections.synchronizedMap(LinkedHashMap())
    /**
     * In-flight unmounts per USB device, so the shared connection is closed by the last one
     * rather than the first. An unmount removes the drive from the mounted list synchronously
     * and does the device work in a coroutine, so unmounting every partition at once emptied
     * the list before any coroutine ran. The first to reach the "am I the last partition?" test
     * then saw an empty list and closed the USB connection, and the partitions still flushing
     * metadata behind it failed with "MAX_RECOVERY_ATTEMPTS Exceeded". That is what stopped a
     * four-partition drive from ever surviving a remount.
     */
    val pendingUnmounts = java.util.concurrent.ConcurrentHashMap<String, Int>()
    /** The drives and partitions the unlock form offers. */
    val deviceCandidates = androidx.compose.runtime.mutableStateOf<List<app.fayaz.otgmaster.UsbDeviceCandidate>>(emptyList())
    /** A probe is running; set and read on the main thread. */
    @Volatile var isProbingDevices = false
    /**
     * The emulator's disk is being probed. A second probe while the disk was still flushing
     * after an exFAT unmount was slow and gave a different FileBlockDevice, which left a stale
     * accessibility node in the form (UiAutomator StaleObjectException).
     */
    @Volatile var isQemuProbing = false
    /**
     * Partitions with an unlock started and not finished, by unlock key, whichever path started
     * it. Auto mount puts the candidates back on the form while it unlocks them, so the form
     * offered Unlock & mount for a partition already being unlocked, and the second unlock
     * waited on the device mutex and mounted it again: two filesystems over one volume.
     */
    val unlockingPartitions = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
    class EjectInFlight(val title: String, val androidCanRead: Boolean, val notify: Boolean)
    val ejectsInFlight = HashMap<String, EjectInFlight>()
    /**
     * Candidates withheld from the form while an auto-mount prompt is up. The deferral only
     * stops the form flashing behind the biometric prompt, but it made the form depend on that
     * prompt always resolving. When it did not (a stuck prompt flag, or the prompt dismissed by
     * the screen locking without a callback), the candidates were dropped and the form never
     * appeared. Scanning again did not help, because the device was already in [openedDevices]
     * and so was filtered out of the next probe. Holding them here means every exit path, and
     * a screen resuming, can put them back.
     */
    val deferredCandidates = LinkedHashMap<String, app.fayaz.otgmaster.UsbDeviceCandidate>()
    val mtpInFlight: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    val reofferInFlight: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    /**
     * Plain partitions being mounted right now, as "deviceKey@startBlock".
     *
     * A mount is asynchronous and only lands in mountedDrives at the end, so "is it
     * mounted?" alone let two callers mount the same partition. Samsung M30, drive D:
     * the auto-mount on launch was still in flight when the benchmark's mount
     * request asked for p2, and p2 ended up mounted twice — two independent ext4
     * instances over one filesystem, one of which then took the write test.
     */
    val plainMountsInFlight: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /**
     * Resets what was the previous screen's own when a new one takes over. Unlocks in flight are
     * kept: each removes its partition when it ends, however it ends ([unlockForScreen]), and a
     * mount request's run in the engine with no screen at all (slice 4i); emptying the set let a
     * second unlock of a partition start while the first still ran. Re-offers (slice 3c), probes
     * and plain and MTP mounts (slice 4f) run in the process scope and clear their own flags, as
     * Unmounts and Ejects do, so they are kept too. Candidates held behind the old screen's
     * auto-mount prompt go back to the form: that prompt is gone, and clearing them left their
     * drive open but offered nowhere.
     */
    fun forgetScreenWork() {
        restoreDeferred()
        lastNoDeviceHints = null
        // Auto mount's state, as each screen had its own (slice 3d): a relaunch tries again, and
        // passwords typed for the previous screen are not kept for this one.
        autoMountAttempted.clear()
        sessionPlaintextCreds.clear()
        loadManuallyUnmounted()
        // The USB access gate's, likewise (slice 3e): the wait for Android starts again.
        usbHint.value = null
        usbWaitSince = 0L
        usbWaitJob?.cancel()
        usbWaitJob = null
    }

    /**
     * Closes the USB connections nothing is using: none of their partitions is mounted or being
     * unlocked, and no mount request has unlocks still to start. A new screen calls it as it takes
     * over, and the last one as it goes, so a relaunch probes those drives afresh (which is what
     * runs auto mount after one). Main thread.
     *
     * Mounted drives were always kept. refreshDevices has carried that guard since 4458c6d, but
     * onDestroy did not, and closing everything killed a live mount whenever the activity was
     * destroyed: on a Huawei P20 Lite (Android 9) opening the on-device benchmark backgrounded
     * this activity, Android destroyed it, and the running benchmark failed every read with "USB
     * block device is closed". Unlocks in flight are kept too since the engine answers the mount
     * request with no screen (slice 4i): opening the app while a request's ten unlocks waited
     * closed their connection, and all ten failed the same way (OnePlus 7, Drive 4, 2026-11-28).
     *
     * Leaving a connection open is the lesser problem: the drive stays usable and the OS
     * reclaims it when the process ends. Closing it takes the volume down under whoever reads.
     */
    fun releaseIdleConnections() {
        if (OtgMasterState.unlocksInFlight.get() > 0) return
        val unlocking = unlockingPartitions.value
        val inUse = OtgMasterState.mountedDrives.mapNotNull { it.sourceDeviceName }.toSet()
        val releasable = synchronized(openedDevices) {
            openedDevices.filterKeys { key -> key !in inUse && unlocking.none { it.startsWith("$key@") } }
        }
        releasable.forEach { (key, device) ->
            device.close()
            openedDevices.remove(key)
        }
        // Their candidates would stay listed over a closed connection, so they go with it.
        if (releasable.isNotEmpty()) {
            deviceCandidates.value = deviceCandidates.value.filterNot { it.deviceName in releasable.keys }
            releasable.keys.forEach { deferredCandidates.remove(it) }
        }
        if (openedDevices.isNotEmpty()) {
            android.util.Log.i("OTGMaster", "kept ${openedDevices.size} USB connection(s) open for drives in use")
        }
    }

    // ── The USB access setting's gate (2b step 2, slice 3e) ──────────────────────────────────

    private const val PREF_KNOWN_VOLUMES = "known_removable_volumes"
    /** Debug builds only: the E2E cases say whether Android holds the drive. */
    private const val PREF_TEST_ANDROID_HOLDS = "test_android_holds_usb"

    /** Why an attached drive is not being opened, as a string resource; null if it is. The screen shows it. */
    val usbHint = androidx.compose.runtime.mutableStateOf<Int?>(null)
    /** When the current wait for Android began, elapsedRealtime; 0 for none. Main thread. */
    var usbWaitSince = 0L
    private var usbWaitJob: kotlinx.coroutines.Job? = null

    /**
     * Whether the USB access setting [mode] lets the app open attached drives now, and says why
     * not. While it waits for Android, a re-check is scheduled that asks the screen to probe
     * again. Main thread.
     */
    fun mayOpenDrives(mode: app.fayaz.otgmaster.usb.UsbAccessMode, userScan: Boolean): Boolean {
        val now = android.os.SystemClock.elapsedRealtime()
        if (usbWaitSince == 0L) usbWaitSince = now
        val decision = app.fayaz.otgmaster.usb.UsbAccess.decide(mode, userScan, now - usbWaitSince) { androidHoldsUsb() }
        val hint = when (decision) {
            app.fayaz.otgmaster.usb.UsbAccess.Decision.OPEN -> null
            app.fayaz.otgmaster.usb.UsbAccess.Decision.WAIT -> R.string.usb_hint_waiting
            app.fayaz.otgmaster.usb.UsbAccess.Decision.LEAVE_UNTIL_SCAN -> R.string.usb_hint_manual
            app.fayaz.otgmaster.usb.UsbAccess.Decision.LEFT_WITH_ANDROID -> R.string.usb_hint_android
        }
        if (hint != null && hint != usbHint.value) log(appContext.getString(hint))
        usbHint.value = hint
        if (decision == app.fayaz.otgmaster.usb.UsbAccess.Decision.WAIT && usbWaitJob?.isActive != true) {
            usbWaitJob = OtgMasterState.appScope.launch(Dispatchers.Main) {
                kotlinx.coroutines.delay(app.fayaz.otgmaster.usb.UsbAccess.ANDROID_WAIT_MS - (now - usbWaitSince) + 100)
                screen?.devicesChanged()
            }
        }
        return decision == app.fayaz.otgmaster.usb.UsbAccess.Decision.OPEN
    }

    /** Whether Android has a removable volume mounted that it did not have before the drive came. */
    fun androidHoldsUsb(): Boolean {
        val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (app.fayaz.otgmaster.BuildConfig.DEBUG && prefs.contains(PREF_TEST_ANDROID_HOLDS)) {
            return prefs.getBoolean(PREF_TEST_ANDROID_HOLDS, false)
        }
        return app.fayaz.otgmaster.usb.UsbAccess.androidHolds(
            app.fayaz.otgmaster.usb.UsbAccess.removableVolumes(appContext), knownVolumes())
    }

    /** The removable volumes Android had with no drive attached. */
    fun knownVolumes(): Set<String> =
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(PREF_KNOWN_VOLUMES, emptySet()).orEmpty()

    /** No drive attached: what Android has mounted now is its own (SD card), and nothing waits. */
    fun rememberAndroidVolumes() {
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putStringSet(PREF_KNOWN_VOLUMES, app.fayaz.otgmaster.usb.UsbAccess.removableVolumes(appContext)).apply()
        usbHint.value = null
    }

    // ── Auto mount's choice (2b step 2, slice 3d) ────────────────────────────────────────────

    private const val PREFS = "otgmaster_prefs"
    private const val PREF_MANUALLY_UNMOUNTED = "manually_unmounted_devices"
    private const val PREF_LAST_BOOT_TIME = "last_boot_time_ms"

    /** Devices auto mount has tried since the current screen took over. Main thread. */
    val autoMountAttempted: MutableSet<String> = mutableSetOf()

    /**
     * Devices the user unmounted while still connected. Auto mount leaves them alone until the
     * device is detached and attached again. Kept in the preferences across a process restart,
     * not across a reboot or an unplug while the app was dead. Main thread.
     */
    val manuallyUnmountedDevices: MutableSet<String> = mutableSetOf()

    /** Credentials used this session, by device key, for re-unlocking without a prompt. Main thread. */
    val sessionPlaintextCreds =
        androidx.compose.runtime.snapshots.SnapshotStateMap<String, app.fayaz.otgmaster.security.CredentialStore.Credentials>()

    /** The drives among [candidates] auto mount unlocks now; see [AutoMountChoice]. */
    fun autoMountChoice(
        candidates: List<app.fayaz.otgmaster.UsbDeviceCandidate>,
        enabled: Boolean,
        excluded: Set<String>,
        hasSaved: (String, Long) -> Boolean,
    ) = AutoMountChoice.choose(candidates, enabled, excluded, autoMountAttempted, manuallyUnmountedDevices,
        sessionPlaintextCreds.keys.toSet(), hasSaved)

    /** An Unmount by hand of a partition of [deviceKey]: auto mount leaves the device until a replug. */
    fun markManuallyUnmounted(deviceKey: String) {
        manuallyUnmountedDevices.add(deviceKey)
        saveManuallyUnmounted()
    }

    private fun loadManuallyUnmounted() {
        val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // Detect reboot: boot epoch = wall clock minus uptime. If it differs from the saved
        // value by more than 60 s, the device was rebooted — clear the suppression set so
        // auto-mount fires again on first open after boot.
        val bootEpoch = System.currentTimeMillis() - android.os.SystemClock.elapsedRealtime()
        val savedBootEpoch = prefs.getLong(PREF_LAST_BOOT_TIME, 0L)
        if (Math.abs(bootEpoch - savedBootEpoch) > 60_000L) {
            prefs.edit()
                .putStringSet(PREF_MANUALLY_UNMOUNTED, emptySet())
                .putLong(PREF_LAST_BOOT_TIME, bootEpoch)
                .apply()
            manuallyUnmountedDevices.clear()
            return
        }
        val persisted = prefs.getStringSet(PREF_MANUALLY_UNMOUNTED, emptySet()) ?: emptySet()
        // Drop keys whose device is no longer physically attached — it was unplugged while
        // the app was dead, so the next plug-in should be treated as a fresh connection.
        val currentKeys = usb.getDevices().map {
            app.fayaz.otgmaster.usb.UsbDeviceDescriber.stableKey(it, usb.hasPermission(it))
        }.toSet()
        val stillConnected = persisted.filter { it in currentKeys }.toSet()
        manuallyUnmountedDevices.clear()
        manuallyUnmountedDevices.addAll(stillConnected)
        if (stillConnected != persisted) saveManuallyUnmounted()
    }

    private fun saveManuallyUnmounted() {
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putStringSet(PREF_MANUALLY_UNMOUNTED, manuallyUnmountedDevices.toSet()).apply()
    }

    /** What an unlock ended with, when it did not throw. A throw is an unlock failure. */
    sealed interface UnlockOutcome {
        /** Mounted and listed in [OtgMasterState.mountedDrives]. */
        class Mounted(val drive: MountedDrive) : UnlockOutcome
        /** Not mounted, and the log says why: no container, or a filesystem that could not mount. */
        data object NotMounted : UnlockOutcome
        /**
         * The password opened the volume, but no filesystem it holds could be mounted.
         * [message] says so on screen: up to 0.5.4 only the log did, and the unlock form
         * looked as if Unlock & Mount had done nothing (#275).
         */
        class NoFilesystem(val message: String) : UnlockOutcome
    }

    class UnlockRequest(
        val deviceName: String,
        val deviceDisplayName: String,
        val device: RawBlockDevice,
        val candidate: VolumeCandidate,
        val password: String,
        val pim: Int?,
        val keyfiles: List<Uri>,
        val cipher: app.fayaz.otgmaster.veracrypt.VeraCryptCipher,
        val hash: app.fayaz.otgmaster.veracrypt.VeraCryptHash,
        val readOnly: Boolean,
        val protectHidden: app.fayaz.otgmaster.veracrypt.HiddenVolumeCredentials?,
        val veraCryptHeaders: VeraCryptUnlocker.Headers,
        val useBackupHeader: Boolean,
        /** A write reached the protected hidden volume; called with the volume's title. */
        val onProtectionTriggered: (String) -> Unit,
    )

    /**
     * Unlocks [r]'s candidate and mounts the filesystem inside it.
     *
     * The caller holds [OtgMasterState.deviceMutex] across this and whatever it does with the
     * result, as MainActivity did before the move: one unlock sequence at a time per process,
     * because every partition of a drive shares one USB command pipe.
     *
     * Throws when the container does not open (a wrong password, a format the app refuses,
     * an I/O error): the caller decides what that means for saved credentials.
     */
    fun unlockAndMount(r: UnlockRequest): UnlockOutcome {
        val device = r.device
        val candidate = r.candidate
        val password = r.password
        // An UNENCRYPTED candidate has a readable filesystem at its first
        // sector, so there is no header to derive a key from. Falling
        // through to the VeraCrypt branch ran 16,000 PBKDF2 iterations
        // against an NTFS boot sector and then reported "failed to
        // unlock", which reads as a wrong password rather than the truth.
        if (candidate.containerType == ContainerType.UNENCRYPTED) {
            val available = device.blockCount - candidate.startBlock
            val plain = if (available <= 0) DetectedFilesystem.Unknown else
                FilesystemDetector.detectFromBytes(
                    device.readBlocks(candidate.startBlock, minOf(4L, available).toInt()))
            log(appContext.getString(R.string.log_volume_not_encrypted, candidate.label, plain.displayName))
            return UnlockOutcome.NotMounted
        }
        val decryptedDevice = when (candidate.containerType) {
            ContainerType.LUKS1, ContainerType.LUKS2 -> {
                val passwordBytes = password.toByteArray(Charsets.UTF_8)
                try {
                    app.fayaz.otgmaster.luks.LuksUnlocker().unlock(
                        device, candidate.startBlock, candidate.blockCount, passwordBytes,
                        availableMemoryBytes = availableMemoryBytes(),
                    )
                } finally {
                    passwordBytes.fill(0)
                }
            }
            ContainerType.BITLOCKER ->
                app.fayaz.otgmaster.bitlocker.BitLockerUnlocker().unlock(
                    device, candidate.startBlock, candidate.blockCount, password.toCharArray(),
                    keyFiles = r.keyfiles.map { uri ->
                        // A .BEK file is a few hundred bytes; the cap keeps a wrong pick from filling memory.
                        (appContext.contentResolver.openInputStream(uri) ?: throw java.io.IOException("Cannot open the key file"))
                            .use { input ->
                                val buf = ByteArray(64 * 1024 + 1)
                                var n = 0
                                while (n < buf.size) { val c = input.read(buf, n, buf.size - n); if (c < 0) break; n += c }
                                buf.copyOf(n)
                            }
                    },
                )
            // Nothing to decrypt at the block level: libfsapfs takes the
            // password when the filesystem is mounted, below.
            //
            // close() must stop here. Unmounting closes the mount's device
            // chain, and a bare SlicedBlockDevice passes close() on to the USB
            // connection itself — so unmounting an encrypted APFS volume closed
            // the whole stick under every other partition on it, the kernel
            // took it back, and Android mounted its plain partitions read-write
            // (device-matrix Drive 1, OnePlus 7: every run, at the first
            // remount). The other containers' devices do not close the raw one
            // either; its lifetime belongs to openedDevices / unmountDrive.
            ContainerType.APFS -> {
                val slice = app.fayaz.otgmaster.block.SlicedBlockDevice(device, candidate.startBlock,
                    candidate.blockCount ?: (device.blockCount - candidate.startBlock))
                object : RawBlockDevice by slice {
                    override fun close() {}
                }
            }
            else -> VeraCryptUnlocker().unlock(
                device, candidate, password.toCharArray(), r.pim, r.keyfiles, appContext.contentResolver,
                r.cipher, r.hash, protect = r.protectHidden.takeUnless { r.readOnly },
                headers = r.veraCryptHeaders, useBackupHeader = r.useBackupHeader,
            )
        }
        val veraCryptVolume = decryptedDevice as? app.fayaz.otgmaster.veracrypt.NativeDecryptedBlockDevice
        val protection = veraCryptVolume?.hiddenVolumeProtection
        // Set before the filesystem mounts: a mount can write too.
        protection?.onTriggered = {
            r.onProtectionTriggered("${r.deviceDisplayName} · ${candidate.label}")
        }
        val isApfs = candidate.containerType == ContainerType.APFS
        // APFS is not unlocked until it mounts.
        if (!isApfs) log(appContext.getString(R.string.log_unlock_successful))

        val detected = FilesystemDetector.detect(decryptedDevice)
        log(appContext.getString(R.string.log_detected_filesystem, detected.displayName))

        if (detected is DetectedFilesystem.Unsupported) {
            // S01: the decrypted device holds the volume key; nothing will mount it now.
            runCatching { decryptedDevice.close() }
            log(appContext.getString(R.string.log_cannot_mount_reason, detected.reason))
            return UnlockOutcome.NotMounted
        }

        if (detected is DetectedFilesystem.Unknown) {
            log(appContext.getString(R.string.log_filesystem_unrecognized))
        }

        // Read cache with readahead between the filesystem driver and the
        // decrypted device. libexfat reads directory and FAT entries
        // unbuffered — measured at 100,844 preads averaging 24 bytes to list
        // a 10,000-entry directory (docs/IO_PERFORMANCE.md §5.5) — and each
        // one was a USB round trip plus a sector decryption. Caching
        // plaintext means a hit skips both.
        // Readahead helps or hurts depending on the filesystem's metadata
        // layout — see CachedBlockDevice.NO_READAHEAD_BYTES.
        val cachedDevice = wrapWithCache(decryptedDevice, detected.displayName)
        val fileSystem = try {
            if (isApfs) {
                app.fayaz.otgmaster.disk.DiskMounter.mountApfs(cachedDevice, password, candidate.apfsVolume).also {
                    log(appContext.getString(R.string.log_unlock_successful))
                }
            } else {
                app.fayaz.otgmaster.disk.DiskMounter.mount(cachedDevice, r.readOnly)
            }
        } catch (e: app.fayaz.otgmaster.apfs.ApfsFileSystem.WrongPasswordException) {
            throw e   // an unlock failure, reported (and cached credentials dropped) by the caller
        } catch (e: Exception) {
            android.util.Log.e("OTG_MOUNT", "Failed to mount file system", e)
            // Read before the close below: an interrupted Encrypt leaves a volume of zeros.
            val empty = detected is DetectedFilesystem.Unknown &&
                runCatching { FilesystemDetector.looksEmpty(decryptedDevice) }.getOrDefault(false)
            // S01: release the volume key held by the decrypted device (its close
            // leaves the USB connection alone).
            runCatching { decryptedDevice.close() }
            if (detected !is DetectedFilesystem.Unknown) {
                log(appContext.getString(R.string.log_failed_to_mount, detected.displayName, e.reason()))
                return UnlockOutcome.NotMounted
            }
            log(appContext.getString(R.string.log_unrecognized_fs_not_mounted))
            val message = appContext.getString(
                if (empty) R.string.unlock_volume_empty else R.string.unlock_filesystem_unrecognized)
            log(message)
            return UnlockOutcome.NoFilesystem(message)
        }
        // Stable across mounts, so a companion app's persisted folder grant
        // still resolves next time (see ExtensionContract).
        val driveId = app.fayaz.otgmaster.extension.ExtensionContract.veraCryptDriveId(
            r.deviceName, candidate.startBlock, veraCryptVolume?.volumeType, OtgMasterState.mountedDrives.map { it.id },
            apfsVolume = candidate.apfsVolume)
        val mountedDrive = MountedDrive(
            id = driveId,
            name = appContext.getString(R.string.mounted_drive_name, r.deviceDisplayName, driveId),
            fileSystem = fileSystem,
            blockDevice = cachedDevice,
            sourceDeviceName = r.deviceName,
            sourceDeviceDisplayName = r.deviceDisplayName,
            rawBlockDevice = device,
            sourceVolumeCandidate = candidate,
            partitionLabel = candidate.label,
            filesystemName = detected.displayName,
            mountedReadOnly = r.readOnly,
            partitionStartBlock = candidate.startBlock,
            partitionBlockCount = candidate.blockCount,
            veraCryptVolumeType = veraCryptVolume?.volumeType,
            hiddenVolumeProtection = protection,
        )
        listMounted(mountedDrive)
        return UnlockOutcome.Mounted(mountedDrive)
    }

    /**
     * Mounts a plain partition of [rawDevice] and lists it. Throws when its filesystem does
     * not mount; the caller reports that.
     */
    fun mountPlain(
        deviceName: String,
        deviceDisplayName: String,
        rawDevice: RawBlockDevice,
        plain: PlainPartition,
        readOnly: Boolean,
    ): MountedDrive {
        val sliced: RawBlockDevice = if (plain.startBlock == 0L) rawDevice
            else app.fayaz.otgmaster.block.SlicedBlockDevice(rawDevice, plain.startBlock, plain.blockCount)
        val adapter = app.fayaz.otgmaster.block.RawBlockDeviceAdapter(sliced)
        // Same cache for plain volumes: libaums rebuilds directory state that
        // libexfat keeps parsed, so FAT32 re-reads blocks instead (its warm
        // listing is 556 ms against exFAT's 30 ms).
        val cachedDevice = wrapWithCache(adapter, plain.filesystemName)
        val fileSystem = app.fayaz.otgmaster.disk.DiskMounter.mount(cachedDevice, readOnly)
        val driveId = app.fayaz.otgmaster.extension.ExtensionContract.stableDriveId(
            deviceName, plain.startBlock, OtgMasterState.mountedDrives.map { it.id })
        val mountedDrive = MountedDrive(
            id = driveId,
            name = appContext.getString(R.string.mounted_drive_name_plain, deviceDisplayName, plain.filesystemName, driveId),
            fileSystem = fileSystem,
            blockDevice = cachedDevice,
            sourceDeviceName = deviceName,
            sourceDeviceDisplayName = deviceDisplayName,
            isPlain = true,
            rawBlockDevice = rawDevice,
            partitionLabel = plain.label,
            filesystemName = plain.filesystemName,
            mountedReadOnly = readOnly,
            partitionStartBlock = plain.startBlock,
            partitionBlockCount = plain.blockCount,
        )
        listMounted(mountedDrive)
        return mountedDrive
    }

    /**
     * Takes [drive] off the list and tells the Files app, at once and on the caller's thread:
     * from here no new file opens on it. Returns when that was done (currentTimeMillis), for
     * the caller's timing log. The filesystem is still mounted; [tearDown] finishes it.
     */
    fun unlist(drive: MountedDrive): Long {
        OtgMasterState.removeDrive(drive.id)
        val removedAt = System.currentTimeMillis()
        appContext.contentResolver.notifyChange(
            android.provider.DocumentsContract.buildRootsUri(app.fayaz.otgmaster.provider.VeraCryptDocumentProvider.AUTHORITY), null
        )
        return removedAt
    }

    /**
     * Unmounts an unlisted [drive]'s filesystem and closes its decrypted device. Leaves the
     * USB connection open: whether it closes depends on the drive's other partitions, which
     * the caller knows. Throws if the unmount fails.
     */
    suspend fun tearDown(drive: MountedDrive) {
        OtgMasterState.unmountTeardownGate?.await()
        // Wait for any in-flight ProxyFileDescriptor onRelease() callbacks to finish
        // before unmounting — prevents a use-after-free if the OS is still flushing a
        // file write when exfat_unmount frees the ef pointer.
        app.fayaz.otgmaster.provider.VeraCryptDocumentProvider.drainCallbacks(drive.id)
        // Unmounting flushes filesystem metadata, so it writes to the same shared
        // USB device as every other partition.  Remounting empties the whole mount
        // list at once, and four concurrent single-block writes killed the
        // transport with "MAX_RECOVERY_ATTEMPTS Exceeded", which then failed the
        // unlocks that followed.  Only the device work is serialised —
        // drainCallbacks() above waits on in-flight file callbacks that can need
        // the device themselves, so holding the lock across it deadlocks every
        // later mount and unmount.
        OtgMasterState.deviceMutex.withLock {
            when (val fs = drive.fileSystem) {
                is app.fayaz.otgmaster.exfat.ExFatFileSystem -> fs.unmount()
                is app.fayaz.otgmaster.ntfs.NtfsFileSystem -> fs.unmount()
                is app.fayaz.otgmaster.apfs.ApfsFileSystem -> fs.unmount()
                is app.fayaz.otgmaster.hfs.HfsFileSystem -> fs.unmount()
                // Leaves the clean flag set; a stream of writes keeps it clear (#36).
                is app.fayaz.otgmaster.ext4.Ext4FileSystem -> fs.unmount()
            }
            // drive.blockDevice is either NativeDecryptedBlockDevice (close zeros the key but
            // does NOT close the underlying USB connection) or RawBlockDeviceAdapter (noop close).
            // The raw USB connection is managed by the caller — closed only when no other partitions remain.
            drive.blockDevice?.close()
        }
    }

    /**
     * Takes [drive] off the list before Format or Encrypt erases it, and unmounts it.
     * [onUnlisted] runs on the main thread once it is off the list, for the screen.
     */
    private suspend fun detachForErase(drive: MountedDrive, onUnlisted: () -> Unit) {
        // Before the drive leaves the list: from here on, a descriptor still open on the
        // old filesystem fails its reads and writes, and its close writes nothing.
        app.fayaz.otgmaster.provider.VeraCryptDocumentProvider.retire(drive.fileSystem)
        withContext(Dispatchers.Main) {
            OtgMasterState.removeDrive(drive.id)
            appContext.contentResolver.notifyChange(
                android.provider.DocumentsContract.buildRootsUri(app.fayaz.otgmaster.extension.ExtensionContract.AUTHORITY), null)
            onUnlisted()
        }
        // As in tearDown: let in-flight file callbacks finish before the filesystem goes.
        app.fayaz.otgmaster.provider.VeraCryptDocumentProvider.drainCallbacks(drive.id)
        OtgMasterState.deviceMutex.withLock {
            when (val fs = drive.fileSystem) {
                is app.fayaz.otgmaster.exfat.ExFatFileSystem -> fs.unmount()
                is app.fayaz.otgmaster.ntfs.NtfsFileSystem -> fs.unmount()
                is app.fayaz.otgmaster.apfs.ApfsFileSystem -> fs.unmount()
                is app.fayaz.otgmaster.hfs.HfsFileSystem -> fs.unmount()
            }
        }
    }

    /**
     * Format: an empty filesystem of the same kind, size, cluster size and label, written
     * through [device], the one the volume is mounted from, so a container stays as it is.
     * Returns the new filesystem, mounted and listed in the old one's place. [onMounting]
     * runs when the erase is done and the mount starts.
     */
    suspend fun format(
        drive: MountedDrive,
        device: RawBlockDevice,
        req: app.fayaz.otgmaster.ui.FormatRequest,
        progress: app.fayaz.otgmaster.format.DriveFormatter.Progress,
        onUnlisted: () -> Unit,
        onMounting: () -> Unit,
    ): MountedDrive {
        val label = runCatching { drive.fileSystem.volumeLabel.trim() }.getOrDefault("")
        // Read before anything is touched: a volume the formatter cannot lay out
        // again is refused with its files intact.
        val existing = OtgMasterState.deviceMutex.withLock {
            // A plain partition's boot sector records where it starts; ext4 has no
            // such field, so a change to FAT32 or NTFS takes it from the partition table.
            app.fayaz.otgmaster.format.DriveFormatter.readExisting(device, label,
                partitionStart = if (drive.isPlain) drive.partitionStartBlock ?: 0 else 0)
        }.copy(label = req.label)
        val target = req.filesystem
        detachForErase(drive, onUnlisted)
        OtgMasterState.deviceMutex.withLock {
            app.fayaz.otgmaster.format.DriveFormatter.reformat(device, existing, req.full, progress, target)
            (device as? app.fayaz.otgmaster.block.CachedBlockDevice)?.invalidate()
        }
        onMounting()
        return remountAfterErase(drive, device, target.displayName, drive.sourceVolumeCandidate, drive.isPlain)
    }

    /** Mounts the filesystem now on [device] in [old]'s place, and lists it again. */
    private suspend fun remountAfterErase(
        old: MountedDrive,
        device: RawBlockDevice,
        filesystemName: String,
        candidate: VolumeCandidate?,
        plain: Boolean,
    ): MountedDrive {
        val fileSystem = app.fayaz.otgmaster.disk.DiskMounter.mount(device, readOnly = false)
        val displayName = old.sourceDeviceDisplayName ?: old.name
        val drive = old.copy(
            name = if (plain) appContext.getString(R.string.mounted_drive_name_plain, displayName, filesystemName, old.id)
                   else appContext.getString(R.string.mounted_drive_name, displayName, old.id),
            fileSystem = fileSystem,
            blockDevice = device,
            isPlain = plain,
            sourceVolumeCandidate = candidate,
            filesystemName = filesystemName,
            mountedReadOnly = false,
        )
        OtgMasterState.addDrive(drive)
        withContext(Dispatchers.Main) {
            appContext.contentResolver.notifyChange(
                android.provider.DocumentsContract.buildRootsUri(app.fayaz.otgmaster.extension.ExtensionContract.AUTHORITY), null)
        }
        return drive
    }

    /**
     * Encrypt: a new VeraCrypt or LUKS2 volume over the whole partition [start], [count] of
     * [raw], holding a new filesystem. Erases the partition. The new volume is closed, not
     * mounted; the returned candidate is what the unlock form offers in the old one's place.
     */
    suspend fun encrypt(
        drive: MountedDrive,
        raw: RawBlockDevice,
        start: Long,
        count: Long,
        req: app.fayaz.otgmaster.ui.EncryptRequest,
        progress: app.fayaz.otgmaster.format.DriveFormatter.Progress,
        onUnlisted: () -> Unit,
    ): VolumeCandidate {
        val luks2 = req.type == app.fayaz.otgmaster.ui.EncryptionType.LUKS2
        detachForErase(drive, onUnlisted)
        OtgMasterState.deviceMutex.withLock { drive.blockDevice?.close() }
        // The whole partition, raw. Not closed with the volume: the USB connection
        // under it belongs to openedDevices / unmountDrive, as for APFS.
        val slice = app.fayaz.otgmaster.block.SlicedBlockDevice(raw, start, count)
        val partition = object : RawBlockDevice by slice { override fun close() {} }
        val volume = OtgMasterState.deviceMutex.withLock {
            if (luks2) {
                app.fayaz.otgmaster.format.DriveFormatter.encryptLuks2(partition, req.password.copyOf(),
                    req.filesystem, req.label, req.full, progress)
            } else {
                app.fayaz.otgmaster.format.DriveFormatter.encrypt(partition, req.password, req.pim,
                    req.cipher, req.hash, req.filesystem, req.label, req.full, progress,
                    keyfiles = req.keyfiles.map { uri -> { appContext.contentResolver.openInputStream(uri) } })
            }
        }
        // Not mounted with the key still in memory. The new volume goes to the unlock
        // form instead, so the user proves the password, PIM and keyfiles work while
        // the drive is still empty, rather than after copying files onto it. Issue
        // #94's reporter encrypted, used the drive, and found later that what they
        // had kept would not open it.
        volume.close() // wipes the master key; the USB connection stays open
        return VolumeCandidate(drive.partitionLabel, start, count,
            if (luks2) ContainerType.LUKS2 else ContainerType.VERACRYPT)
    }

    // ── Format and Encrypt as engine jobs (2b step 2, slice 4g) ──────────────────────────────
    // The screen ran format and encrypt above from its own coroutines and kept their progress
    // itself. They run in the process scope now, with their progress kept here, where the
    // service's notification follows it; the screen asks through the door and shows the dialog.

    /** The running or last Format or Encrypt, as the screen's progress dialog shows it; null once dismissed. */
    val driveOperation = androidx.compose.runtime.mutableStateOf<app.fayaz.otgmaster.ui.DriveOperation?>(null)

    /**
     * Format and Encrypt keep the service in the foreground for their whole run, with their
     * progress in its notification, and post a notice when they end. Started by [init].
     */
    private fun followOperations() {
        OtgMasterState.appScope.launch(Dispatchers.Main) {
            androidx.compose.runtime.snapshotFlow { driveOperation.value }.collect { op ->
                when {
                    op == null -> Unit // the result was dismissed
                    op.finished -> app.fayaz.otgmaster.MountedDriveService.operationFinished(appContext, op.title,
                        op.error ?: op.phase, failed = op.error != null)
                    else -> app.fayaz.otgmaster.MountedDriveService.operationProgress(appContext,
                        app.fayaz.otgmaster.MountedDriveService.Operation(op.title, op.phase, op.fraction))
                }
            }
        }
    }

    /** The result was read: the dialog closes. */
    fun dismissOperation() { driveOperation.value = null }

    private fun operationProgress(title: String) = app.fayaz.otgmaster.format.DriveFormatter.Progress { phase, fraction ->
        driveOperation.value = app.fayaz.otgmaster.ui.DriveOperation(title, phase, fraction)
    }

    private fun operationFailed(title: String, e: Exception) {
        log(appContext.getString(R.string.log_operation_failed, title, e.message ?: e.javaClass.simpleName))
        // A write-protected drive (#239) said only "Medium is read/write protected" deep in
        // a transfer error, which left its owner retrying a Format that could never work.
        val writeProtected = generateSequence<Throwable>(e) { it.cause }.take(8)
            .any { it is app.fayaz.otgmaster.usb.DriveWriteProtectedException }
        driveOperation.value = app.fayaz.otgmaster.ui.DriveOperation(title, "", null, finished = true,
            error = if (writeProtected) appContext.getString(R.string.operation_failed_write_protected)
                else appContext.getString(R.string.operation_failed, e.message ?: e.javaClass.simpleName))
        screen?.devicesChanged()
    }

    /** [drive] is off the list for an erase: its shortcut goes, and the cards follow. Main thread. */
    private fun erased(drive: MountedDrive) {
        removeShortcut(drive.id)
        screen?.drivesChanged()
    }

    /**
     * Format of mounted drive [driveId]: an empty filesystem of the same kind, size, cluster
     * size and label, written through the device the volume is mounted from, so a container
     * stays as it is. False when the drive is not mounted. Main thread; the job runs in the
     * process scope.
     */
    fun startFormat(driveId: String, req: app.fayaz.otgmaster.ui.FormatRequest): Boolean {
        val drive = OtgMasterState.mountedDrives.firstOrNull { it.id == driveId } ?: return false
        val device = drive.blockDevice ?: return false
        val title = appContext.getString(R.string.operation_format_title, drive.partitionLabel.ifEmpty { drive.name })
        driveOperation.value = app.fayaz.otgmaster.ui.DriveOperation(title, appContext.getString(R.string.operation_unmounting), null)
        log(appContext.getString(R.string.log_format_started, drive.name, drive.filesystemName, if (req.full) "full" else "quick"))
        OtgMasterState.appScope.launch(Dispatchers.IO) {
            val t0 = System.currentTimeMillis()
            try {
                val target = req.filesystem
                val remounted = format(drive, device, req, operationProgress(title),
                    onUnlisted = { erased(drive) },
                    onMounting = {
                        driveOperation.value = app.fayaz.otgmaster.ui.DriveOperation(title,
                            appContext.getString(R.string.operation_mounting), null)
                    })
                val secs = ((System.currentTimeMillis() - t0) / 1000).toInt()
                withContext(Dispatchers.Main) {
                    pushShortcut(remounted)
                    screen?.drivesMounted(listOf(remounted.id), emptyList())
                    log(appContext.getString(R.string.log_format_done, drive.name, target.displayName, secs))
                    driveOperation.value = app.fayaz.otgmaster.ui.DriveOperation(title,
                        appContext.getString(R.string.operation_format_done, target.displayName), 1f, finished = true)
                }
            } catch (e: Exception) {
                android.util.Log.e("OTGMaster", "format failed", e)
                withContext(Dispatchers.Main) { operationFailed(title, e) }
            }
        }
        return true
    }

    /**
     * Encrypt of mounted drive [driveId]: a new VeraCrypt or LUKS2 volume over the whole
     * partition, holding a new exFAT, FAT32, ext4 or NTFS, offered for unlock in the old
     * volume's place. Erases the partition. [req]'s password is the engine's to clear, which it
     * does when the job ends, or at once when the drive cannot be encrypted (false). Main
     * thread; the job runs in the process scope.
     */
    fun startEncrypt(driveId: String, req: app.fayaz.otgmaster.ui.EncryptRequest): Boolean {
        val drive = OtgMasterState.mountedDrives.firstOrNull { it.id == driveId }
        val raw = drive?.rawBlockDevice
        val start = drive?.partitionStartBlock
        val count = drive?.partitionBlockCount
        if (drive == null || raw == null || start == null || count == null) {
            req.password.fill('\u0000')
            return false
        }
        val title = appContext.getString(R.string.operation_encrypt_title, drive.partitionLabel.ifEmpty { drive.name })
        val deviceKey = drive.sourceDeviceName
        driveOperation.value = app.fayaz.otgmaster.ui.DriveOperation(title, appContext.getString(R.string.operation_unmounting), null)
        val luks2 = req.type == app.fayaz.otgmaster.ui.EncryptionType.LUKS2
        // What the volume is encrypted with, as the log and the result say it.
        val cipherName = if (luks2) "LUKS2 AES-XTS" else req.cipher.displayName
        val kdfName = if (luks2) "Argon2id" else req.hash.displayName
        log(appContext.getString(R.string.log_encrypt_started, drive.name, cipherName, kdfName,
            req.filesystem.displayName, if (req.full) "full" else "quick"))
        OtgMasterState.appScope.launch(Dispatchers.IO) {
            val t0 = System.currentTimeMillis()
            try {
                val candidate = encrypt(drive, raw, start, count, req, operationProgress(title), onUnlisted = { erased(drive) })
                val secs = ((System.currentTimeMillis() - t0) / 1000).toInt()
                withContext(Dispatchers.Main) {
                    // Any credentials saved for the old volume would now only fail. Only this
                    // partition's: the device's other partitions keep theirs.
                    if (deviceKey != null) forgetPartitionCredentials(deviceKey, start)
                    offerForUnlock(drive, raw, candidate)
                    log(appContext.getString(R.string.log_encrypt_done, drive.name, secs))
                    driveOperation.value = app.fayaz.otgmaster.ui.DriveOperation(title,
                        appContext.getString(R.string.operation_encrypt_done, cipherName, kdfName,
                            req.filesystem.displayName), 1f, finished = true)
                }
            } catch (e: Exception) {
                android.util.Log.e("OTGMaster", "encrypt failed", e)
                withContext(Dispatchers.Main) { operationFailed(title, e) }
            } finally {
                req.password.fill('\u0000')
            }
        }
        return true
    }

    /**
     * Puts [candidate], a partition of [drive]'s USB device, in the unlock form, keeping [raw]
     * open for it: what an Unmount does for an encrypted partition while others on the same
     * drive stay up. Main thread.
     */
    private fun offerForUnlock(drive: MountedDrive, raw: RawBlockDevice, candidate: VolumeCandidate) {
        val sourceKey = drive.sourceDeviceName ?: return
        openedDevices[sourceKey] = raw
        val existing = deviceCandidates.value.find { it.deviceName == sourceKey }
        deviceCandidates.value = if (existing != null) {
            deviceCandidates.value.map {
                if (it.deviceName == sourceKey && it.candidates.none { c -> c.slotKey == candidate.slotKey })
                    it.copy(candidates = (it.candidates + candidate).sortedWith(compareBy({ c -> c.startBlock }, { c -> c.apfsVolume })))
                else it
            }
        } else {
            deviceCandidates.value + app.fayaz.otgmaster.UsbDeviceCandidate(
                deviceName = sourceKey,
                displayName = drive.sourceDeviceDisplayName ?: sourceKey,
                blockDevice = raw,
                candidates = listOf(candidate),
                plainPartitions = emptyList(),
            )
        }
    }

    /**
     * Replays mounted drive [driveId]'s ext4 journal, after which it takes writes. Device work is
     * serialised with mounts and unmounts, which share the USB connection. False when the drive
     * is gone or not ext4. Main thread; the replay runs in the process scope.
     */
    fun startJournalRepair(driveId: String): Boolean {
        val drive = OtgMasterState.mountedDrives.firstOrNull { it.id == driveId } ?: return false
        val fs = drive.fileSystem as? app.fayaz.otgmaster.ext4.Ext4FileSystem ?: return false
        log(appContext.getString(R.string.log_journal_repair_started, drive.name))
        OtgMasterState.appScope.launch(Dispatchers.IO) {
            val result = runCatching { repairJournal(fs) }
            withContext(Dispatchers.Main) {
                result.onSuccess { r ->
                    log(appContext.getString(R.string.log_journal_repaired, drive.name, r.transactions, r.blocksReplayed))
                    screen?.toast(appContext.getString(R.string.toast_journal_repaired), true)
                }.onFailure { e ->
                    android.util.Log.e("OTGMaster", "journal repair failed", e)
                    log(appContext.getString(R.string.log_journal_repair_failed, drive.name, e.message ?: e.javaClass.simpleName))
                    screen?.toast(appContext.getString(R.string.toast_journal_repair_failed), false)
                }
                screen?.drivesChanged()
                // The provider's root loses or gains FLAG_SUPPORTS_CREATE with it.
                appContext.contentResolver.notifyChange(
                    android.provider.DocumentsContract.buildRootsUri(app.fayaz.otgmaster.extension.ExtensionContract.AUTHORITY), null)
            }
        }
        return true
    }

    /** Replays an ext4 volume's journal, under the device mutex. Throws if it fails. */
    suspend fun repairJournal(fs: app.fayaz.otgmaster.ext4.Ext4FileSystem) =
        OtgMasterState.deviceMutex.withLock { fs.replayJournal() }

    /**
     * Another phone or a camera over USB (MTP/PTP): opens an MTP session on [d], with
     * permission already granted, and lists each storage it reports as a read-only drive
     * (mtp/MtpFileSystem) under [key]. Throws if the device will not open a session or
     * reports no storage.
     */
    fun mountMtp(d: android.hardware.usb.UsbDevice, key: String): List<MountedDrive> {
        val usb = appContext.getSystemService(Context.USB_SERVICE) as android.hardware.usb.UsbManager
        val connection = usb.openDevice(d) ?: throw java.io.IOException("Android would not open the USB device")
        val mtp = android.mtp.MtpDevice(d)
        if (!mtp.open(connection)) {
            connection.close()
            throw java.io.IOException("the device refused an MTP session: unlock it, choose File transfer, " +
                "and close any other app showing its files")
        }
        val session = app.fayaz.otgmaster.mtp.MtpSession(d, mtp)
        val storages = session.storages()
        if (storages.isEmpty()) throw java.io.IOException("${session.name} reports no storage (is it unlocked?)")
        val drives = storages.map { fs ->
            val id = app.fayaz.otgmaster.extension.ExtensionContract.stableDriveId(
                key, fs.storageId.toLong() and 0xFFFFFFFFL, OtgMasterState.mountedDrives.map { it.id })
            MountedDrive(
                id = id,
                name = "${session.name} · ${fs.volumeLabel}",
                fileSystem = fs,
                blockDevice = null,
                sourceDeviceName = key,
                sourceDeviceDisplayName = session.name,
                isPlain = true,
                partitionLabel = fs.volumeLabel,
                filesystemName = "MTP",
                mountedReadOnly = true,
            ).also { OtgMasterState.addDrive(it) }
        }
        log("Mounted ${session.name} over MTP, read-only: ${drives.joinToString { it.partitionLabel }}")
        appContext.contentResolver.notifyChange(android.provider.DocumentsContract.buildRootsUri(app.fayaz.otgmaster.extension.ExtensionContract.AUTHORITY), null)
        return drives
    }

    /**
     * What the screen shows of the engine's work, installed by the live MainActivity and null when
     * none is up: then a toast is dropped, as it was with no activity, and the rest is in the
     * log and the service's notifications. Called on the main thread.
     */
    interface Screen {
        fun toast(message: String, ok: Boolean)
        /** The mounted drives changed: the cards re-read them. */
        fun drivesChanged()
        /** The form's devices may have changed: the screen probes for new ones. */
        fun devicesChanged()
        /** Whether the screen is in front, so an Eject's end needs no notification. */
        val isResumed: Boolean
        /** A USB device was plugged in; the engine has already forgotten an Eject of it. */
        fun usbAttached()
        /** The phone was unlocked. */
        fun userPresent()
        /** Hidden volume protection refused a write to [volumeName]; the engine has logged and notified it. */
        fun hiddenProtectionTriggered(volumeName: String)
        /**
         * A scan mounted drives with no form: plain partitions and MTP storages, by id. [names]
         * are the drives' names for the "Mounted" toast; empty for MTP, which says nothing.
         */
        fun drivesMounted(ids: List<String>, names: List<String>)
        /**
         * Auto mount would unlock [devices], which are held back from the form meanwhile: the
         * screen asks for the phone's lock, then has the engine unlock each partition with its
         * saved password, and calls [restoreDeferred] however the prompt ends.
         */
        fun autoMountWanted(devices: List<DeviceSnapshot>)
    }

    @Volatile var screen: Screen? = null

    // ── USB broadcasts (2b step 2, slice 3) ──────────────────────────────────────────────────
    // Registered once for the process with the application context, so plug-ins and unplugs are
    // heard with no activity up and between one instance and the next. Before, each MainActivity
    // registered its own, so an unplug with no screen left the drive listed over a dead
    // connection until the next screen probed.

    /** The broadcast a USB permission prompt's answer comes back as. */
    const val USB_PERMISSION_ACTION = "app.fayaz.otgmaster.USB_PERMISSION"

    private var usbReceiverRegistered = false

    private val usbReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: android.content.Intent) {
            val device = intent.usbDevice()
            when (intent.action) {
                USB_PERMISSION_ACTION ->
                    permissionAnswered(device, intent.getBooleanExtra(android.hardware.usb.UsbManager.EXTRA_PERMISSION_GRANTED, false))
                android.content.Intent.ACTION_USER_PRESENT -> screen?.userPresent()
                android.hardware.usb.UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    forgetEjected(device)
                    usbWaitSince = 0L
                    screen?.usbAttached()
                }
                android.hardware.usb.UsbManager.ACTION_USB_DEVICE_DETACHED -> usbGone(device, device?.let(::detachMatcher))
            }
        }
    }

    /**
     * Called from OtgMasterApp.onCreate; the broadcasts arrive on the main thread. Only in the
     * app's main process, where the drives are: the debug build's `:mount0` spike runs this
     * Application too, and step 2's `:ui` will.
     */
    private fun registerUsbReceiver() {
        if (usbReceiverRegistered || !inMainProcess()) return
        val filter = android.content.IntentFilter().apply {
            addAction(USB_PERMISSION_ACTION)
            addAction(android.hardware.usb.UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(android.hardware.usb.UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(android.content.Intent.ACTION_USER_PRESENT)
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(usbReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            appContext.registerReceiver(usbReceiver, filter)
        }
        usbReceiverRegistered = true
    }

    private fun inMainProcess(): Boolean {
        val name = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            android.app.Application.getProcessName()
        } else {
            runCatching { java.io.File("/proc/self/cmdline").readText().substringBefore('\u0000') }.getOrDefault("")
        }
        return name == appContext.packageName
    }

    private fun android.content.Intent.usbDevice():android.hardware.usb.UsbDevice? =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            getParcelableExtra(android.hardware.usb.UsbManager.EXTRA_DEVICE, android.hardware.usb.UsbDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            getParcelableExtra(android.hardware.usb.UsbManager.EXTRA_DEVICE)
        }

    // ── USB permission and probing (2b step 2, slice 3c) ────────────────────────────────────

    /** The key of the emulator's virtio disk, which the E2E cases attach as /dev/block/sda. */
    const val QEMU_DEVICE_KEY = "qemu:/dev/block/sda"

    /** The attached USB devices and their permissions, as the screen and the probes see them. */
    val usb: app.fayaz.otgmaster.usb.UsbDeviceProvider by lazy {
        app.fayaz.otgmaster.usb.RealUsbDeviceProvider(
            appContext.getSystemService(Context.USB_SERVICE) as android.hardware.usb.UsbManager, permissionIntent)
    }

    private val permissionIntent: android.app.PendingIntent by lazy {
        val flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_MUTABLE
        val intent = android.content.Intent(USB_PERMISSION_ACTION).apply { setPackage(appContext.packageName) }
        android.app.PendingIntent.getBroadcast(appContext, 0, intent, flags)
    }

    /** When permission was first asked for each device (by its bus path), until Android answers. */
    private val permissionAskedAt = java.util.concurrent.ConcurrentHashMap<String, Long>()

    private fun secondsSince(t: Long?) = t?.let { (System.currentTimeMillis() - it + 500) / 1000 }

    /**
     * Asks for USB permission, and says in the log what is still pending. A report used to
     * show "Requested USB permission…" and then nothing, which cannot tell a prompt never
     * answered from one answered late, or from a phone that never showed it.
     */
    fun requestPermission(d: android.hardware.usb.UsbDevice) {
        val name = app.fayaz.otgmaster.usb.UsbDeviceDescriber.friendlyName(d, 0)
        val asked = permissionAskedAt[d.deviceName]
        if (asked == null) {
            permissionAskedAt[d.deviceName] = System.currentTimeMillis()
            log(appContext.getString(R.string.log_requested_usb_permission_for, name))
        } else {
            log(appContext.getString(R.string.log_usb_permission_still_waiting, name, secondsSince(asked) ?: 0L))
        }
        usb.requestPermission(d, permissionIntent)
    }

    private fun permissionAnswered(device: android.hardware.usb.UsbDevice?, granted: Boolean) {
        val waited = device?.let { secondsSince(permissionAskedAt.remove(it.deviceName)) }
        if (device != null && granted) {
            log(appContext.getString(R.string.log_usb_permission_granted, device.deviceName) +
                (waited?.let { " " + appContext.getString(R.string.log_usb_permission_after, it) } ?: ""))
            // Opened only while a screen is up, as before the scan moved here (slice 4f): a drive
            // plugged in with none waits for the next one.
            if (screen != null) permissionGranted(device)
        } else {
            log(appContext.getString(R.string.log_usb_permission_denied_for,
                device?.let { app.fayaz.otgmaster.usb.UsbDeviceDescriber.friendlyName(it, 0) } ?: "the USB device", waited ?: 0L))
        }
    }

    /**
     * Drops any opened, not-yet-mounted connection whose device is no longer among [devices],
     * and the Eject flags of devices unplugged while nothing was listening. Main thread.
     *
     * Two guards, because getting this wrong closes a live connection:
     *
     * 1. Never touch a device a mounted drive is using. Closing it left the MountedDrive
     *    holding a dead handle, and reads then failed silently — ExFatFile.read swallows the
     *    error — so the volume appeared empty rather than erroring.
     *
     * 2. Match on vendor:product rather than the full key. stableKey embeds the serial number
     *    only when permission is held, and falls back to the device path otherwise, so the SAME
     *    device yields two different keys depending on permission state. openedDevices stores
     *    the serial form; recomputing here with permission momentarily unavailable produced the
     *    path form, no match, and the device was closed as "stale".
     */
    fun dropStaleConnections(devices: List<android.hardware.usb.UsbDevice>) {
        val mountedDeviceKeys = OtgMasterState.mountedDrives.mapNotNull { it.sourceDeviceName }.toSet()
        val attachedKeys = devices.map { app.fayaz.otgmaster.usb.UsbDeviceDescriber.stableKey(it, usb.hasPermission(it)) }.toSet()
        val attachedIds = devices.map { "${it.vendorId}:${it.productId}" }.toSet()
        fun vendorProductOf(key: String): String = key.split(":").take(2).joinToString(":")
        val staleKeys = openedDevices.keys.filter { key ->
            key != QEMU_DEVICE_KEY &&
                key !in mountedDeviceKeys &&
                key !in attachedKeys &&
                vendorProductOf(key) !in attachedIds
        }
        if (staleKeys.isNotEmpty()) {
            staleKeys.forEach { key -> openedDevices.remove(key)?.close() }
            deviceCandidates.value = deviceCandidates.value.filterNot { it.deviceName in staleKeys }
        }
        // Unplugged while this was not listening: the next plug-in is a fresh start.
        OtgMasterState.ejectedDevices.removeAll { it != QEMU_DEVICE_KEY && vendorProductOf(it) !in attachedIds }
    }

    /**
     * True while any partition of [key] is still being unmounted.
     *
     * Each unmount calls a scan when it finishes, including the first of
     * several on one device. Re-opening the device then gave it a second connection
     * while the remaining partitions were still flushing through the first, and the
     * new connection claiming the interface is what kills the old one. Waiting for
     * the last unmount to finish costs nothing: that one refreshes too.
     */
    fun isUnmounting(key: String): Boolean = (pendingUnmounts[key] ?: 0) > 0

    /**
     * Offers the still-locked partitions of a device that already has a partition mounted, when
     * the form has no entry for it. Main thread; the probe runs on IO.
     *
     * Mounts outlive the activity (they live in OtgMasterState), the form did not. refreshDevices
     * skips any device with a mounted partition — rightly, since opening it again would claim the
     * USB interface and kill the live mount — so a recreated activity (rotation, memory pressure,
     * leaving and coming back) never re-offered the other partitions: on a drive with a plain
     * partition beside an encrypted one, the encrypted one showed "No USB drives available to
     * mount" until the drive was replugged. Found by the partitioned_mbr E2E case, whose test
     * relaunches the activity between its two test methods.
     *
     * The probe reads through the mounted drive's own connection, under deviceMutex, and never
     * opens a new one.
     */
    fun reofferPartlyMounted() {
        val mountedDeviceKeys = OtgMasterState.mountedDrives.mapNotNull { it.sourceDeviceName }.toSet()
        val offered = deviceCandidates.value.map { it.deviceName }.toSet()
        for (key in mountedDeviceKeys) {
            if (key in offered || isUnmounting(key) || !reofferInFlight.add(key)) continue
            val drives = OtgMasterState.mountedDrives.filter { it.sourceDeviceName == key }
            val raw = drives.firstNotNullOfOrNull { it.rawBlockDevice }
            if (raw == null) { reofferInFlight.remove(key); continue }
            val display = drives.firstNotNullOfOrNull { it.sourceDeviceDisplayName } ?: key
            OtgMasterState.appScope.launch(Dispatchers.IO) {
                try {
                    val (probed, locked) = probeLocked(key, raw)
                    withContext(Dispatchers.Main) {
                        if (locked.isNotEmpty() && deviceCandidates.value.none { it.deviceName == key }) {
                            openedDevices.putIfAbsent(key, raw)
                            deviceCandidates.value = deviceCandidates.value +
                                app.fayaz.otgmaster.UsbDeviceCandidate(key, display, raw, locked, emptyList(), probed.size - locked.size)
                            log(appContext.getString(R.string.log_reoffered_locked_partitions, locked.size, display))
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.w("OTGMaster", "re-probe of partly mounted $key failed", e)
                    OtgMasterState.logFailure("probe", "Re-reading the partitions of $key failed", e)
                } finally {
                    reofferInFlight.remove(key)
                }
            }
        }
    }

    /**
     * Opens and probes the emulator's disk [sda] and holds its connection: the form entry with
     * every partition the probe found. Blocking I/O; call it off the main thread. Throws, with
     * the disk closed again, if the partition table cannot be read.
     */
    fun probeQemu(sda: java.io.File): app.fayaz.otgmaster.UsbDeviceCandidate {
        // Write-through, so pulling the drive in a test loses nothing a write had returned for.
        val device = app.fayaz.otgmaster.block.FileBlockDevice(sda, writeThrough = true)
        val (all, plain, unlockable) = try { probe(device) } catch (e: Exception) { device.close(); throw e }
        openedDevices[QEMU_DEVICE_KEY] = device
        return app.fayaz.otgmaster.UsbDeviceCandidate(QEMU_DEVICE_KEY, appContext.getString(R.string.qemu_test_disk_label),
            device, unlockable, plain, all.size - unlockable.size)
    }

    /** A new plug-in of [device]: the app may open it again. */
    fun forgetEjected(device: android.hardware.usb.UsbDevice?) {
        if (device == null) return
        OtgMasterState.ejectedDevices.removeAll { it.startsWith("${device.vendorId}:${device.productId}") }
    }

    /**
     * Which stored device keys were [detached]. At detach time, device.serialNumber often throws
     * (the device is gone), so stableKey falls back to the bus path, while keys stored at mount
     * time likely used the serial. So match by vendorId:productId, minus the devices of the same
     * model that are still attached; see matchesDetached.
     */
    private fun detachMatcher(detached: android.hardware.usb.UsbDevice): (String) -> Boolean {
        val usb = appContext.getSystemService(Context.USB_SERVICE) as android.hardware.usb.UsbManager
        val detachedKeys = setOf(
            app.fayaz.otgmaster.usb.UsbDeviceDescriber.stableKey(detached, true),
            app.fayaz.otgmaster.usb.UsbDeviceDescriber.stableKey(detached, false),
        )
        val vendorProduct = "${detached.vendorId}:${detached.productId}"
        val stillAttachedKeys = usb.deviceList.values
            .filter { it.deviceName != detached.deviceName }
            .flatMap { listOf(
                app.fayaz.otgmaster.usb.UsbDeviceDescriber.stableKey(it, usb.hasPermission(it)),
                app.fayaz.otgmaster.usb.UsbDeviceDescriber.stableKey(it, false),
            ) }
            .toSet()
        return { key -> app.fayaz.otgmaster.usb.UsbDeviceDescriber.matchesDetached(key, detachedKeys, vendorProduct, stillAttachedKeys) }
    }

    /**
     * A USB device went away: Android's detach, or the harness's detach request for one key. The
     * screen forgets its part first, the engine drops the rest, then the screen re-probes.
     * Main thread.
     */
    fun usbGone(device: android.hardware.usb.UsbDevice?, matches: ((String) -> Boolean)?) {
        // Unplugged with its permission prompt still unanswered: say so, once.
        device?.let { d -> permissionAskedAt.remove(d.deviceName)?.let { t ->
            log(appContext.getString(R.string.log_usb_permission_unanswered, app.fayaz.otgmaster.usb.UsbDeviceDescriber.friendlyName(d, 0), secondsSince(t) ?: 0L))
        } }
        // The wait for Android starts again with the next plug-in.
        usbWaitSince = 0L
        if (matches != null) dropDetached(matches)
        log(appContext.getString(R.string.log_usb_device_detached))
        screen?.devicesChanged()
    }

    /**
     * Everything a USB device going away undoes in the engine, for the devices whose stored keys
     * [matches] accepts: auto mount's suppression and session credentials, Eject flags, waits for
     * an Eject or Unmount, mounted partitions (left as disconnected cards) and probed connections.
     */
    private fun dropDetached(matches: (String) -> Boolean) {
        // The next plug-in triggers auto mount again, and passwords typed for it are not kept.
        if (manuallyUnmountedDevices.removeAll { matches(it) }) saveManuallyUnmounted()
        autoMountAttempted.removeAll { matches(it) }
        sessionPlaintextCreds.keys.filter { matches(it) }.forEach { sessionPlaintextCreds.remove(it) }
        OtgMasterState.ejectedDevices.removeAll { matches(it) }
        // Unplugged while waiting to eject: nothing is left to eject.
        OtgMasterState.pendingEjects.value.keys.filter { matches(it) }.forEach(::dropPendingEject)
        // Nor to unmount.
        OtgMasterState.mountedDrives.filter { it.sourceDeviceName?.let(matches) == true }.forEach { dropPendingUnmount(it.id) }
        // A drive still mounted here was not unmounted first: pulled out, or dropped by itself,
        // which on bus-powered SSD enclosures is usually the phone's port browning out under load
        // (issue #50). Its card stays, marked disconnected.
        val lost = OtgMasterState.mountedDrives.filter { it.sourceDeviceName?.let(matches) == true }
        if (lost.isNotEmpty()) recordDisconnect(lost)
        lost.forEach { unmount(it, disconnected = true) }
        // An MTP device's session is shared by its storages; close it once they are gone.
        lost.mapNotNull { (it.fileSystem as? app.fayaz.otgmaster.mtp.MtpStorageFileSystem)?.session }.distinct()
            .forEach { s -> OtgMasterState.appScope.launch(Dispatchers.IO) { runCatching { s.close() } } }
        // Close and discard any probed-but-not-yet-mounted connections.
        val toClose = openedDevices.keys.filter { matches(it) }.mapNotNull { openedDevices.remove(it) }
        deviceCandidates.value = deviceCandidates.value.filterNot { matches(it.deviceName) }
        if (toClose.isNotEmpty()) {
            OtgMasterState.appScope.launch(Dispatchers.IO) { toClose.forEach { runCatching { it.close() } } }
        }
    }

    /**
     * Leaves a disconnected card for each of [lost] and says why it may have happened.
     *
     * Only the battery is readable here: Android gives apps no view of a hub, or of how much
     * current the port supplies. A phone plugged into power was most likely feeding the drive
     * through a powered hub, so it does not get the power advice.
     */
    private fun recordDisconnect(lost: List<MountedDrive>) {
        val battery = appContext.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1) ?: -1
        val event = app.fayaz.otgmaster.DisconnectEvent(
            atMillis = System.currentTimeMillis(),
            batteryPercent = if (level >= 0 && scale > 0) level * 100 / scale else null,
            externalPower = (battery?.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0,
        )
        lost.forEach { drive ->
            OtgMasterState.recordDisconnect(app.fayaz.otgmaster.DisconnectedDrive(
                partitionKey = drive.partitionKey,
                title = app.fayaz.otgmaster.driveTitle(drive),
                filesystemName = drive.filesystemName,
                containerType = drive.sourceVolumeCandidate?.containerType,
                event = event,
            ))
        }
        val names = lost.joinToString { app.fayaz.otgmaster.driveTitle(it) }
        val message = appContext.getString(
            if (event.externalPower) R.string.drive_disconnected_unexpectedly
            else R.string.drive_disconnected_power_hint,
            names)
        log(message)
        val s = screen
        s?.toast(message, false)
        // The in-app banner is invisible to someone copying in Files, which is where a drop
        // mid-transfer happens.
        if (s?.isResumed != true) android.widget.Toast.makeText(appContext, message, android.widget.Toast.LENGTH_LONG).show()
    }

    // ── Unlock and mount for the screen (2b step 2, slice 4d) ────────────────────────────────

    /** The saved passwords, which only the phone's lock opens. */
    val credentialStore by lazy { app.fayaz.otgmaster.security.CredentialStore(appContext) }

    // Saved credentials (slice 4e): the screen asks, the engine reads and writes them, so a saved
    // password is loaded and used only here.

    /** Whether [deviceKey] has a saved password, for one partition or ([startBlock] null) any. */
    fun hasSaved(deviceKey: String, startBlock: Long?): Boolean =
        if (startBlock == null) credentialStore.hasAny(deviceKey) else credentialStore.has(deviceKey, startBlock)

    /** Auto mount turned off, or Clear all: every saved password and this session's go. */
    fun clearSavedCredentials() {
        credentialStore.clearAll()
        sessionPlaintextCreds.clear()
        log(appContext.getString(R.string.log_auto_mount_credentials_cleared))
    }

    /** Clear for one drive: its saved passwords and this session's. */
    fun clearSavedCredentials(deviceKey: String) {
        credentialStore.deleteAll(deviceKey)
        sessionPlaintextCreds.remove(deviceKey)
        // The drive's name, not its key: the key ends in the USB serial, and this log goes into
        // feedback reports, which promise not to carry it (#165).
        val name = OtgMasterState.mountedDrives.firstOrNull { it.sourceDeviceName == deviceKey }
            ?.sourceDeviceDisplayName ?: appContext.getString(R.string.log_this_drive)
        log(appContext.getString(R.string.log_credentials_cleared_for, name))
    }

    /** A partition was erased: credentials saved for the old volume would now only fail. */
    fun forgetPartitionCredentials(deviceKey: String, startBlock: Long) {
        credentialStore.deletePartition(deviceKey, startBlock)
        // The session holds one entry per device: dropped only when it is this partition's.
        if (sessionPlaintextCreds[deviceKey]?.candidateStartBlock == startBlock) sessionPlaintextCreds.remove(deviceKey)
    }

    /** Auto mount leaves [deviceKey] alone, or not; returns the excluded keys now. */
    fun setExcluded(deviceKey: String, excluded: Boolean): Set<String> {
        credentialStore.setExcluded(deviceKey, excluded)
        return credentialStore.loadExcludedKeys()
    }

    fun excludedKeys(): Set<String> = credentialStore.loadExcludedKeys()

    /**
     * Unlocks [candidate] with its saved credentials, after the screen's fingerprint or PIN
     * prompt: the saved password opens within 30 s of it, so it is read only now. Quick unlock
     * prefers this session's entry; auto mount ([autoMount]) reads the saved one and keeps it
     * for the session, and says nothing when the partition has none, as it skipped those.
     */
    suspend fun unlockSaved(
        deviceName: String, candidate: VolumeCandidate, readOnly: Boolean, saveCredentials: Boolean,
        protectHidden: app.fayaz.otgmaster.veracrypt.HiddenVolumeCredentials?, autoMount: Boolean,
    ): ScreenUnlockResult {
        val creds = withContext(Dispatchers.Main) {
            if (autoMount) {
                credentialStore.loadAll(deviceName).find { it.candidateStartBlock == candidate.startBlock }
                    ?.also { sessionPlaintextCreds[deviceName] = it }
            } else {
                sessionPlaintextCreds[deviceName]?.takeIf { it.candidateStartBlock == candidate.startBlock }
                    ?: credentialStore.load(deviceName, candidate.startBlock)
            }
        } ?: return ScreenUnlockResult.NotMounted
        val cipher = app.fayaz.otgmaster.veracrypt.VeraCryptCipher.entries.find { it.name == creds.cipherName }
            ?: app.fayaz.otgmaster.veracrypt.VeraCryptCipher.DEFAULT
        val hash = app.fayaz.otgmaster.veracrypt.VeraCryptHash.entries.find { it.name == creds.hashName }
            ?: app.fayaz.otgmaster.veracrypt.VeraCryptHash.DEFAULT
        return unlockForScreen(ScreenUnlock(deviceName, candidate, creds.password, creds.pim.toIntOrNull(), creds.keyfileUris,
            cipher, hash, fromCache = true, readOnly = readOnly, saveCredentials = saveCredentials, protectHidden = protectHidden))
    }

    // ── The mount request (2b step 2, slice 4i) ──────────────────────────────────────────────

    /**
     * [OtgMasterState.mountRequest], which the benchmark and the E2E cases call to unlock and
     * mount every attached drive with one set of credentials. The engine answers it, with a
     * screen or without; MainActivity used to install it while it was alive, so a request with
     * the activity gone did nothing. Unlocks go through [unlockForScreen], the form's own path.
     *
     * Open and probe every attached drive not already held, whether or not anything is listed.
     * Without a probe the request depended on the UI having scanned, which does not happen
     * while the screen is off or locked. And it used to probe only when no candidates were
     * listed at all: after the benchmark's unmount-everything remount with two drives attached,
     * the second drive's still-locked candidates kept the list non-empty, the first drive's
     * closed connection was never reopened, and every partition on it was gone for the rest of
     * the run (OnePlus 7, device-matrix Drives 1 + 2).
     */
    private val mountRequest = OtgMasterState.MountRequest { pw, pim, cipherName, hashName, readOnly, hiddenHeaders ->
        OtgMasterState.appScope.launch {
            reprobeHeldDevices()
            probeAttached(quietIfNone = true)
            kotlinx.coroutines.withTimeoutOrNull(25_000) {
                while (isProbingDevices || deviceCandidates.value.isEmpty()) kotlinx.coroutines.delay(300)
            }
            mountProbedCandidates(pw, pim, cipherName, hashName, readOnly, hiddenHeaders)
        }
    }

    /**
     * Re-probes drives the app still holds a connection to but lists nothing for —
     * what [OtgMasterState.holdConnections] leaves after unmounting everything — so a
     * mount request can bring them back without releasing and reopening the stick.
     * Probes through the held connection, under deviceMutex, like
     * reofferPartlyMountedDevices. Main thread.
     */
    private suspend fun reprobeHeldDevices() {
        // A listed device can still be missing its plain partitions: unmounting an
        // encrypted partition puts it back on the list as a new entry with no plain
        // ones, so after the benchmark's unmount-everything the request remounted
        // Drive 1's encrypted partitions and none of its seven plain ones.
        val listedWithPlain = deviceCandidates.value.filter { it.plainPartitions.isNotEmpty() }
            .map { it.deviceName }.toSet()
        val mounted = OtgMasterState.mountedDrives.mapNotNull { it.sourceDeviceName }.toSet()
        val held = synchronized(openedDevices) { openedDevices.filterKeys { it !in listedWithPlain && it !in mounted } }
        for ((key, raw) in held) {
            val probed = withContext(Dispatchers.IO) {
                runCatching {
                    OtgMasterState.deviceMutex.withLock { probe(raw).let { it.all to it.plain } }
                }.onFailure { android.util.Log.w("OTGMaster", "re-probe of held $key failed", it) }.getOrNull()
            } ?: continue
            val (all, plain) = probed
            val plainStarts = plain.map { it.startBlock }.toSet()
            val locked = all.filter {
                it.containerType != ContainerType.UNKNOWN &&
                    it.containerType != ContainerType.UNENCRYPTED &&
                    !it.isIn(plainStarts)
            }
            android.util.Log.i("OTGMaster", "re-probed held $key: ${locked.size} locked, ${plain.size} plain")
            val existing = deviceCandidates.value.find { it.deviceName == key }
            deviceCandidates.value = if (existing != null) {
                // Keep its locked candidates (unmount restored them); add the plain ones.
                deviceCandidates.value.map { if (it.deviceName == key) it.copy(plainPartitions = plain) else it }
            } else {
                deviceCandidates.value + app.fayaz.otgmaster.UsbDeviceCandidate(key, key, raw, locked, plain, all.size - locked.size - plain.size)
            }
        }
    }

    /**
     * Unlocks and mounts every probed candidate with one set of credentials, and remounts the
     * plain partitions not mounted. Main thread. The screen hears of each drive mounted as it
     * does of auto mount's ([Screen.drivesMounted]), and of a failure as a toast.
     */
    private fun mountProbedCandidates(
        password: String,
        pim: Int?,
        cipherName: String,
        hashName: String,
        readOnly: Boolean? = null,
        hiddenHeaders: Boolean = true,
    ) {
        val cipher = app.fayaz.otgmaster.veracrypt.VeraCryptCipher.entries
            .find { it.name == cipherName || it.displayName == cipherName }
            ?: app.fayaz.otgmaster.veracrypt.VeraCryptCipher.DEFAULT
        val hash = app.fayaz.otgmaster.veracrypt.VeraCryptHash.entries
            .find { it.name == hashName || it.displayName == hashName }
            ?: app.fayaz.otgmaster.veracrypt.VeraCryptHash.DEFAULT

        val devices = deviceCandidates.value
        if (devices.isEmpty()) {
            val msg = "Mount request: no probed candidates. Is a drive attached and permitted?"
            log(msg)
            android.util.Log.w("OTGMaster", msg)
            return
        }
        val total = devices.sumOf { it.candidates.size }
        val msg = "Mount request: $total candidate(s), ${cipher.displayName}/${hash.displayName}, PIM ${pim ?: "default"}"
        log(msg)
        android.util.Log.i("OTGMaster", msg)
        devices.forEach { device ->
            android.util.Log.i("OTGMaster",
                "Mount request: ${device.deviceName} holds ${objId(device.blockDevice)}," +
                " candidates @${device.candidates.map { it.startBlock }}")
            // Plain partitions too. The programmatic request means "mount this drive",
            // and after an unmount a plain partition only came back through a
            // re-probe — which does not happen while an encrypted candidate on the
            // same device holds its connection. Huawei P20 Lite, drive D: the
            // benchmark's startup unmount took down the auto-mounted p2 and the run
            // measured p1 alone.
            val mountedPlain = OtgMasterState.mountedDrives
                .filter { it.isPlain && it.sourceDeviceName == device.deviceName }
                .map { it.partitionLabel }.toSet()
            device.plainPartitions.filter { it.label !in mountedPlain }.forEach { plain ->
                android.util.Log.i("OTGMaster", "Mount request: remounting plain ${plain.label}")
                mountPlainPartition(device, plain)
            }
        }

        // One password against every locked partition, VeraCrypt's standard headers first, then
        // the hidden header of each VeraCrypt partition still locked (MountPlan.hiddenPass).
        // Trying each partition's hidden header straight after its standard one made the
        // partitions that open with the password wait behind derivations for those that do not:
        // on the matrix's Drive 5, 1399 s instead of 732 s at PIM 31. The benchmark, which
        // times one partition, asks for standard headers only.
        val requested = devices.flatMap { device -> device.candidates.map { device.deviceName to it } }
        fun isMounted(deviceName: String, candidate: VolumeCandidate) = OtgMasterState.mountedDrives.any {
            it.sourceDeviceName == deviceName && it.partitionStartBlock == candidate.startBlock &&
                (it.sourceVolumeCandidate?.apfsVolume ?: 0) == candidate.apfsVolume
        }
        fun unlock(deviceName: String, candidate: VolumeCandidate,
                   headers: VeraCryptUnlocker.Headers, then: () -> Unit) {
            OtgMasterState.unlocksInFlight.incrementAndGet()
            val r = ScreenUnlock(
                deviceName, candidate, password, pim, emptyList(), cipher, hash, fromCache = false,
                readOnly = readOnly ?: readOnlyFor(deviceName, candidate.startBlock),
                saveCredentials = autoMountOn(), veraCryptHeaders = headers,
            )
            OtgMasterState.appScope.launch(Dispatchers.IO) {
                val result = try {
                    unlockForScreen(r)
                } catch (e: Exception) {
                    e.printStackTrace()
                    ScreenUnlockResult.Failed(e.message ?: "Unknown error")
                }
                withContext(Dispatchers.Main) {
                    OtgMasterState.unlocksInFlight.decrementAndGet()
                    then()
                    when (result) {
                        is ScreenUnlockResult.Mounted -> screen?.drivesMounted(listOf(result.driveId), listOf(result.displayName))
                        is ScreenUnlockResult.Failed -> screen?.toast("Mount failed: ${result.message}", false)
                        ScreenUnlockResult.NotMounted -> {}
                    }
                }
            }
        }
        if (requested.isEmpty()) return
        // A partition already being unlocked, by the form, auto mount or an earlier request,
        // refuses this request's attempt, so its standard header was not tried here. Its
        // hidden one is not either: that only repeated the refusal (main_screen's second
        // request was refused twice).
        fun beingUnlocked(deviceName: String, candidate: VolumeCandidate) =
            unlockKey(deviceName, candidate.slotKey) in unlockingPartitions.value
        val alreadyUnlocking = requested.filter { (d, c) -> beingUnlocked(d, c) }.toSet()
        // Held from the first pass until the second has started, so that a caller waiting for
        // the count to reach zero does not stop between the two.
        OtgMasterState.unlocksInFlight.incrementAndGet()
        val remaining = java.util.concurrent.atomic.AtomicInteger(requested.size)
        val standardPassDone = {
            val hiddenPass = app.fayaz.otgmaster.veracrypt.MountPlan.hiddenPass(requested, hiddenHeaders) { deviceName, candidate ->
                !isMounted(deviceName, candidate) &&
                    (deviceName to candidate) !in alreadyUnlocking &&
                    !beingUnlocked(deviceName, candidate)
            }
            if (hiddenPass.isNotEmpty()) {
                val note = "Mount request: trying the hidden headers of " +
                    "${hiddenPass.size} partition(s) still locked"
                log(note)
                android.util.Log.i("OTGMaster", note)
                hiddenPass.forEach { (deviceName, candidate) ->
                    unlock(deviceName, candidate, VeraCryptUnlocker.Headers.HIDDEN_ONLY) {}
                }
            }
            OtgMasterState.unlocksInFlight.decrementAndGet()
        }
        requested.forEach { (deviceName, candidate) ->
            unlock(deviceName, candidate, VeraCryptUnlocker.Headers.STANDARD_ONLY) {
                if (remaining.decrementAndGet() == 0) standardPassDone()
            }
        }
    }

    /** The key [unlockingPartitions] holds for a partition while its unlock runs. */
    fun unlockKey(deviceName: String, slot: Any) = "$deviceName@$slot"

    /** What the screen asks to unlock: the form's fields, quick unlock's or auto mount's saved ones. */
    class ScreenUnlock(
        val deviceName: String,
        val candidate: VolumeCandidate,
        val password: String,
        val pim: Int?,
        val keyfiles: List<Uri>,
        val cipher: app.fayaz.otgmaster.veracrypt.VeraCryptCipher,
        val hash: app.fayaz.otgmaster.veracrypt.VeraCryptHash,
        /** The credentials came from the saved ones, which a wrong-password failure deletes. */
        val fromCache: Boolean,
        val readOnly: Boolean,
        /** Settings → auto mount: a successful unlock saves its credentials. */
        val saveCredentials: Boolean,
        val protectHidden: app.fayaz.otgmaster.veracrypt.HiddenVolumeCredentials? = null,
        val veraCryptHeaders: VeraCryptUnlocker.Headers = VeraCryptUnlocker.Headers.BOTH,
        val useBackupHeader: Boolean = false,
    )

    sealed interface ScreenUnlockResult {
        /** Mounted, listed and taken off the form; the screen shows it. */
        class Mounted(val driveId: String, val displayName: String, val protectedHidden: Boolean) : ScreenUnlockResult
        /** Ended without a drive, and the log says why (already running, no connection, unsupported, nothing to mount). */
        object NotMounted : ScreenUnlockResult
        /** The unlock threw; the screen toasts [message]. */
        class Failed(val message: String) : ScreenUnlockResult
    }

    /**
     * Unlocks and mounts what [r] names, and does the engine's part of what follows: saving or
     * forgetting the credentials, taking the partition off the form, releasing a connection with
     * nothing left to offer. Moved from MainActivity.attemptUnlock unchanged; the screen keeps
     * the toasts, the highlight and the form's reset. Blocks for the unlock, so call it off the
     * main thread; the bookkeeping runs on the main thread.
     */
    suspend fun unlockForScreen(r: ScreenUnlock): ScreenUnlockResult {
        val candidate = r.candidate
        val deviceName = r.deviceName
        val partition = unlockKey(deviceName, candidate.slotKey)
        // Set inside the try, so the finally removes it whichever way this ends: a cancellation
        // as the check returns used to leave it set, which only the next screen's reset cleared.
        var claimed = false
        val workTitle = appContext.getString(R.string.notification_unlocking, candidate.label)
        try {
            withContext(Dispatchers.Main) {
                if (partition in unlockingPartitions.value) {
                    log(appContext.getString(R.string.log_unlock_already_running, candidate.label))
                } else {
                    unlockingPartitions.value = unlockingPartitions.value + partition
                    claimed = true
                    // In the foreground for the whole unlock: if the screen's process dies
                    // during a key derivation, the engine must not be left cached and frozen.
                    app.fayaz.otgmaster.MountedDriveService.beginWork(appContext, workTitle)
                }
            }
            if (!claimed) return ScreenUnlockResult.NotMounted
            val device = openedDevices[deviceName]
            android.util.Log.i("OTGMaster", "attemptUnlock ${candidate.label} @${candidate.startBlock} via " +
                (device?.let { Integer.toHexString(System.identityHashCode(it)) } ?: "null"))
            if (device == null) {
                log(appContext.getString(R.string.log_no_block_device_opened))
                return ScreenUnlockResult.NotMounted
            }
            val deviceDisplayName = deviceCandidates.value.find { it.deviceName == deviceName }?.displayName ?: deviceName
            // The PIM is a credential: the log says only whether one was given (V06).
            log(appContext.getString(R.string.log_unlock_attempt, deviceDisplayName,
                if (r.pim == null || r.pim == 0) "default" else "custom", r.cipher.displayName, r.hash.displayName))
            if (!r.cipher.isSupported || !r.hash.isSupported) {
                val unsupportedName = if (!r.cipher.isSupported) r.cipher.displayName else r.hash.displayName
                log(appContext.getString(R.string.log_cannot_mount_unsupported, unsupportedName))
                return ScreenUnlockResult.NotMounted
            }
            return withContext(Dispatchers.IO) {
                if (app.fayaz.otgmaster.BuildConfig.DEBUG) OtgMasterState.testUnlockHold?.await(90, java.util.concurrent.TimeUnit.SECONDS)
                OtgMasterState.deviceMutex.withLock {
                    try {
                        val outcome = unlockAndMount(UnlockRequest(
                            deviceName, deviceDisplayName, device, candidate, r.password, r.pim, r.keyfiles, r.cipher, r.hash,
                            r.readOnly, r.protectHidden, r.veraCryptHeaders, r.useBackupHeader,
                            onProtectionTriggered = ::hiddenProtectionTriggered,
                        ))
                        if (outcome is UnlockOutcome.NoFilesystem) return@withLock ScreenUnlockResult.Failed(outcome.message)
                        if (outcome !is UnlockOutcome.Mounted) return@withLock ScreenUnlockResult.NotMounted
                        withContext(Dispatchers.Main) { afterUnlock(r, outcome.drive, deviceDisplayName) }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        withContext(Dispatchers.Main) { unlockFailed(r, e, deviceDisplayName) }
                    }
                }
            }
        } finally {
            if (claimed) withContext(kotlinx.coroutines.NonCancellable + Dispatchers.Main) {
                unlockingPartitions.value = unlockingPartitions.value - partition
                app.fayaz.otgmaster.MountedDriveService.endWork(appContext, workTitle)
            }
        }
    }

    private fun afterUnlock(r: ScreenUnlock, drive: MountedDrive, deviceDisplayName: String): ScreenUnlockResult {
        val deviceName = r.deviceName
        val candidate = r.candidate
        if (drive.isHiddenOrOuter) {
            // Auto mount has no form, so it cannot turn protection on, and a saved password
            // would then mount this volume unprotected. A hidden volume's password on the phone
            // is evidence that the volume exists. So neither is remembered, and a password saved
            // earlier for this partition goes too.
            credentialStore.deletePartition(deviceName, candidate.startBlock)
            if (sessionPlaintextCreds[deviceName]?.candidateStartBlock == candidate.startBlock) {
                sessionPlaintextCreds.remove(deviceName)
            }
        } else if (r.saveCredentials) {
            val pim = r.pim?.toString() ?: ""
            val saved = credentialStore.save(deviceName, candidate.startBlock, r.password, pim, r.keyfiles,
                r.cipher.name, r.hash.name, candidate.containerType)
            sessionPlaintextCreds[deviceName] = app.fayaz.otgmaster.security.CredentialStore.Credentials(
                r.password, pim, r.keyfiles, r.cipher.name, r.hash.name, candidate.startBlock, candidate.containerType)
            // Saved passwords open only with the phone's lock, so a phone without one cannot keep them.
            log(appContext.getString(if (saved) R.string.log_credentials_saved else R.string.log_credentials_need_screen_lock, deviceDisplayName))
        }
        pushShortcut(drive)
        log(appContext.getString(R.string.log_mounted_successfully, deviceDisplayName, drive.fileSystem.capacity / (1024 * 1024)))
        // Remove only this candidate; keep others for the same device (multi-partition).
        val updated = deviceCandidates.value.map { udc ->
            if (udc.deviceName == deviceName) udc.copy(candidates = udc.candidates.filter { it.slotKey != candidate.slotKey })
            else udc
        }.filter { it.candidates.isNotEmpty() }
        deviceCandidates.value = updated
        // Clear in-session pre-fill so the form can use the stored creds for the next remaining
        // candidate (hasCachedCreds keeps the quick-unlock button visible).
        if (updated.any { it.deviceName == deviceName }) sessionPlaintextCreds.remove(deviceName)
        if (updated.none { it.deviceName == deviceName }) {
            openedDevices.remove(deviceName)
            // All partitions mounted — no more candidates remain, so session creds are no longer
            // needed and would block auto-mount on next re-plug.
            sessionPlaintextCreds.remove(deviceName)
        }
        return ScreenUnlockResult.Mounted(drive.id, deviceDisplayName, drive.hiddenVolumeProtection != null)
    }

    private fun unlockFailed(r: ScreenUnlock, e: Exception, deviceDisplayName: String): ScreenUnlockResult {
        // An I/O error says nothing about whether the password is right — the USB transport
        // drops under load and the read fails long before any key is tested — so it must not
        // throw away the user's saved credentials. Discarding them on any exception meant a
        // transport blip silently un-saved a partition the user had asked to be remembered.
        // Nor does a mistake in the hidden volume's fields say anything about the outer
        // volume's saved password.
        val protectionRefused = e is app.fayaz.otgmaster.veracrypt.HiddenVolumeCredentialsException
        // A format the app refuses is not a wrong password either.
        val unsupported = e is app.fayaz.otgmaster.luks.LuksUnlocker.UnsupportedFormatException ||
            e is VeraCryptUnlocker.UnsupportedAlgorithmException
        if (r.fromCache && e !is java.io.IOException && !protectionRefused && !unsupported) {
            credentialStore.deletePartition(r.deviceName, r.candidate.startBlock)
            sessionPlaintextCreds.remove(r.deviceName)
            log(appContext.getString(R.string.log_cached_credentials_invalid, deviceDisplayName))
        }
        log(appContext.getString(R.string.log_failed_to_unlock, deviceDisplayName,
            (e as? app.fayaz.otgmaster.veracrypt.HiddenVolumeCredentialsException)?.logMessage ?: e.reason()))
        return ScreenUnlockResult.Failed(e.message ?: "Unknown error")
    }

    /**
     * Hidden volume protection just refused a write: VeraCrypt's warning, as a notification,
     * since the write usually comes from another app, and on the screen if one is up. The log
     * is told only that the volume stopped taking writes, because logs get pasted into public
     * issues.
     */
    private fun hiddenProtectionTriggered(volumeName: String) {
        OtgMasterState.appScope.launch {
            log(appContext.getString(R.string.log_volume_write_protected, volumeName))
            app.fayaz.otgmaster.MountedDriveService.hiddenProtectionTriggered(appContext, volumeName)
            screen?.hiddenProtectionTriggered(volumeName)
        }
    }

    // ── Unmount and Eject that wait for a transfer (2b step 2, slice 4c) ─────────────────────
    // A copy in Files or a backup running against the drive is not cut off part way: the
    // request waits, in OtgMasterState.pendingUnmounts / pendingEjects, until nothing needs the
    // drive. The screen shows its dialogs while an entry is pending; these run the waits.

    /** An Unmount by hand of [drive]: auto mount leaves its device until a replug. */
    fun unmountByHand(drive: MountedDrive, onTornDown: (() -> Unit)? = null) {
        drive.sourceDeviceName?.let(::markManuallyUnmounted)
        unmount(drive, disconnected = false, onTornDown = onTornDown)
    }

    /** Unmount of drive [id], now if nothing needs it; returns true if it waits instead. Main thread. */
    fun requestUnmount(id: String): Boolean {
        val drive = OtgMasterState.mountedDrives.find { it.id == id } ?: return false
        if (!drivesBusy(listOf(drive))) { unmountByHand(drive); return false }
        OtgMasterState.pendingUnmounts.value = OtgMasterState.pendingUnmounts.value +
            (drive.id to app.fayaz.otgmaster.PendingUnmount(drive.id, drive.name))
        log(appContext.getString(R.string.log_unmount_waiting, drive.name))
        watchPendingUnmount(drive.id)
        return true
    }

    /** Runs the wait for every pending Unmount and Eject without one, as after a new screen. */
    fun resumePendingWaits() {
        OtgMasterState.pendingEjects.value.keys.forEach(::watchPendingEject)
        OtgMasterState.pendingUnmounts.value.keys.forEach(::watchPendingUnmount)
    }

    private fun watchPendingUnmount(id: String) {
        val key = "unmount:$id"
        if (OtgMasterState.driveWatchers[key]?.isActive == true) return
        OtgMasterState.driveWatchers[key] = OtgMasterState.appScope.launch {
            val gate = app.fayaz.otgmaster.usb.IdleGate()
            while (true) {
                kotlinx.coroutines.delay(500)
                val pending = OtgMasterState.pendingUnmounts.value[id] ?: return@launch
                val drive = OtgMasterState.mountedDrives.find { it.id == id }
                if (drive == null) {
                    dropPendingUnmount(id)
                    return@launch
                }
                if (gate.ready(drivesBusy(listOf(drive)), android.os.SystemClock.elapsedRealtime())) {
                    OtgMasterState.driveWatchers.remove(key)
                    dropPendingUnmount(id)
                    // "Unmounted" means safe to unplug, so it waits for the teardown, as Eject's
                    // message does. Saying it when unmount returns came before the filesystem was
                    // flushed and closed.
                    unmountByHand(drive) {
                        val done = appContext.getString(R.string.unmount_done)
                        val s = screen
                        s?.toast(done, true)
                        if (pending.notify || s?.isResumed != true) {
                            app.fayaz.otgmaster.MountedDriveService.driveEjected(appContext, pending.title,
                                done, R.string.notification_unmounted_title)
                        }
                    }
                    return@launch
                }
            }
        }
    }

    fun dropPendingUnmount(id: String) {
        OtgMasterState.pendingUnmounts.value = OtgMasterState.pendingUnmounts.value - id
        OtgMasterState.driveWatchers.remove("unmount:$id")?.cancel()
    }

    /** Cancel on the busy dialog: the drive stays mounted. */
    fun cancelUnmount(id: String) {
        val pending = OtgMasterState.pendingUnmounts.value[id] ?: return
        dropPendingUnmount(id)
        log(appContext.getString(R.string.log_unmount_cancelled, pending.title))
    }

    /** Dismiss on the busy dialog: keeps waiting, and a notification will say when it has unmounted. */
    fun keepWaitingUnmount(id: String) {
        OtgMasterState.pendingUnmounts.value[id]?.let {
            OtgMasterState.pendingUnmounts.value = OtgMasterState.pendingUnmounts.value + (id to it.copy(notify = true))
        }
    }

    /** Eject of USB device [key], now if nothing needs it; returns true if it waits instead. Main thread. */
    fun requestEject(key: String): Boolean {
        if (!deviceBusy(key)) { ejectNow(key, notify = false); return false }
        val title = ejectTargets(key).firstNotNullOfOrNull { it.sourceDeviceDisplayName } ?: key
        OtgMasterState.pendingEjects.value = OtgMasterState.pendingEjects.value +
            (key to app.fayaz.otgmaster.PendingEject(key, title))
        log(appContext.getString(R.string.log_eject_waiting, title))
        watchPendingEject(key)
        return true
    }

    /** Ejects [key] at the first moment nothing needs it; new transfers just move that moment. */
    private fun watchPendingEject(key: String) {
        val wkey = "eject:$key"
        if (OtgMasterState.driveWatchers[wkey]?.isActive == true) return
        OtgMasterState.driveWatchers[wkey] = OtgMasterState.appScope.launch {
            val gate = app.fayaz.otgmaster.usb.IdleGate()
            while (true) {
                kotlinx.coroutines.delay(500)
                val pending = OtgMasterState.pendingEjects.value[key] ?: return@launch
                if (gate.ready(deviceBusy(key), android.os.SystemClock.elapsedRealtime())) {
                    ejectNow(key, pending.notify)
                    return@launch
                }
            }
        }
    }

    fun dropPendingEject(key: String) {
        OtgMasterState.pendingEjects.value = OtgMasterState.pendingEjects.value - key
        OtgMasterState.driveWatchers.remove("eject:$key")?.cancel()
    }

    /** Cancel on the busy dialog: nothing is ejected. */
    fun cancelEject(key: String) {
        val pending = OtgMasterState.pendingEjects.value[key] ?: return
        dropPendingEject(key)
        log(appContext.getString(R.string.log_eject_cancelled, pending.title))
    }

    /** Dismiss on the busy dialog: keeps waiting, and a notification will say when it has ejected. */
    fun keepWaitingEject(key: String) {
        OtgMasterState.pendingEjects.value[key]?.let {
            OtgMasterState.pendingEjects.value = OtgMasterState.pendingEjects.value + (key to it.copy(notify = true))
        }
    }

    /** The drives an Eject of the USB device [key] takes with it. */
    fun ejectTargets(key: String) = OtgMasterState.mountedDrives.filter { it.sourceDeviceName == key }

    /** True while something still needs the drive: an open file, or a backup that uses it. */
    fun deviceBusy(key: String): Boolean = drivesBusy(ejectTargets(key))

    /** The same for [drives] alone, and the backups mounted from them. */
    fun drivesBusy(drives: List<MountedDrive>): Boolean {
        val ids = drives.flatMap { d ->
            listOf(d.id) + app.fayaz.otgmaster.backup.BackupMounts.dependents(d.id).map { it.id }
        }
        if (ids.any { app.fayaz.otgmaster.provider.VeraCryptDocumentProvider.driveInUse(it) }) return true
        val jobs = app.fayaz.otgmaster.backup.JobStore.get(appContext).jobs.value
        return ids.any { id ->
            app.fayaz.otgmaster.ui.jobsForDrive(jobs, id).any { app.fayaz.otgmaster.backup.BackupExecutor.isBusy(it.id) }
        }
    }

    /**
     * Unmounts [drive]: off the list at once, then the filesystem and its decrypted device torn
     * down on another thread, then the USB connection released if nothing else on it needs it,
     * or the partition offered for unlocking again if other partitions are still mounted.
     * [onTornDown] runs on the main thread once the teardown is done, and not at all if it
     * fails: anything that tells the user the drive is safe to unplug belongs there. Called on
     * the main thread.
     */
    fun unmount(drive: MountedDrive, disconnected: Boolean = false, onTornDown: (() -> Unit)? = null) {
        drive.sourceDeviceName?.let { key ->
            pendingUnmounts.merge(key, 1) { a, b -> a + b }
        }
        // A backup mounted from a repository on this drive cannot outlive it.
        app.fayaz.otgmaster.backup.BackupMounts.dependents(drive.id).forEach { unmount(it, disconnected = disconnected) }
        app.fayaz.otgmaster.backup.BackupMounts.forget(drive.id)
        OtgMasterState.unmountsInFlight.incrementAndGet()
        val t0 = System.currentTimeMillis()
        val tRemoved = unlist(drive)
        val tNotified = System.currentTimeMillis()
        screen?.drivesChanged()
        val tUpdated = System.currentTimeMillis()
        removeShortcut(drive.id)
        // All of this is main-thread work. Refreshing the cards reads free space, which is
        // filesystem I/O, and on a slow card through a crypto layer that is the obvious candidate
        // for a stall — but it runs after removeDrive, so in principle it cannot delay a waiter
        // watching the mount list. Measured rather than assumed.
        android.util.Log.i("OTGMaster",
            "unmountDrive ${drive.id}: remove=${tRemoved - t0}ms" +
            " notify=${tNotified - tRemoved}ms update=${tUpdated - tNotified}ms" +
            " shortcut=${System.currentTimeMillis() - tUpdated}ms")
        // In the process scope: a teardown is flushing metadata, and it has to finish even if
        // Android destroys the screen meanwhile (review of #141, PR-3). The service stays in the
        // foreground until it has.
        app.fayaz.otgmaster.MountedDriveService.beginTeardown(appContext, drive.name)
        OtgMasterState.appScope.launch(Dispatchers.IO) {
          try {
            tearDown(drive)
            withContext(Dispatchers.Main) {
                val ejecting = drive.sourceDeviceName?.let { it in OtgMasterState.ejectedDevices } == true
                // A green "Unmounted" would overwrite the disconnect warning with good news,
                // and the message at the end of an Eject says more than one per partition.
                if (!disconnected && !ejecting) screen?.toast("Unmounted: ${drive.name}", true)
                log(appContext.getString(R.string.log_drive_unmounted, drive.name))

                val sourceKey = drive.sourceDeviceName
                val rawDevice = drive.rawBlockDevice
                val volCandidate = drive.sourceVolumeCandidate

                if (sourceKey != null && rawDevice != null) {
                    val stillUnmounting = (pendingUnmounts.merge(sourceKey, -1) { a, b -> a + b } ?: 0) > 0
                    val otherMounted = OtgMasterState.mountedDrives.any { it.sourceDeviceName == sourceKey }
                    val candidatesInForm = deviceCandidates.value.any { it.deviceName == sourceKey }
                    android.util.Log.i("OTGMaster",
                        "unmountDrive ${drive.id} done: plain=${drive.isPlain} stillUnmounting=$stillUnmounting" +
                        " otherMounted=$otherMounted candidatesInForm=$candidatesInForm" +
                        " raw=${objId(rawDevice)} opened=${objId(openedDevices[sourceKey])}")

                    // close() is idempotent, so a connection the detach handler already
                    // closed is safe to close again. What is not safe is closing one a
                    // mounted partition still reads through.
                    val rawInUse = OtgMasterState.mountedDrives.any { it.rawBlockDevice === rawDevice }
                    val current = openedDevices[sourceKey]
                    if (current != null && current !== rawDevice) {
                        // A newer connection to this device already exists. Restoring
                        // this one over it put a dead connection back in openedDevices,
                        // and every unlock through it failed with result == -1.
                        if (!rawInUse) rawDevice.close()
                    } else if (!stillUnmounting && !otherMounted && (ejecting || !candidatesInForm) &&
                            (ejecting || !OtgMasterState.holdConnections)) {
                        // Last partition from this USB — release the connection.
                        //
                        // This used to close only if openedDevices still held it, but a
                        // successful mount of the last encrypted partition removes the
                        // entry, so the connection was never closed: every remount leaked
                        // one, still holding the interface, while the next probe opened
                        // another to the same device.
                        openedDevices.remove(sourceKey)
                        if (!rawInUse) rawDevice.close()
                        if (ejecting) finishEject(sourceKey)
                    } else if (!ejecting && !drive.isPlain && volCandidate != null) {
                        // Other partitions still alive; restore this candidate so the user can remount.
                        openedDevices[sourceKey] = rawDevice
                        val existing = deviceCandidates.value.find { it.deviceName == sourceKey }
                        if (existing != null) {
                            deviceCandidates.value = deviceCandidates.value.map {
                                if (it.deviceName == sourceKey &&
                                        it.candidates.none { c -> c.slotKey == volCandidate.slotKey })
                                    it.copy(candidates = (it.candidates + volCandidate).sortedWith(compareBy({ c -> c.startBlock }, { c -> c.apfsVolume })))
                                else it
                            }
                        } else {
                            deviceCandidates.value = deviceCandidates.value + app.fayaz.otgmaster.UsbDeviceCandidate(
                                deviceName = sourceKey,
                                displayName = drive.sourceDeviceDisplayName ?: sourceKey,
                                blockDevice = rawDevice,
                                candidates = listOf(volCandidate),
                                plainPartitions = emptyList()
                            )
                        }
                    }
                }

                screen?.devicesChanged()
                onTornDown?.invoke()
            }
          } finally {
            OtgMasterState.unmountsInFlight.decrementAndGet()
            app.fayaz.otgmaster.MountedDriveService.endTeardown(appContext, drive.name)
          }
        }
    }

    /**
     * Unmounts every partition of [key] and releases the device, so Android can take it.
     * What was only offered for unlocking goes too: its connection holds the interface as well.
     * Called on the main thread.
     */
    fun ejectNow(key: String, notify: Boolean) {
        val targets = ejectTargets(key)
        val title = OtgMasterState.pendingEjects.value[key]?.title
            ?: targets.firstNotNullOfOrNull { it.sourceDeviceDisplayName } ?: key
        OtgMasterState.pendingEjects.value = OtgMasterState.pendingEjects.value - key
        OtgMasterState.driveWatchers.remove("eject:$key")
        if (targets.isEmpty()) return

        ejectsInFlight[key] = EjectInFlight(
            title,
            app.fayaz.otgmaster.usb.UsbAccess.androidCanRead(targets.map {
                app.fayaz.otgmaster.usb.EjectedPartition(it.isPlain, it.filesystemName)
            }),
            notify,
        )
        OtgMasterState.ejectedDevices.add(key)
        deviceCandidates.value = deviceCandidates.value.filterNot { it.deviceName == key }
        deferredCandidates.remove(key)
        val raws = targets.mapNotNull { it.rawBlockDevice }
        openedDevices.remove(key)?.takeIf { o -> raws.none { it === o } }?.let { o ->
            OtgMasterState.appScope.launch(Dispatchers.IO) { runCatching { o.close() } }
        }
        targets.forEach { unmount(it) }
    }

    /** The last partition is unmounted and the connection closed. */
    private fun finishEject(key: String) {
        val done = ejectsInFlight.remove(key) ?: return
        val message = appContext.getString(if (done.androidCanRead) R.string.eject_done_android else R.string.eject_done_other)
        log(appContext.getString(R.string.log_ejected, done.title))
        val s = screen
        s?.toast(message, true)
        if (done.notify || s?.isResumed != true) {
            app.fayaz.otgmaster.MountedDriveService.driveEjected(appContext, done.title, message)
        }
    }

    private fun objId(o: Any?): String = if (o == null) "null" else Integer.toHexString(System.identityHashCode(o))

    /** A launcher share target for [drive], so files can be shared straight onto it. */
    fun pushShortcut(drive: MountedDrive) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) return
        val shortcutManager = appContext.getSystemService(android.content.pm.ShortcutManager::class.java) ?: return
        val intent = android.content.Intent(appContext, app.fayaz.otgmaster.MainActivity::class.java).apply {
            action = android.content.Intent.ACTION_DEFAULT
            putExtra(app.fayaz.otgmaster.MainActivity.EXTRA_DRIVE_ID, drive.id)
        }
        val shortcut = android.content.pm.ShortcutInfo.Builder(appContext, "drive_share_${drive.id}")
            .setShortLabel(drive.name)
            .setLongLabel(drive.name)
            .setIcon(android.graphics.drawable.Icon.createWithResource(appContext, R.mipmap.ic_launcher))
            .setIntent(intent)
            .setCategories(setOf(app.fayaz.otgmaster.MainActivity.SHARE_TARGET_CATEGORY))
            .setLongLived(true)
            .build()
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                shortcutManager.pushDynamicShortcut(shortcut)
            } else {
                val live = OtgMasterState.mountedDrives.map { "drive_share_${it.id}" }.toSet()
                val stale = shortcutManager.dynamicShortcuts.map { it.id }.filter { it !in live }
                if (stale.isNotEmpty()) shortcutManager.removeDynamicShortcuts(stale)
                if (shortcutManager.dynamicShortcuts.size < shortcutManager.maxShortcutCountPerActivity)
                    shortcutManager.addDynamicShortcuts(listOf(shortcut))
            }
        } catch (e: Exception) {
            android.util.Log.w("OTGMaster", "share shortcut for ${drive.name} not added: ${e.message}")
        }
    }

    fun removeShortcut(driveId: String) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) return
        val shortcutManager = appContext.getSystemService(android.content.pm.ShortcutManager::class.java) ?: return
        shortcutManager.removeDynamicShortcuts(listOf("drive_share_$driveId"))
    }

    /** What a probe of a disk found: every partition, the plain ones, and those the form can act on. */
    data class Probed(
        val all: List<VolumeCandidate>,
        val plain: List<PlainPartition>,
        /** Without UNENCRYPTED (mounted as plain, or an unsupported filesystem) and UNKNOWN (not identified). */
        val unlockable: List<VolumeCandidate>,
    )

    /**
     * Reads [device]'s partition table and what each partition holds. Blocking I/O; call it off
     * the main thread. Throws if the partition table cannot be read.
     */
    fun probe(device: RawBlockDevice): Probed {
        val all = VeraCryptUnlocker().probeCandidates(device)
        // Detect plain filesystems here too, on the same IO thread (readBlocks is blocking).
        val plain = app.fayaz.otgmaster.fs.PlainPartitions.detect(device, all)
        // Only candidates the picker can act on. UNENCRYPTED has nothing to unlock — it is
        // either mounted as a plain partition or its filesystem is unsupported — and UNKNOWN
        // means the probe could not identify it at all.
        val unlockable = all.filter { it.containerType != ContainerType.UNKNOWN && it.containerType != ContainerType.UNENCRYPTED }
        return Probed(all, plain, unlockable)
    }

    /**
     * Re-reads a partly mounted drive [key] through its held connection [raw], under the device
     * mutex, and returns every partition and the locked ones not mounted yet: what Unmount or a
     * held connection leaves to offer again.
     */
    suspend fun probeLocked(key: String, raw: RawBlockDevice): Pair<List<VolumeCandidate>, List<VolumeCandidate>> {
        val probed = OtgMasterState.deviceMutex.withLock { VeraCryptUnlocker().probeCandidates(raw) }
        val mounted = OtgMasterState.mountedDrives.filter { it.sourceDeviceName == key }
        val mountedLabels = mounted.map { it.partitionLabel }.toSet()
        val mountedStarts = mounted.mapNotNull { it.sourceVolumeCandidate?.slotKey }.toSet()
        val locked = probed.filter {
            it.containerType != ContainerType.UNKNOWN && it.containerType != ContainerType.UNENCRYPTED &&
                it.label !in mountedLabels && it.slotKey !in mountedStarts
        }
        return probed to locked
    }

    /** What [openAndProbe] found: the drives it opened, as form entries, and what it says about the rest. */
    data class ProbeRun(
        /** One entry per drive opened, with every partition the probe found. */
        val devices: List<app.fayaz.otgmaster.UsbDeviceCandidate>,
        /** One reason per attached device that was not opened, whether or not another one was. */
        val notOpened: List<String>,
        /** One line per partition neither mounted nor offered, with its drive's name, so a drive with "missing" partitions says why. */
        val skipped: List<String>,
        /** The volumes Android was using just before the claim, for reportTakenFromAndroid. */
        val androidHad: List<String>,
    )

    /**
     * Opens every attached USB drive not in [excludeKeys] and reads its partitions (2b step 2,
     * slice 3). Blocking I/O; call it off the main thread. Throws if opening fails as a whole;
     * a drive whose partition table cannot be read comes back with no partitions, and the
     * failure goes to the report's history. [baseIndex] numbers the drives' display names after
     * those the form already shows; [knownVolumes] are the removable volumes Android had before.
     */
    fun openAndProbe(excludeKeys: Set<String>, knownVolumes: Set<String>, baseIndex: Int): ProbeRun {
        val opener = app.fayaz.otgmaster.usb.LibaumsRawBlockDeviceOpener(appContext)
        // What Android is using just before the claim.
        val androidHad = runCatching { app.fayaz.otgmaster.usb.UsbAccess.androidVolumeNames(appContext, knownVolumes) }
            .getOrDefault(emptyList())
        val openedList = opener.openAllAvailable(excludeKeys)
        val notOpened = opener.notOpened.toList()
        openedList.forEach {
            android.util.Log.i("OTGMaster", "probe opened ${it.deviceKey} as ${Integer.toHexString(System.identityHashCode(it.blockDevice))}")
        }
        val skipped = mutableListOf<String>()
        val devices = openedList.mapIndexed { index, opened ->
            val displayName = app.fayaz.otgmaster.usb.UsbDeviceDescriber.friendlyName(opened.usbDevice, baseIndex + index)
            val (all, plain, unlockable) = try {
                probe(opened.blockDevice)
            } catch (e: Exception) {
                e.printStackTrace()
                OtgMasterState.logFailure("probe", "Reading the partition table of $displayName failed", e)
                Probed(emptyList(), emptyList(), emptyList())
            }
            app.fayaz.otgmaster.fs.SkippedPartitions.lines(
                all, plain.map { it.startBlock }.toSet(), opened.blockDevice.blockSize, ::formatSizeForLog,
            ) { c ->
                runCatching {
                    FilesystemDetector.detectFromBytes(
                        opened.blockDevice.readBlocks(c.startBlock, minOf(4L, opened.blockDevice.blockCount - c.startBlock).toInt()))
                }.getOrDefault(DetectedFilesystem.Unknown)
            }.forEach { skipped += "$displayName · $it" }
            app.fayaz.otgmaster.fs.SkippedPartitions.guessed(all, opened.blockDevice.blockSize, ::formatSizeForLog) { c ->
                runCatching { opened.blockDevice.readBlocks(c.startBlock, 1) }.getOrNull()
            }.forEach { skipped += "$displayName · $it" }
            app.fayaz.otgmaster.UsbDeviceCandidate(opened.deviceKey, displayName, opened.blockDevice, unlockable, plain, all.size - unlockable.size)
        }
        return ProbeRun(devices, notOpened, skipped, androidHad)
    }

    private fun formatSizeForLog(bytes: Long): String = app.fayaz.otgmaster.formatSize(bytes)

    /** Newly probed drives split by what happens to them next; see [classify]. */
    data class Classified(
        /** Drives with plain partitions, all of which auto mount. */
        val withPlain: List<app.fayaz.otgmaster.UsbDeviceCandidate>,
        /** Drives with partitions to unlock, for the form or auto mount: the plain ones taken out. */
        val encrypted: List<app.fayaz.otgmaster.UsbDeviceCandidate>,
    )

    /**
     * Splits newly probed drives: every plain partition is mounted at once, and a drive with
     * partitions to unlock goes to the form with its plain ones left out (and counted as hidden),
     * so the form shows only what is still to unlock. Drives with no plain partition come first
     * in [Classified.encrypted], then the mixed ones, as the form always listed them.
     */
    fun classify(devices: List<app.fayaz.otgmaster.UsbDeviceCandidate>): Classified {
        val (hasPlain, pureEncrypted) = devices.partition { it.plainPartitions.isNotEmpty() }
        val (purePlain, mixed) = hasPlain.partition { device ->
            val plainStarts = device.plainPartitions.map { it.startBlock }.toSet()
            device.candidates.all { it.isIn(plainStarts) }
        }
        val mixedEncrypted = mixed.map { device ->
            val plainStarts = device.plainPartitions.map { it.startBlock }.toSet()
            val kept = device.candidates.filter { !it.isIn(plainStarts) }
            device.copy(candidates = kept, hiddenPartitions = device.hiddenPartitions + (device.candidates.size - kept.size))
        }
        return Classified(purePlain + mixed, pureEncrypted + mixedEncrypted)
    }

    // ── Scan (2b step 2, slice 4f) ───────────────────────────────────────────────────────────
    // What the screen's refreshDevices did after its own gates (on screen, the notifications
    // question): which attached devices to open, MTP phones and cameras, the emulator's disk,
    // plain partitions mounted at once, and the rest offered to the form or to auto mount. The
    // screen asks for it through the door. The probes run in the process scope rather than the
    // activity's, so a screen closed mid-probe no longer cancels one that has already opened a
    // drive; their in-flight flags are cleared by the probes themselves.

    private const val PREF_AUTO_MOUNT = "auto_mount"
    private const val PREF_READ_ONLY_DEFAULT = "read_only_default"
    private const val PREF_READ_ONLY_CHOICES = "read_only_partitions"

    private fun prefs() = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Settings → Auto mount. */
    fun autoMountOn(): Boolean = prefs().getBoolean(PREF_AUTO_MOUNT, false)

    // The settings the engine reads are written here, in its process, and the screen sets them
    // through the door (5d): preferences do not stay in step across processes, so a value the
    // screen wrote from ":ui" would not be seen by the engine's copy of the file.

    fun setAutoMount(on: Boolean) { prefs().edit().putBoolean(PREF_AUTO_MOUNT, on).apply() }

    /** Settings → Read-only mode: the default for any partition with no choice of its own. */
    fun readOnlyDefault(): Boolean = prefs().getBoolean(PREF_READ_ONLY_DEFAULT, false)

    fun setReadOnlyDefault(on: Boolean) { prefs().edit().putBoolean(PREF_READ_ONLY_DEFAULT, on).apply() }

    /** Each partition's own read-only choice from the unlock form, as "deviceKey@startBlock|0" or "…|1". */
    fun readOnlyChoices(): Set<String> = prefs().getStringSet(PREF_READ_ONLY_CHOICES, emptySet()).orEmpty()

    fun setReadOnlyChoice(deviceKey: String, startBlock: Long, readOnly: Boolean) {
        val key = "$deviceKey@$startBlock"
        val updated = readOnlyChoices().filterNot { it.substringBeforeLast('|', "") == key }.toSet() + "$key|${if (readOnly) 1 else 0}"
        prefs().edit().putStringSet(PREF_READ_ONLY_CHOICES, updated).apply()
    }

    /**
     * Whether a partition mounted with no form (a plain one, or one auto mount opens) is
     * read-only: its own choice from the unlock form if it has one, else Settings → Read-only mode.
     */
    fun readOnlyFor(deviceKey: String, startBlock: Long): Boolean {
        val key = "$deviceKey@$startBlock"
        val p = prefs()
        val choice = p.getStringSet(PREF_READ_ONLY_CHOICES, emptySet()).orEmpty()
            .firstOrNull { it.substringBeforeLast('|', "") == key }?.endsWith("|1")
        return choice ?: p.getBoolean(PREF_READ_ONLY_DEFAULT, false)
    }

    /** The hints last logged for an empty device list, so a scan does not repeat them. */
    private var lastNoDeviceHints: List<app.fayaz.otgmaster.usb.UsbHostDiagnosis.Hint>? = null

    /**
     * Looks at what is attached and opens what the USB access setting [mode] allows: [userScan]
     * is a tap on Scan, which opens drives whatever the setting says. Main thread; the opening
     * and probing run on IO.
     */
    fun scan(userScan: Boolean, mode: app.fayaz.otgmaster.usb.UsbAccessMode) {
        val devices = usb.getDevices()
        log(appContext.getString(R.string.log_found_usb_devices, devices.size))
        val mountedDeviceKeys = OtgMasterState.mountedDrives.mapNotNull { it.sourceDeviceName }.toSet()

        // Drop any opened, not-yet-mounted device that is no longer attached.
        dropStaleConnections(devices)
        if (devices.none { app.fayaz.otgmaster.usb.UsbDeviceDescriber.isMassStorageDevice(it) } &&
            !java.io.File("/dev/block/sda").canRead()) {
            rememberAndroidVolumes()
        }
        reofferPartlyMounted()

        if (devices.isEmpty()) {
            val qemuAlreadyHandled = QEMU_DEVICE_KEY in mountedDeviceKeys || QEMU_DEVICE_KEY in openedDevices || isQemuProbing
            if (!qemuAlreadyHandled) {
                val sda = java.io.File("/dev/block/sda")
                if (sda.exists() && sda.canRead()) {
                    if (QEMU_DEVICE_KEY in OtgMasterState.ejectedDevices || !mayOpenDrives(mode, userScan)) return
                    probeQemuAndOffer(sda)
                    return
                }
                deviceCandidates.value = emptyList()
                log(appContext.getString(R.string.log_no_usb_devices))
                logNoDeviceHints()
            }
            return
        }
        lastNoDeviceHints = null

        // Manual means nothing is opened before a Scan; Android does not mount phones and cameras.
        if (userScan || mode != app.fayaz.otgmaster.usb.UsbAccessMode.MANUAL) {
            mountMtpDevices(devices, mountedDeviceKeys)
        }

        // Devices not already mounted, not already in the form unprobed, and that expose a
        // mass-storage interface (skips USB hubs, keyboards and the like).
        val candidateDevices = devices.filter {
            val key = app.fayaz.otgmaster.usb.UsbDeviceDescriber.stableKey(it, usb.hasPermission(it))
            key !in mountedDeviceKeys && key !in openedDevices && !isUnmounting(key) &&
                key !in OtgMasterState.ejectedDevices && app.fayaz.otgmaster.usb.UsbDeviceDescriber.isMassStorageDevice(it)
        }
        if (candidateDevices.isEmpty()) {
            usbHint.value = null
            return
        }
        if (!mayOpenDrives(mode, userScan)) return

        val deviceNeedingPermission = candidateDevices.firstOrNull { !usb.hasPermission(it) }
        if (deviceNeedingPermission != null) requestPermission(deviceNeedingPermission) else probeAttached()
    }

    /** Android granted the USB permission for [device]: a phone or camera goes to MTP, a drive is opened. Main thread. */
    fun permissionGranted(device: android.hardware.usb.UsbDevice) {
        if (app.fayaz.otgmaster.mtp.MtpSession.isMtpDevice(device) &&
            !app.fayaz.otgmaster.usb.UsbDeviceDescriber.isMassStorageDevice(device)) {
            mountMtpDevices(listOf(device), OtgMasterState.mountedDrives.mapNotNull { it.sourceDeviceName }.toSet())
        } else probeAttached()
    }

    /**
     * Says why the phone may be listing no USB device: "Found 0 USB devices" was the whole log in
     * several reports (#8, #23, #26). Logged once until it changes.
     */
    private fun logNoDeviceHints() {
        val state = runCatching { app.fayaz.otgmaster.usb.UsbHostDiagnosis.read(appContext) }.getOrNull() ?: return
        val hints = app.fayaz.otgmaster.usb.UsbHostDiagnosis.hints(state)
        if (hints == lastNoDeviceHints) return
        lastNoDeviceHints = hints
        for (hint in hints) log(when (hint) {
            app.fayaz.otgmaster.usb.UsbHostDiagnosis.Hint.NO_HOST_SUPPORT -> appContext.getString(R.string.log_hint_no_usb_host)
            app.fayaz.otgmaster.usb.UsbHostDiagnosis.Hint.CONNECTED_TO_COMPUTER -> appContext.getString(R.string.log_hint_connected_to_computer)
            app.fayaz.otgmaster.usb.UsbHostDiagnosis.Hint.CHARGING_FROM_PORT -> appContext.getString(R.string.log_hint_charging_from_port)
            app.fayaz.otgmaster.usb.UsbHostDiagnosis.Hint.OTG_SWITCH -> appContext.getString(R.string.log_hint_otg_switch, state.manufacturer)
            app.fayaz.otgmaster.usb.UsbHostDiagnosis.Hint.OTG_SWITCH_OFF -> appContext.getString(R.string.log_hint_otg_switch_off)
        })
    }

    /**
     * Another phone or a camera over USB (MTP/PTP): each storage it reports is mounted read-only
     * as a drive. The phone must be unlocked and set to "File transfer"; if Android's own
     * file-transfer service already holds the device, opening fails and the log says so.
     */
    private fun mountMtpDevices(devices: List<android.hardware.usb.UsbDevice>, mountedKeys: Set<String>) {
        for (d in devices) {
            if (!app.fayaz.otgmaster.mtp.MtpSession.isMtpDevice(d) ||
                app.fayaz.otgmaster.usb.UsbDeviceDescriber.isMassStorageDevice(d)) continue
            val has = usb.hasPermission(d)
            val key = app.fayaz.otgmaster.usb.UsbDeviceDescriber.stableKey(d, has)
            if (key in mountedKeys || !mtpInFlight.add(key)) continue
            if (!has) {
                mtpInFlight.remove(key)
                requestPermission(d)
                return
            }
            OtgMasterState.appScope.launch(Dispatchers.IO) {
                try {
                    val drives = mountMtp(d, key)
                    withContext(Dispatchers.Main) { screen?.drivesMounted(drives.map { it.id }, emptyList()) }
                } catch (e: Exception) {
                    OtgMasterState.logFailure("mtp",
                        "Could not open ${app.fayaz.otgmaster.usb.UsbDeviceDescriber.friendlyName(d, 0)} over MTP", e)
                } finally {
                    mtpInFlight.remove(key)
                }
            }
        }
    }

    /** Opens and probes the emulator's disk, mounts its first plain partition, and offers the rest. */
    private fun probeQemuAndOffer(sda: java.io.File) {
        isQemuProbing = true
        OtgMasterState.appScope.launch(Dispatchers.IO) {
            try {
                val qemuCandidate = probeQemu(sda)
                val plainPartitions = qemuCandidate.plainPartitions
                withContext(Dispatchers.Main) {
                    isQemuProbing = false
                    if (plainPartitions.isNotEmpty()) mountPlainPartition(qemuCandidate, plainPartitions.first())
                    // Plain partitions out, so the form shows only what is encrypted (as for USB drives).
                    val plainStarts = plainPartitions.map { it.startBlock }.toSet()
                    val encrypted = qemuCandidate.candidates.filter { !it.isIn(plainStarts) }
                    if (encrypted.isNotEmpty()) {
                        log(appContext.getString(R.string.log_found_candidates_qemu, encrypted.size))
                        offer(listOf(qemuCandidate.copy(candidates = encrypted)), replaceForm = true)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    isQemuProbing = false
                    log(appContext.getString(R.string.log_error_probing_qemu_candidates, e.reason()))
                }
            }
        }
    }

    /**
     * Opens and probes every attached drive not already mounted, open or waiting for an unmount,
     * adding what it finds to the form rather than replacing it, so an unlock in progress on one
     * drive is not disturbed by a second one appearing. [quietIfNone]: say nothing when every
     * attached drive is already open. Main thread; the work runs on IO.
     */
    fun probeAttached(quietIfNone: Boolean = false) {
        // Rapid repeated ATTACHED broadcasts (a flaky OTG connection re-enumerating) could
        // otherwise start several probes racing to open the same device, giving duplicate form
        // entries that mostly lose the race for the connection and end up broken.
        if (isProbingDevices) return
        isProbingDevices = true
        OtgMasterState.appScope.launch(Dispatchers.IO) {
            try {
                val excludeKeys = OtgMasterState.mountedDrives.mapNotNull { it.sourceDeviceName }.toSet() +
                    openedDevices.keys + pendingUnmounts.filterValues { it > 0 }.keys + OtgMasterState.ejectedDevices
                val run = try {
                    openAndProbe(excludeKeys, knownVolumes(), deviceCandidates.value.size)
                } catch (e: Exception) {
                    e.printStackTrace()
                    withContext(Dispatchers.Main) { log(appContext.getString(R.string.log_error_probing_candidates, e.reason())) }
                    return@launch
                }
                withContext(Dispatchers.Main) { applyProbe(run, quietIfNone) }
            } finally {
                withContext(Dispatchers.Main + kotlinx.coroutines.NonCancellable) { isProbingDevices = false }
            }
        }
    }

    /** What [probeAttached] found, applied on the main thread: plain partitions mounted, the rest offered. */
    private fun applyProbe(run: ProbeRun, quietIfNone: Boolean) {
        // Every device not opened says why, whether or not another one opened.
        run.notOpened.forEach { log(appContext.getString(R.string.log_could_not_open_device, it)) }
        if (run.devices.isEmpty()) {
            // Every attached device was already open. If any are held for an auto-mount prompt
            // that never resolved, show them, so Scan works as a way back.
            if (deferredCandidates.isNotEmpty()) restoreDeferred()
            else if (!quietIfNone && run.notOpened.isEmpty()) log(appContext.getString(R.string.log_could_not_open_block_device))
            return
        }
        run.androidHad.forEach(::reportTakenFromAndroid)
        run.skipped.forEach(::log)
        val existingKeys = deviceCandidates.value.map { it.deviceName }.toSet()
        val (uniqueNew, duplicates) = run.devices.partition { it.deviceName !in existingKeys }
        // Close the redundant connections opened for drives already in the form by now.
        duplicates.forEach { it.blockDevice.close() }

        val classified = classify(uniqueNew)
        classified.withPlain.forEach { candidate ->
            openedDevices[candidate.deviceName] = candidate.blockDevice
            candidate.plainPartitions.forEach { mountPlainPartition(candidate, it) }
        }
        val encryptedNew = classified.encrypted
        encryptedNew.forEach { openedDevices[it.deviceName] = it.blockDevice }
        if (encryptedNew.isNotEmpty()) {
            log(appContext.getString(R.string.log_probed_devices, encryptedNew.joinToString(", ") { it.displayName }))
            offer(encryptedNew)
        }
    }

    /**
     * Newly probed drives with partitions to unlock: auto mount takes those it can (the screen
     * asks for the phone's lock first), and the form shows the rest. Those auto mount takes are
     * held back from the form while the prompt is up, so it does not flash behind it, and come
     * back through [restoreDeferred] however the prompt ends. With no screen there is no prompt,
     * so everything goes to the form for the next one. [replaceForm]: the emulator's disk, the
     * only drive there is, replaces whatever the form held, as it always did.
     */
    private fun offer(newCandidates: List<app.fayaz.otgmaster.UsbDeviceCandidate>, replaceForm: Boolean = false) {
        val s = screen
        val toAutoMount = if (s == null) emptyList() else
            autoMountChoice(newCandidates, autoMountOn(), excludedKeys()) { key, start -> hasSaved(key, start) }
        val names = toAutoMount.map { it.deviceName }.toSet()
        newCandidates.filter { it.deviceName in names }.forEach { deferredCandidates[it.deviceName] = it }
        val forForm = newCandidates.filter { it.deviceName !in names }
        if (replaceForm) {
            if (forForm.isNotEmpty()) deviceCandidates.value = forForm
        } else {
            val shown = deviceCandidates.value.map { it.deviceName }.toSet()
            deviceCandidates.value = deviceCandidates.value + forForm.filter { it.deviceName !in shown }
        }
        if (toAutoMount.isNotEmpty()) {
            toAutoMount.forEach { autoMountAttempted.add(it.deviceName) }
            s?.autoMountWanted(toAutoMount.map(DeviceSnapshot::of))
        }
    }

    /** Puts back in the form anything held for an auto-mount prompt, less any partition mounted since. Main thread; safe to repeat. */
    fun restoreDeferred() {
        if (deferredCandidates.isEmpty()) return
        val shown = deviceCandidates.value.map { it.deviceName }.toSet()
        // Mounted partitions, not devices: testing the device threw away every still-locked
        // partition on a drive with any partition mounted. On a drive with plain ext4 on p2 and
        // VeraCrypt on p1, auto-mounting p2 made p1 unreachable: cancelling the prompt left the
        // form saying "No USB drives available to mount" with the drive plugged in.
        val mountedPartitions = OtgMasterState.mountedDrives.mapNotNull { drive ->
            val start = drive.sourceVolumeCandidate?.startBlock ?: return@mapNotNull null
            drive.sourceDeviceName?.let { it to start }
        }.toSet()
        val toRestore = deferredCandidates.values.mapNotNull { device ->
            if (device.deviceName in shown) return@mapNotNull null
            val remaining = device.candidates.filter { (device.deviceName to it.startBlock) !in mountedPartitions }
            if (remaining.isEmpty()) null else device.copy(candidates = remaining)
        }
        deferredCandidates.clear()
        if (toRestore.isNotEmpty()) deviceCandidates.value = deviceCandidates.value + toRestore
    }

    /**
     * Mounts the plain partition [plain] of [candidate], read-only as [readOnlyFor] says, and
     * tells the screen. Main thread; the mount runs on IO.
     */
    fun mountPlainPartition(candidate: app.fayaz.otgmaster.UsbDeviceCandidate, plain: PlainPartition) {
        val mountKey = "${candidate.deviceName}@${plain.startBlock}"
        val alreadyMounted = OtgMasterState.mountedDrives.any {
            it.isPlain && it.sourceDeviceName == candidate.deviceName && it.partitionLabel == plain.label
        }
        if (alreadyMounted || !plainMountsInFlight.add(mountKey)) {
            android.util.Log.i("OTGMaster", "mountPlainPartition: ${plain.label} already mounted or mounting, skipped")
            return
        }
        val deviceDisplayName = candidate.displayName
        log("Mounting ${plain.filesystemName} on $deviceDisplayName…")
        OtgMasterState.appScope.launch(Dispatchers.IO) {
            try {
                // Read-only mode covers plain drives too (#165): they mount with no form.
                val mountedDrive = mountPlain(candidate.deviceName, deviceDisplayName, candidate.blockDevice, plain,
                    readOnlyFor(candidate.deviceName, plain.startBlock))
                withContext(Dispatchers.Main) {
                    pushShortcut(mountedDrive)
                    screen?.drivesMounted(listOf(mountedDrive.id), listOf(deviceDisplayName))
                    log(appContext.getString(R.string.log_mounted_successfully, deviceDisplayName,
                        mountedDrive.fileSystem.capacity / (1024 * 1024)))
                    // openedDevices keeps the connection: on a drive with encrypted partitions
                    // too, those still need it. The last unlock or the unplug closes it.
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    screen?.toast("Mount failed: ${e.message ?: "Unknown error"}", false)
                    log("Failed to mount ${candidate.displayName}: ${e.reason()}")
                }
            } finally {
                // Only after addDrive (or the failure): from then on mountedDrives answers.
                plainMountsInFlight.remove(mountKey)
            }
        }
    }

    /**
     * Says that taking a drive cut Android off mid-use. With USB access on Always the app takes
     * a drive as it appears, and Android may have mounted a partition of it by then (vold mounts
     * ext4 about 10 s after a plug-in on the OnePlus 7), or be checking one; Scan takes a drive
     * Android mounted after an Eject. The kernel then drops the disk under Android, and a file
     * it was writing can be left incomplete. [openAndProbe] lists Android's volumes just before
     * it claims the drive, and this runs for each once the claim has succeeded: in the log, on
     * screen, and as an Android toast when the screen is not in front.
     *
     * Not Android's own volume callback: a volume lost that way leaves the list the callback
     * reports from, so its last states never arrive (Galaxy Tab A9+, Android 16: mounted,
     * ejecting, unmounted, bad_removal, of which the app heard none).
     */
    private fun reportTakenFromAndroid(volumeName: String) {
        val message = appContext.getString(R.string.usb_taken_from_android, volumeName)
        log(message)
        val s = screen
        s?.toast(message, false)
        if (s?.isResumed != true) android.widget.Toast.makeText(appContext, message, android.widget.Toast.LENGTH_LONG).show()
    }

    /** Adds a freshly mounted drive to the list, says if it is read-only, tells the Files app. */
    private fun listMounted(drive: MountedDrive) {
        OtgMasterState.addDrive(drive)
        drive.readOnlyReason?.let { reason -> log("${drive.name} is read-only: $reason") }
        appContext.contentResolver.notifyChange(
            android.provider.DocumentsContract.buildRootsUri(app.fayaz.otgmaster.provider.VeraCryptDocumentProvider.AUTHORITY), null
        )
    }

    /**
     * Memory the phone has free right now, for refusing an Argon2 keyslot that cannot fit
     * before it starts: running out part way is a kill, not an exception the unlock can catch.
     */
    private fun availableMemoryBytes(): Long? = runCatching {
        val info = android.app.ActivityManager.MemoryInfo()
        (appContext.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).getMemoryInfo(info)
        info.availMem
    }.getOrNull()

    /**
     * Wraps [device] in the block cache unless configuration disables it.
     *
     * Returning the bare device when disabled lets the cache be A/B'd in one
     * session; [device] already implements BlockDeviceDriver in both mount paths.
     */
    fun wrapWithCache(device: RawBlockDevice, filesystemName: String): RawBlockDevice {
        val cfg = OtgMasterState.cacheConfig
        if (cfg?.enabled == false) {
            log("Block cache: DISABLED for this mount")
            android.util.Log.i("OTGMaster", "block cache disabled for this mount")
            return device
        }
        val readAhead = cfg?.readAheadBytes ?: readAheadFor(filesystemName)
        android.util.Log.i("OTGMaster", "block cache enabled, readahead $readAhead bytes")
        return app.fayaz.otgmaster.block.CachedBlockDevice(device, readAheadBytes = readAhead)
    }

    /**
     * Cache line size for a filesystem.
     *
     * exFAT re-reads a small metadata region thousands of times, so a 64 KiB line
     * is nearly free and pays back 90x on a cold directory listing. FAT32 at small
     * cluster sizes walks a large FAT sparsely, where the same readahead was pure
     * amplification and made cold listings 2-4x slower. Measured in
     * docs/IO_PERFORMANCE.md.
     */
    private fun readAheadFor(filesystemName: String): Int = when {
        filesystemName.contains("exFAT", ignoreCase = true) ->
            app.fayaz.otgmaster.block.CachedBlockDevice.DEFAULT_READAHEAD_BYTES
        filesystemName.startsWith("ext", ignoreCase = true) ->
            app.fayaz.otgmaster.block.CachedBlockDevice.DEFAULT_READAHEAD_BYTES
        else ->
            app.fayaz.otgmaster.block.CachedBlockDevice.FAT_READAHEAD_BYTES
    }
}
