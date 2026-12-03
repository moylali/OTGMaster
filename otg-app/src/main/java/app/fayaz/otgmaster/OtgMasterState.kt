package app.fayaz.otgmaster

import me.jahnen.libaums.core.fs.FileSystem
import app.fayaz.otgmaster.block.RawBlockDevice
import app.fayaz.otgmaster.veracrypt.VolumeCandidate
import androidx.compose.runtime.mutableStateOf
import java.util.concurrent.CopyOnWriteArrayList

data class MountedDrive(
    val id: String,
    val name: String,
    val fileSystem: FileSystem,
    val blockDevice: RawBlockDevice?,
    /** Stable USB device identity (see UsbDeviceDescriber.stableKey) this drive was unlocked
     * from, used to avoid re-probing/re-mounting the same physical device while it's mounted. */
    val sourceDeviceName: String? = null,
    /** Human-readable USB device name (e.g. "Kingston DataTraveler") for display purposes. */
    val sourceDeviceDisplayName: String? = null,
    /** True for auto-mounted plain (unencrypted) drives — no unmount action shown. */
    val isPlain: Boolean = false,
    /** The raw USB block device shared across all partitions on the same physical drive.
     * Used by unmountDrive to close the USB connection only when ALL partitions are gone. */
    val rawBlockDevice: RawBlockDevice? = null,
    /** The specific VolumeCandidate this encrypted partition was unlocked from.
     * Restored to _deviceCandidates when the drive is unmounted so the user can remount. */
    val sourceVolumeCandidate: VolumeCandidate? = null,
    /** Partition label shown in the card header (e.g. "Partition 1", "Whole device"). */
    val partitionLabel: String = "",
    /** Detected filesystem name for the tag chip (e.g. "exFAT", "ext4", "FAT32"). */
    val filesystemName: String = "",
    /** The user chose read-only for this partition; see ReadOnlyBlockDeviceDriver. */
    val mountedReadOnly: Boolean = false,
    /** First block of the partition on the raw device, and its length; null when unknown. */
    val partitionStartBlock: Long? = null,
    val partitionBlockCount: Long? = null,
    /** VeraCrypt's Normal, Hidden or Outer for a VeraCrypt mount; null for any other. */
    val veraCryptVolumeType: app.fayaz.otgmaster.veracrypt.VeraCryptVolumeType? = null,
    /** Set on an outer volume mounted with its hidden volume protected. */
    val hiddenVolumeProtection: app.fayaz.otgmaster.veracrypt.HiddenVolumeProtection? = null,
) {
    /**
     * Why the volume refuses writes, or null if it is writable. ext4 and NTFS can
     * refuse on their own (a journal needing recovery), and their reason takes precedence.
     */
    val readOnlyReason: String?
        get() = (fileSystem as? app.fayaz.otgmaster.ext4.Ext4FileSystem)?.readOnlyReason
            ?: (fileSystem as? app.fayaz.otgmaster.ntfs.NtfsFileSystem)?.readOnlyReason
            ?: (fileSystem as? app.fayaz.otgmaster.apfs.ApfsFileSystem)?.readOnlyReason
            ?: (fileSystem as? app.fayaz.otgmaster.hfs.HfsFileSystem)?.readOnlyReason
            ?: (if (mountedReadOnly) app.fayaz.otgmaster.ext4.Ext4FileSystem.MOUNTED_READ_ONLY else null)
            ?: if (hiddenVolumeProtection?.triggered == true) "it stopped taking writes until it is unmounted" else null

    val isReadOnly: Boolean get() = readOnlyReason != null

    /** True for a hidden volume, and for an outer one with its hidden volume protected. */
    val isHiddenOrOuter: Boolean
        get() = veraCryptVolumeType == app.fayaz.otgmaster.veracrypt.VeraCryptVolumeType.HIDDEN ||
            veraCryptVolumeType == app.fayaz.otgmaster.veracrypt.VeraCryptVolumeType.OUTER

    /** The card's tag, VeraCrypt's Type column. Null for a normal volume and anything else. */
    val volumeTypeLabel: String?
        get() = when (veraCryptVolumeType) {
            app.fayaz.otgmaster.veracrypt.VeraCryptVolumeType.HIDDEN -> "HIDDEN"
            app.fayaz.otgmaster.veracrypt.VeraCryptVolumeType.OUTER ->
                if (hiddenVolumeProtection?.triggered == true) "OUTER(!)" else "OUTER"
            else -> null
        }

    /**
     * The partition's identity across a re-plug, which a fresh mount does not keep in [id].
     * [sourceDeviceName] carries the serial (it is taken with permission held), so two sticks
     * of the same model do not share it; a stick with no serial falls back to its bus path,
     * which changes on re-plug, and then its history simply does not carry over.
     */
    val partitionKey: String
        get() = "${sourceDeviceName ?: id}#${partitionStartBlock ?: partitionLabel}"
}

