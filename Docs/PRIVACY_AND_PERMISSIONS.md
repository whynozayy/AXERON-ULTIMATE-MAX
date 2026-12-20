# Privacy and Permissions

AXERON ULTIMATE is local-first. The Android manifest intentionally does not declare the Internet permission.

| Permission / access | Purpose | User control |
|---|---|---|
| Usage Access (`PACKAGE_USAGE_STATS`) | Read foreground/background usage events for the selected game package IDs | Granted manually in Android Special App Access settings; revocable at any time |
| Foreground service | Keep game tracking alive after the AXERON activity leaves the screen | User starts/stops tracking; persistent notification is shown |
| Special-use foreground service (Android 14+) | Declare the user-visible local game-session tracker | Platform and distribution-policy restrictions apply |
| Notifications (Android 13+) | Show the tracking notification | Runtime permission; can be changed in Settings |

AXERON does not inspect game memory, alter game files, inject code, bypass anti-cheat, change CPU/GPU clocks, or upload analytics.

Session history is stored in app-private SQLite. JSON/CSV export is initiated by the user through Android's document picker. Importing an AxManager snapshot is also a user-selected local file operation.
