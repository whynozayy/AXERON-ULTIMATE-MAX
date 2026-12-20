import com.axeron.ultimate.data.GameCatalog
import com.axeron.ultimate.data.GameTarget
import com.axeron.ultimate.tracking.TrackerState
import com.axeron.ultimate.tracking.UsageEventReducer
import com.axeron.ultimate.tracking.PackageIdPolicy

fun main() {
    val resumed = 1
    val paused = 2
    var assertions = 0
    fun checkThat(condition: Boolean, message: String) {
        check(condition) { message }
        assertions++
    }

    checkThat(GameCatalog.byPackage("com.roblox.client")?.label == "Roblox", "Roblox package mapping")
    checkThat(GameCatalog.byPackage("com.mobile.legends")?.label == "Mobile Legends", "MLBB package mapping")
    checkThat(GameCatalog.byPackage("com.unknown.game") == null, "Unknown package must not be tracked")
    checkThat(PackageIdPolicy.isValid("com.example.game"), "Valid custom package ID")
    checkThat(!PackageIdPolicy.isValid("not a package"), "Invalid custom package ID")
    checkThat(!PackageIdPolicy.isValid("com..broken"), "Malformed custom package ID")

    val (startedState, startAction) = UsageEventReducer.reduce(TrackerState(), "com.roblox.client", resumed, resumed, paused, 1000L)
    checkThat(startAction.startPackage == "com.roblox.client", "Foreground Roblox must start a session")
    checkThat(startAction.startAt == 1000L, "Start timestamp must be preserved")
    val active = TrackerState(startedState.activePackage, 7L)
    val (_, duplicate) = UsageEventReducer.reduce(active, "com.roblox.client", resumed, resumed, paused, 2000L)
    checkThat(duplicate.startPackage == null && duplicate.finishSessionId == null, "Duplicate resume must not duplicate a session")

    val (closedState, closeAction) = UsageEventReducer.reduce(active, "com.android.launcher", resumed, resumed, paused, 5000L)
    checkThat(closedState.activePackage == null, "Leaving the game must clear active package")
    checkThat(closeAction.finishSessionId == 7L && closeAction.finishAt == 5000L, "Leaving the game must close the stored session")

    val (_, pauseAction) = UsageEventReducer.reduce(active, "com.roblox.client", paused, resumed, paused, 6000L)
    checkThat(pauseAction.finishSessionId == 7L, "Game pause must close the session")
    val (unchanged, ignored) = UsageEventReducer.reduce(active, "com.android.systemui", paused, resumed, paused, 7000L)
    checkThat(unchanged == active && ignored.finishSessionId == null, "Unrelated pause must be ignored")

    val customTarget = GameTarget("custom_demo", "Custom · Demo", listOf("com.example.game"))
    val customResult = UsageEventReducer.reduce(TrackerState(), "com.example.game", resumed, resumed, paused, 8000L, GameCatalog.targets + customTarget)
    checkThat(customResult.second.startPackage == "com.example.game", "User-added package must be trackable")

    println("PASS: $assertions pure logic assertions")
}