/** A mounted partition's USB device went away without being unmounted (issue #50). */
data class DisconnectEvent(
    val atMillis: Long,
    /** Battery level at the moment of the drop, or null if the phone did not report it. */
    val batteryPercent: Int?,
    /**
     * The phone was plugged into power: a charger or a powered hub. Android shows apps
     * neither the hub nor the port's current, so this is the one sign the drive was not
     * running off the phone's battery.
     */
    val externalPower: Boolean,
)

/**
 * The card left behind by a partition that dropped while mounted. It holds no file system
 * or block device: those belong to a device that is gone, and touching them would be I/O
 * against a dead handle.
 */
data class DisconnectedDrive(
    val partitionKey: String,
    val title: String,
    val filesystemName: String,
    val containerType: app.fayaz.otgmaster.veracrypt.ContainerType?,
    val event: DisconnectEvent,
)

/** An Eject waiting for a transfer to finish. [notify]: the user dismissed the dialog, so tell them after. */
data class PendingEject(val deviceKey: String, val title: String, val notify: Boolean = false)

/** The same for an Unmount of one partition, by [MountedDrive.id]. */
data class PendingUnmount(val driveId: String, val title: String, val notify: Boolean = false)

object OtgMasterState {
    val mountedDrives = CopyOnWriteArrayList<MountedDrive>()

    /**
     * Partitions that dropped while mounted, shown as cards until the same partition
     * mounts again or the user dismisses them. Process-wide rather than in the activity,
     * so a rotation does not lose them; nothing is persisted, so a restart does.
     */
    val disconnectedDrives = mutableStateOf<List<DisconnectedDrive>>(emptyList())

    /** Every unexpected disconnect this session, by [MountedDrive.partitionKey], newest first. */
    val disconnectHistory = mutableStateOf<Map<String, List<DisconnectEvent>>>(emptyMap())

    private const val HISTORY_PER_PARTITION = 10

    fun recordDisconnect(drive: DisconnectedDrive) {
        disconnectedDrives.value =
            disconnectedDrives.value.filterNot { it.partitionKey == drive.partitionKey } + drive
        val history = disconnectHistory.value
        disconnectHistory.value = history + (drive.partitionKey to
            (listOf(drive.event) + history[drive.partitionKey].orEmpty()).take(HISTORY_PER_PARTITION))
    }

    fun dismissDisconnected(partitionKey: String) {
        disconnectedDrives.value = disconnectedDrives.value.filterNot { it.partitionKey == partitionKey }
    }

    /** A partition mounting again closes its disconnected card; its history stays. */
    fun clearDisconnectedFor(mounted: Collection<MountedDrive>) {
        val keys = mounted.map { it.partitionKey }.toSet()
        if (disconnectedDrives.value.any { it.partitionKey in keys }) {
            disconnectedDrives.value = disconnectedDrives.value.filterNot { it.partitionKey in keys }
        }
    }

