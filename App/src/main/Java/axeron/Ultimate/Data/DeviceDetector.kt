package com.axeron.ultimate.data

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import java.io.File

object DeviceDetector {
    fun detect(context: Context): DeviceProfile {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo().also(am::getMemoryInfo)
        val coreCount = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val capabilities = buildList {
            if (File("/proc/stat").canRead()) add("CPU telemetry")
            if (File("/proc/meminfo").canRead()) add("Memory telemetry")
            if (findReadable("/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq", "/sys/devices/system/cpu/cpufreq/policy0/scaling_cur_freq") != null) add("CPU frequency")
            val devfreqGpu = File("/sys/class/devfreq").listFiles()?.any { File(it, "cur_freq").canRead() } == true
            if (devfreqGpu || File("/sys/class/kgsl/kgsl-3d0/gpuclk").canRead()) add("GPU devfreq (read-only)")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) add("Android thermal status API")
            if (File("/proc/net/dev").canRead()) add("Network counters")
        }
        val coreSupported = File("/proc/stat").canRead() && File("/proc/meminfo").canRead() && memory.totalMem > 0
        val compatibility = when {
            !coreSupported -> "LIMITED"
            capabilities.size >= 4 -> "EXTENDED"
            else -> "CORE"
        }
        return DeviceProfile(
            manufacturer = Build.MANUFACTURER.orUnknown(),
            brand = Build.BRAND.orUnknown(),
            model = Build.MODEL.orUnknown(),
            device = Build.DEVICE.orUnknown(),
            androidRelease = Build.VERSION.RELEASE.orUnknown(),
            sdkInt = Build.VERSION.SDK_INT,
            securityPatch = Build.VERSION.SECURITY_PATCH.orUnknown(),
            socManufacturer = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MANUFACTURER.orUnknown() else "Not exposed",
            socModel = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL.orUnknown() else "Not exposed",
            board = Build.BOARD.orUnknown(),
            primaryAbi = Build.SUPPORTED_ABIS.firstOrNull().orUnknown(),
            supportedAbis = Build.SUPPORTED_ABIS.toList(),
            kernel = System.getProperty("os.version").orUnknown(),
            cpuCores = coreCount,
            totalRamMb = memory.totalMem / 1024 / 1024,
            rootAvailable = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su").any { File(it).exists() },
            compatibility = compatibility,
            capabilities = capabilities
        )
    }

    private fun findReadable(vararg paths: String): String? = paths.firstOrNull { File(it).canRead() }
    private fun String?.orUnknown(): String = this?.takeIf { it.isNotBlank() } ?: "Unknown"
}
