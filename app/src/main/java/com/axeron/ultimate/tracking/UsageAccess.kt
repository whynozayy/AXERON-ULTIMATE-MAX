package com.axeron.ultimate.tracking

import android.app.AppOpsManager
import android.content.Context
import android.os.Process
import android.provider.Settings

object UsageAccess {
    fun isGranted(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        return runCatching {
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
        }.getOrDefault(false)
    }

    fun settingsIntent() = android.content.Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
}
