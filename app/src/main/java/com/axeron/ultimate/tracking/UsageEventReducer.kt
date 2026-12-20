package com.axeron.ultimate.tracking

import com.axeron.ultimate.data.GameCatalog

data class TrackerState(val activePackage: String? = null, val activeSessionId: Long? = null)
data class TrackerAction(val startPackage: String? = null, val startLabel: String? = null, val startAt: Long? = null, val finishSessionId: Long? = null, val finishAt: Long? = null)

/** Pure event reducer so foreground/background transitions can be unit-tested without Android services. */
object UsageEventReducer {
    fun reduce(
        state: TrackerState,
        packageName: String,
        eventType: Int,
        resumedType: Int,
        pausedType: Int,
        timeMs: Long,
        targets: List<com.axeron.ultimate.data.GameTarget> = GameCatalog.targets
    ): Pair<TrackerState, TrackerAction> {
        val target = targets.firstOrNull { packageName in it.packageNames }
        return when {
            eventType == resumedType && target != null -> {
                if (state.activePackage == packageName && state.activeSessionId != null) state to TrackerAction()
                else TrackerState(packageName, null) to TrackerAction(
                    startPackage = packageName,
                    startLabel = target.label,
                    startAt = timeMs,
                    finishSessionId = state.activeSessionId,
                    finishAt = if (state.activeSessionId != null) timeMs else null
                )
            }
            eventType == resumedType && target == null && state.activeSessionId != null ->
                TrackerState() to TrackerAction(finishSessionId = state.activeSessionId, finishAt = timeMs)
            eventType == pausedType && packageName == state.activePackage && state.activeSessionId != null ->
                TrackerState() to TrackerAction(finishSessionId = state.activeSessionId, finishAt = timeMs)
            else -> state to TrackerAction()
        }
    }
}
