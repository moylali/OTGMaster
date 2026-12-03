package app.fayaz.otgmaster.engine

import app.fayaz.otgmaster.veracrypt.ContainerType
import app.fayaz.otgmaster.veracrypt.VolumeCandidate
import org.json.JSONArray
import org.json.JSONObject

/**
 * How [DriveSnapshot] and [DeviceSnapshot] cross the engine's door ([OtgEngineProvider]): as JSON
 * text in the call's Bundle (2b step 2, slice 4). Plain text so the same values arrive whether
 * the screen is in the engine's process or in ":ui", and so the round trip is testable on the JVM.
 */
object SnapshotJson {
    private fun JSONObject.optStringOrNull(key: String): String? = if (isNull(key)) null else getString(key)

    fun drive(d: DriveSnapshot): JSONObject = JSONObject()
        .put("id", d.id).put("name", d.name)
        .put("sourceDeviceName", d.sourceDeviceName ?: JSONObject.NULL)
        .put("sourceDeviceDisplayName", d.sourceDeviceDisplayName ?: JSONObject.NULL)
        .put("isPlain", d.isPlain).put("partitionLabel", d.partitionLabel).put("filesystemName", d.filesystemName)
        .put("containerType", d.containerType?.name ?: JSONObject.NULL)
        .put("readOnlyReason", d.readOnlyReason ?: JSONObject.NULL)
        .put("isHiddenOrOuter", d.isHiddenOrOuter)
        .put("volumeTypeLabel", d.volumeTypeLabel ?: JSONObject.NULL)
        .put("partitionKey", d.partitionKey).put("isBackup", d.isBackup).put("browseOnly", d.browseOnly)
        .put("needsJournalRecovery", d.needsJournalRecovery)
        .put("canRecover", d.canRecover)
        .put("formatBlocker", d.formatBlocker ?: JSONObject.NULL)
        .put("encryptBlocker", d.encryptBlocker ?: JSONObject.NULL)
        .put("partitionBytes", d.partitionBytes)

    fun drive(o: JSONObject) = DriveSnapshot(
        id = o.getString("id"), name = o.getString("name"),
        sourceDeviceName = o.optStringOrNull("sourceDeviceName"),
        sourceDeviceDisplayName = o.optStringOrNull("sourceDeviceDisplayName"),
        isPlain = o.getBoolean("isPlain"), partitionLabel = o.getString("partitionLabel"),
        filesystemName = o.getString("filesystemName"),
        containerType = o.optStringOrNull("containerType")?.let { ContainerType.valueOf(it) },
        readOnlyReason = o.optStringOrNull("readOnlyReason"),
        isHiddenOrOuter = o.getBoolean("isHiddenOrOuter"),
        volumeTypeLabel = o.optStringOrNull("volumeTypeLabel"),
        partitionKey = o.getString("partitionKey"), isBackup = o.getBoolean("isBackup"),
        browseOnly = o.getBoolean("browseOnly"), needsJournalRecovery = o.getBoolean("needsJournalRecovery"),
        canRecover = o.getBoolean("canRecover"),
        formatBlocker = o.optStringOrNull("formatBlocker"), encryptBlocker = o.optStringOrNull("encryptBlocker"),
        partitionBytes = o.getLong("partitionBytes"),
    )

    fun candidate(c: VolumeCandidate): JSONObject = JSONObject()
        .put("label", c.label).put("startBlock", c.startBlock)
        .put("blockCount", c.blockCount ?: JSONObject.NULL)
        .put("containerType", c.containerType.name).put("apfsVolume", c.apfsVolume)

    fun candidate(o: JSONObject) = VolumeCandidate(
        label = o.getString("label"), startBlock = o.getLong("startBlock"),
        blockCount = if (o.isNull("blockCount")) null else o.getLong("blockCount"),
        containerType = ContainerType.valueOf(o.getString("containerType")), apfsVolume = o.getInt("apfsVolume"),
    )

    fun device(d: DeviceSnapshot): JSONObject = JSONObject()
        .put("deviceName", d.deviceName).put("displayName", d.displayName)
        .put("candidates", JSONArray(d.candidates.map(::candidate)))
        .put("hiddenPartitions", d.hiddenPartitions).put("connection", d.connection)

    fun device(o: JSONObject): DeviceSnapshot {
        val cs = o.getJSONArray("candidates")
        return DeviceSnapshot(
            deviceName = o.getString("deviceName"), displayName = o.getString("displayName"),
            candidates = (0 until cs.length()).map { candidate(cs.getJSONObject(it)) },
            hiddenPartitions = o.getInt("hiddenPartitions"), connection = o.getInt("connection"),
        )
    }

    fun drives(list: List<DriveSnapshot>): String = JSONArray(list.map(::drive)).toString()
    fun drives(text: String): List<DriveSnapshot> = JSONArray(text).let { a -> (0 until a.length()).map { drive(a.getJSONObject(it)) } }
    fun devices(list: List<DeviceSnapshot>): String = JSONArray(list.map(::device)).toString()
    fun devices(text: String): List<DeviceSnapshot> = JSONArray(text).let { a -> (0 until a.length()).map { device(a.getJSONObject(it)) } }
}
