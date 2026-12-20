package com.axeron.ultimate.data

data class GameTarget(
    val id: String,
    val label: String,
    val packageNames: List<String>
)

object GameCatalog {
    val targets = listOf(
        GameTarget("roblox", "Roblox", listOf("com.roblox.client")),
        GameTarget("mlbb", "Mobile Legends", listOf("com.mobile.legends", "com.mobile.legends.mi"))
    )
    fun byPackage(packageName: String): GameTarget? = targets.firstOrNull { packageName in it.packageNames }
    fun byId(id: String): GameTarget? = targets.firstOrNull { it.id == id }
}

data class DeviceProfile(
    val manufacturer: String,
    val brand: String,
    val model: String,
    val device: String,
    val androidRelease: String,
    val sdkInt: Int,
    val securityPatch: String,
    val socManufacturer: String,
    val socModel: String,
    val board: String,
    val primaryAbi: String,
    val supportedAbis: List<String>,
    val kernel: String,
    val cpuCores: Int,
    val totalRamMb: Long,
    val rootAvailable: Boolean,
    val compatibility: String,
    val capabilities: List<String>
)

data class CpuCoreSample(val core: Int, val usagePercent: Double, val frequencyKhz: Long?)

data class TelemetrySnapshot(
    val capturedAt: Long,
    val cpuPercent: Double?,
    val cpuCores: List<CpuCoreSample>,
    val ramAvailableMb: Long,
    val ramTotalMb: Long,
    val storageAvailableMb: Long,
    val storageTotalMb: Long,
    val batteryPercent: Int?,
    val batteryTemperatureC: Double?,
    val batteryVoltageV: Double?,
    val batteryCurrentMa: Int?,
    val batteryHealth: String,
    val charging: Boolean,
    val thermalStatus: String,
    val rxBytes: Long?,
    val txBytes: Long?,
    val cpuFrequencyKhz: Long?,
    val gpuFrequencyKhz: Long?
)

data class GameSession(
    val id: Long,
    val packageName: String,
    val gameName: String,
    val startMs: Long,
    val endMs: Long?,
    val interrupted: Boolean
) {
    val durationMs: Long get() = ((endMs ?: System.currentTimeMillis()) - startMs).coerceAtLeast(0L)
}

data class UsageEventRecord(val packageName: String, val eventType: Int, val timeMs: Long)