    /**
     * The recent log lines, mirrored here so another activity can read them.
     *
     * MainActivity keeps the list the UI renders; this is the same content, process
     * wide, for the report screen. [MAX_LOG_LINES] lines, each stamped with the time
     * it was written, and a line that repeats the one before is folded into it
     * ("… (repeated ×10, last 12:05:10)"), so a drive failing in a loop costs one
     * line instead of the whole history.
     */
    private val logHistory = CopyOnWriteArrayList<String>()

    const val MAX_LOG_LINES = 200

    fun recordLog(line: String) {
        // One time for both lists, so FeedbackPayload can tell a USB line already in
        // the recent log by equality.
        val now = System.currentTimeMillis()
        appendFolded(logHistory, line, MAX_LOG_LINES, now)
        if (line.startsWith("USB:") || line.startsWith("libaums:")) {
            appendFolded(usbHistory, line, MAX_USB_EVENTS, now)
        }
    }

    private val REPEATED = Regex(""" \(repeated ×(\d+), last \d\d:\d\d:\d\d\)$""")
    private val STAMP = Regex("""^\d\d:\d\d:\d\d """)

    /** "12:01:03" for [now]. */
    fun stamp(now: Long = System.currentTimeMillis()): String =
        java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date(now))

    /**
     * Adds [line] to [list] with a time stamp, or, when the last entry is the same
     * line, counts it there instead. Keeps at most [max] entries, oldest dropped.
     * Shared by the UI's list and the report's history so both read the same.
     */
    @Synchronized
    fun appendFolded(list: MutableList<String>, line: String, max: Int, now: Long = System.currentTimeMillis()) {
        val time = stamp(now)
        val last = list.lastOrNull()
        if (last != null) {
            val m = REPEATED.find(last)
            val text = (if (m != null) last.substring(0, m.range.first) else last).replaceFirst(STAMP, "")
            if (text == line) {
                val n = (m?.groupValues?.get(1)?.toInt() ?: 1) + 1
                val first = STAMP.find(last)?.value ?: ""
                list[list.size - 1] = "$first$line (repeated ×$n, last $time)"
                return
            }
        }
        while (list.size >= max) list.removeAt(0)
        list.add("$time $line")
    }

    fun recentLogs(): List<String> = logHistory.toList()

    /**
     * The USB layer's own lines ("USB: ..." from LibaumsRawBlockDevice, "libaums: ..."
     * from the driver), kept apart from [logHistory].
     *
     * They are written when a drive is opened or fails, which is usually long before the
     * user taps Report issue; by then a mount, an unlock and a few scans can have pushed
     * them out of the last 50 lines, and the report arrives without the one thing it was
     * needed for. FeedbackPayload puts any that fell out back in, ahead of the recent log.
     */
    private val usbHistory = CopyOnWriteArrayList<String>()
    private const val MAX_USB_EVENTS = 40

    fun usbEvents(): List<String> = usbHistory.toList()

    /**
     * True while a benchmark is running, so whichever screen is in front can hold the
     * display on.
     *
     * The screen going off is not a cosmetic problem: the CPU throttles, decryption is
     * CPU-bound, and the block layer measured 7.27 MB/s asleep against 17.26 awake. A
     * dozed run reads as a regression, which is how one was first misread. The bench
     * screen holds the flag itself, but MainActivity can end up in front — the mount
     * pre-flight brings it forward — and it needs to hold it too.
     */
    val benchmarkRunning = mutableStateOf(false)

    fun clearLogHistory() = logHistory.clear()

    /**
     * Optional sink for user-visible log lines, installed by MainActivity while it
     * is alive.
     *
     * Lets components with no activity reference — a manifest-declared receiver, a
     * background worker — surface progress in the app's log pane. The sink is
     * responsible for hopping to the main thread; callers may be on any thread.
     */
    @Volatile
    var logSink: ((String) -> Unit)? = null

    /**
     * A failure's reason into the log, for paths that used to tell only logcat: a
     * report is all a maintainer gets, so every failure says what failed and why.
     * At most [MAX_FAILURE_LINES] per [kind] per process, so a path failing in a loop
     * (a native read on a dying drive) cannot fill the log by itself.
     */
    fun logFailure(kind: String, what: String, e: Throwable) = logFailure(kind, what, e.reason())

    /** The same with the reason already worded, as a screen sends it through the door (5c). */
    fun logFailure(kind: String, what: String, reason: String) {
        val n = failureCounts.merge(kind, 1, Int::plus) ?: 1
        if (n <= MAX_FAILURE_LINES) log("$what: $reason")
        else if (n == MAX_FAILURE_LINES + 1) log("$kind: further failures not logged")
    }

    private val failureCounts = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private const val MAX_FAILURE_LINES = 10

    fun log(line: String) {
        // With no activity alive the line used to be dropped. USB recovery happens
        // in the background too — a copy from the Files app reads through the
        // DocumentsProvider with MainActivity gone — and those are the lines a
        // "Report issue" needs (#71, #88), so they go to the report's history anyway.
        val sink = logSink
        if (sink != null) sink(line) else recordLog(line)
    }

    /**
     * Unlocks and mounts every currently-probed candidate with these credentials,
     * bypassing the UI form.
     *
     * Installed by the engine (MountCoordinator.init) in the app's main process, so it
     * works with no activity alive (slice 4i). Exists so callers without an
     * activity reference can mount — test automation today, and the planned
     * backup service, which has to mount with no user present.
     */
    fun interface MountRequest {
        /**
         * @param readOnly overrides the user's "read-only by default" choice for the
         *   encrypted partitions this mounts; null keeps it. The benchmark passes false
         *   when it means to write: on a phone set to read-only by default, a run's
         *   write sections otherwise all failed against read-only mounts.
         * @param hiddenHeaders false tries VeraCrypt's standard headers only; true (the
         *   default) then tries the hidden header of every VeraCrypt partition still locked.
         */
        fun mount(password: String, pim: Int?, cipherName: String, hashName: String, readOnly: Boolean?,
                  hiddenHeaders: Boolean)
    }

    @Volatile
    var mountRequest: MountRequest? = null

    /** Debug builds only: holds an unlock in progress long enough for a test to see the form during it. */
    @Volatile
    var testUnlockHold: java.util.concurrent.CountDownLatch? = null

    /**
     * Unlocks a [MountRequest] has started and not yet finished, successfully or not.
     * Unlocks run one at a time and a key derivation can take many seconds, so the
     * number of mounted drives going quiet for a while does not mean they are done.
     */
    val unlocksInFlight = java.util.concurrent.atomic.AtomicInteger(0)

    /**
     * Unmounts started and not yet finished, including the bookkeeping that puts an
     * encrypted partition back on the candidate list. That runs after the device lock,
     * so it can trail the mount list emptying by more than a minute; a mount request
     * made in between saw none of the partitions still waiting (run 5, Drive 2).
     */
    val unmountsInFlight = java.util.concurrent.atomic.AtomicInteger(0)

    /**
     * While true, unmounting a drive's last partition keeps its USB connection open
     * instead of releasing it. Set by the debug benchmark around its own unmount and
     * remount: a released stick is taken by Android's own storage stack within about a
     * second, which runs fsck on it and mounts its partitions read-write, and the app
     * then pulls it back out from under those mounts. Seen on the OnePlus 7, where
     * vold mounted four partitions of a device-matrix drive mid-run.
     */
    @Volatile
    var holdConnections = false

    /**
     * USB devices Eject released, by [MountedDrive.sourceDeviceName]. The app leaves these alone
     * until the device is unplugged or the user taps Scan, so Android can take them.
     */
    val ejectedDevices: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** Devices waiting to eject once they are idle, by the same key. */
    val pendingEjects = mutableStateOf<Map<String, PendingEject>>(emptyMap())

    /**
     * Work that must outlive any one MainActivity: the watchers behind a pending Unmount or
     * Eject, and an unmount's teardown (flush and close). Review of #141, PR-3: they ran in the
     * activity's lifecycleScope, so Android destroying the activity (it keeps the process and
     * the foreground service) cancelled a pending Unmount, and the volume stayed unlocked.
     */
    val appScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)

    /** The running watchers in [appScope], by "unmount:<drive id>" or "eject:<device key>". */
    val driveWatchers = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Job>()

    /**
     * Serialises the device I/O of unlocks, mounts and unmounts across the process. It was a
     * field of MainActivity, so a teardown still running after a recreated activity's mount
     * started held a different lock from it.
     *
     * Every partition of a drive shares one USB mass-storage device with a single command pipe.
     * Auto mount unlocked each candidate at once, so a four-partition drive had four unlocks
     * reading the same device together: on a Pixel 10 Pro XL the transport collapsed with "Could
     * not read from device, result == -1" and "MAX_RECOVERY_ATTEMPTS Exceeded", two partitions
     * never mounted, and the retry storm ran long enough to starve the next unmount. Reads are
     * serialised inside LibaumsRawBlockDevice already; this keeps whole unlock sequences from
     * interleaving, which is what the device could not take.
     */
    val deviceMutex = kotlinx.coroutines.sync.Mutex()

    /** Partitions waiting to unmount once they are idle, by [MountedDrive.id]. */
    val pendingUnmounts = mutableStateOf<Map<String, PendingUnmount>>(emptyMap())

    /**
     * For the E2E suite: while set, an unmount's teardown (flush and close) waits for it
     * before it starts, so a test can check that nothing calls the drive safe to unplug
     * before the teardown has run. Null in normal use.
     */
    @Volatile
    var unmountTeardownGate: java.util.concurrent.CountDownLatch? = null

    /** Unmounts every drive. Installed by the engine (MountCoordinator.init) in the main process. */
    @Volatile
    var unmountAllRequest: (() -> Unit)? = null

    /**
     * Handles the USB device with this key going away, as Android's detach broadcast
     * would. For the E2E suite: the emulator's drive is read through /dev/block/sda, not
     * as a UsbDevice, so when QEMU removes it Android sends no broadcast at all.
     * Installed by the engine (MountCoordinator.init) in the main process.
     */
    @Volatile
    var detachRequest: ((deviceKey: String) -> Unit)? = null

    /**
     * Block-cache configuration applied at mount time; null uses the
     * per-filesystem default.
     *
     * Exposed so the cache can be A/B'd within a single session. Comparing across
     * sessions proved unreliable — the block-layer control measured 22.03 MB/s in
     * one session and 12.94 MB/s in another with identical code, which is larger
     * than the effect being measured.
     */
    data class CacheConfig(val enabled: Boolean = true, val readAheadBytes: Int? = null)

    @Volatile
    var cacheConfig: CacheConfig? = null
    
    fun getDrive(id: String): MountedDrive? {
        return mountedDrives.find { it.id == id }
    }
    
    /**
     * Told the mounted list after every change, in mount order. The engine sets it
     * (MountCoordinator.init) to keep MountedDriveService in step; nothing else changes the list.
     */
    @Volatile
    var onMountedChanged: ((List<MountedDrive>) -> Unit)? = null

    /** Counts changes to the mounted list, for the engine's door to announce (2b step 2, slice 4). */
    val drivesVersion = kotlinx.coroutines.flow.MutableStateFlow(0L)

    fun addDrive(drive: MountedDrive) {
        mountedDrives.add(drive)
        onMountedChanged?.invoke(mountedDrives.toList())
        drivesVersion.value = drivesVersion.value + 1
    }
    
    fun removeDrive(id: String) {
        mountedDrives.removeIf { it.id == id }
        onMountedChanged?.invoke(mountedDrives.toList())
        drivesVersion.value = drivesVersion.value + 1
    }

    // Last in the object, so everything log() and logFailure() use is initialised before
    // the lines engine code logged earlier are handed over.
    init {
        app.fayaz.otgmaster.core.EngineLog.install(object : app.fayaz.otgmaster.core.EngineLog.Sink {
            override fun log(line: String) = OtgMasterState.log(line)
            override fun logFailure(kind: String, what: String, e: Throwable) =
                OtgMasterState.logFailure(kind, what, e)
        })
    }
}
