package com.axeron.ultimate.tracking

import android.content.Context
import com.axeron.ultimate.data.GameCatalog
import com.axeron.ultimate.data.GameTarget

object TrackingConfig {
    private const val PREFS = "axeron_tracking_config"
    private const val KEY_CUSTOM_PACKAGES = "custom_packages"

    fun targets(context: Context): List<GameTarget> {
        val custom = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_CUSTOM_PACKAGES, emptySet()).orEmpty()
        val builtInPackages = GameCatalog.targets.flatMap { it.packageNames }.toSet()
        val customTargets = custom.filter { it !in builtInPackages }.sorted().map { packageName ->
            GameTarget(
                id = "custom_${packageName.hashCode()}",
                label = "Custom · ${packageName.substringAfterLast('.')}",
                packageNames = listOf(packageName)
            )
        }
        return GameCatalog.targets + customTargets
    }

    fun addPackage(context: Context, rawPackageName: String): Result<String> {
        val packageName = rawPackageName.trim()
        if (!PackageIdPolicy.isValid(packageName)) return Result.failure(IllegalArgumentException("Package name format is invalid."))
        if (GameCatalog.targets.any { packageName in it.packageNames }) return Result.failure(IllegalArgumentException("This game is already included."))
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = prefs.getStringSet(KEY_CUSTOM_PACKAGES, emptySet()).orEmpty().toMutableSet()
        if (packageName in current) return Result.failure(IllegalArgumentException("This package is already in your tracker list."))
        if (current.size >= 20) return Result.failure(IllegalStateException("Maximum 20 custom packages."))
        current += packageName
        prefs.edit().putStringSet(KEY_CUSTOM_PACKAGES, current).apply()
        return Result.success(packageName)
    }

    fun removePackage(context: Context, packageName: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = prefs.getStringSet(KEY_CUSTOM_PACKAGES, emptySet()).orEmpty().toMutableSet()
        current.remove(packageName)
        prefs.edit().putStringSet(KEY_CUSTOM_PACKAGES, current).apply()
    }
}
