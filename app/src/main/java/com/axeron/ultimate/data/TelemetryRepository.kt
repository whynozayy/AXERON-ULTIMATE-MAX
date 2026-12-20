package com.axeron.ultimate.data

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.net.TrafficStats
import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

class TelemetryRepository(private val context: Context) {
    suspend fun capture(): TelemetrySnapshot = withContext(Dispatchers.IO) {
        val cpu = sampleCpu()
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo().also(am::getMemoryInfo)
        val stat = StatFs(Environment.getDataDirectory().absolutePath)
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val batteryPercent = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)?.takeIf { it >= 0 }
        val temp = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)?.takeIf { it >= 0 }?.div(10.0)
        val voltage = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)?.takeIf { it > 0 }?.div(1000.0)
        val health = batteryIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN) ?: BatteryManager.BATTERY_HEALTH_UNKNOWN
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        TelemetrySnapshot(
            capturedAt = System.currentTimeMillis(),
            cpuPercent = cpu.first,
            cpuCores = cpu.second,
            ramAvailableMb = memory.availMem / 1024 / 1024,
            ramTotalMb = memory.totalMem / 1024 / 1024,
            storageAvailableMb = stat.availableBytes / 1024 / 1024,
            storageTotalMb = stat.totalBytes / 1024 / 1024,
            batteryPercent = batteryPercent,
            batteryTemperatureC = temp,
            batteryVoltageV = voltage,
            batteryCurrentMa = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW).takeIf { it != Int.MIN_VALUE }?.div(1000),
            batteryHealth = healthLabel(health),
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
            thermalStatus = if (Build.VERSION.SDK_INT >= 29) thermalLabel(power.currentThermalStatus) else "Not exposed",
            rxBytes = TrafficStats.getTotalRxBytes().takeIf { it >= 0 },
            txBytes = TrafficStats.getTotalTxBytes().takeIf { it >= 0 },
            cpuFrequencyKhz = readLong("/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq"),
            gpuFrequencyKhz = readLong("/sys/class/devfreq/*/cur_freq")
        )
    }

    private suspend fun sampleCpu(): Pair<Double?, List<CpuCoreSample>> {
        val before = readCpuCounters() ?: return null to emptyList()
        delay(300)
        val after = readCpuCounters() ?: return null to emptyList()
        val cores = after.filterKeys { it.startsWith("cpu") && it != "cpu" }.mapNotNull { (name, values) ->
            val old = before[name] ?: return@mapNotNull null
            val usage = computeUsage(old, values) ?: return@mapNotNull null
            val core = name.removePrefix("cpu").toIntOrNull() ?: return@mapNotNull null
            CpuCoreSample(core, usage, readLong("/sys/devices/system/cpu/$name/cpufreq/scaling_cur_freq"))
        }.sortedBy { it.core }
        val aggregate = after["cpu"]?.let { now -> before["cpu"]?.let { old -> computeUsage(old, now) } }
        return aggregate to cores
    }

    private fun readCpuCounters(): Map<String, List<Long>>? = runCatching {
        File("/proc/stat").readLines().mapNotNull { line ->
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.firstOrNull()?.matches(Regex("cpu\\d*")) != true) null
            else parts.first() to parts.drop(1).mapNotNull(String::toLongOrNull)
        }.toMap().takeIf { it.isNotEmpty() }
    }.getOrNull()

    private fun computeUsage(before: List<Long>, after: List<Long>): Double? {
        val count = minOf(before.size, after.size)
        if (count < 4) return null
        val delta = (0 until count).map { (after[it] - before[it]).coerceAtLeast(0L) }
        val total = delta.sum()
        val idle = delta[3] + (delta.getOrNull(4) ?: 0L)
        if (total <= 0) return null
        return ((total - idle).toDouble() * 100.0 / total).coerceIn(0.0, 100.0)
    }

    private fun readLong(path: String): Long? {
        if ('*' in path) {
            val base = File("/sys/class/devfreq")
            return base.listFiles()?.firstNotNullOfOrNull { File(it, "cur_freq").readTextOrNull()?.trim()?.toLongOrNull() }
        }
        return File(path).readTextOrNull()?.trim()?.toLongOrNull()
    }

    private fun File.readTextOrNull(): String? = runCatching { readText() }.getOrNull()

    private fun healthLabel(value: Int): String = when (value) {
        BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
        BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
        BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
        BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"
        BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Failure reported"
        BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
        else -> "Unknown"
    }

    private fun thermalLabel(value: Int): String = when (value) {
        PowerManager.THERMAL_STATUS_NONE -> "Normal"
        PowerManager.THERMAL_STATUS_LIGHT -> "Light"
        PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
        PowerManager.THERMAL_STATUS_SEVERE -> "Severe"
        PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
        PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
        PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown"
        else -> "Unknown"
    }
}
