package app.fayaz.otgmaster.engine

import app.fayaz.otgmaster.UsbDeviceCandidate

/**
 * Which newly offered drives auto mount unlocks with their saved passwords (2b step 2, slice 3d).
 * Pure, so the rules can be tested without a phone; MountCoordinator.autoMountChoice feeds it
 * the engine's state and the settings.
 *
 * A drive is chosen when auto mount is on and the drive is not:
 * - already tried since this screen took over ([attempted]), so a cancelled prompt is not
 *   shown again on every probe;
 * - unmounted by hand while still attached ([manuallyUnmounted]), until it is replugged;
 * - holding credentials typed this session ([sessionKeys]), which the form already uses;
 * - excluded from auto mount in Settings ([excluded]);
 * and at least one of its partitions has a saved password ([hasSaved], by device key and start).
 */
object AutoMountChoice {
    fun choose(
        candidates: List<UsbDeviceCandidate>,
        enabled: Boolean,
        excluded: Set<String>,
        attempted: Set<String>,
        manuallyUnmounted: Set<String>,
        sessionKeys: Set<String>,
        hasSaved: (deviceKey: String, startBlock: Long) -> Boolean,
    ): List<UsbDeviceCandidate> {
        if (!enabled) return emptyList()
        return candidates.filter {
            it.deviceName !in attempted &&
                it.deviceName !in manuallyUnmounted &&
                it.deviceName !in sessionKeys &&
                it.candidates.any { c -> hasSaved(it.deviceName, c.startBlock) } &&
                it.deviceName !in excluded
        }
    }
}
