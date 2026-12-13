# Build log: SG Radio (Android, Kotlin + Jetpack Compose + Media3)

Stack: single-activity Compose app, Media3 ExoPlayer in a MediaSessionService, Radio Browser public directory for stations, SharedPreferences for favourites/recents/alarm. No backend, no account, no ad or analytics SDKs.

| ID | date | status | missing | notes |
| --- | --- | --- | --- | --- |
| S01 Stations | 2026-12-13 | done | network grouping | skeleton loading, offline error state, pull to refresh, on-device cache |
| S02 Search | 2026-12-13 | done | | name/genre/frequency match ("933" finds 93.3), worldwide search fallback |
| S03 Full player | 2026-12-13 | done | cast button | bottom sheet; favourite, share, now-playing title |
| S04 Favourites | 2026-12-13 | done | reorder | empty state |
| S05 Recent | 2026-12-13 | done | | clear button, empty state |
| S06 Sleep timer | 2026-12-13 | done | | lives in the service so it works with the app closed; 30 s fade |
| S07 Alarm | 2026-12-13 | done | snooze | harder than it looked: needs exact-alarm permission, foreground start from the alarm, fallback tone when the stream is down, re-arm after reboot |
| S08 Settings | 2026-12-13 | done | | theme, alarm, about |
| S09 Genres | 2026-12-13 | partial | curated genres | chips are the top tags from the directory, so quality depends on its tagging |

Not verified on a device: this workspace has no Android SDK, so the project was syntax-checked but not compiled. First build happens in Android Studio or the GitHub workflow.
No clone screenshots yet (replica/clone-screens/), for the same reason.
