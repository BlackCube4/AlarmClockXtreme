<!-- SPDX-License-Identifier: MIT -->
<!-- Copyright (c) 2026 BlackCube4 -->
# AlarmClockXtreme fork by BlackCube4

A fork of [AlarmClockXtreme](https://github.com/SysAdminDoc/AlarmClockXtreme) with a Home Assistant bed sensor and wake priorities.

> **Made with AI.** The changes in this fork were written by Claude (Anthropic) on my instructions,
> then tested by me on my own phone. Upstream is not affected by them.

## What is new

| Feature | Where |
|---|---|
| **Wake priority** per alarm: would be nice, should, must. One tap sets volume, snooze and dismiss steps. No stored priority = would be nice | Alarm editor, top of the overview page |
| **Bed watch** for must alarms: after dismiss, or when the alarm rang out, the app watches the bed for 30 min and rings again after 1 min back in bed | Automatic, needs Home Assistant |
| **Leave the bed** dismiss step: done once Home Assistant reports the bed empty for the set time (default 60 s). Lying down again restarts the count | Dismiss challenge or challenge chain |
| **Home Assistant settings**: URL (https only), long-lived token, bed sensor entity, seconds, connection test | Settings > Integrations |
| Webhooks carry the alarm's priority (`"priority": "must"`) | Settings > Integrations > Webhooks |
| **German translation** of the whole app (`values-de`), selectable in Settings > App language or Android's per-app language | Settings |
| **Clock widgets**: "Clock" (just the time, sized to the widget), "Clock and weather" (4x2) and "Clock in one row" (4x1), transparent, with time, date, weather, next alarm with time left, and time left until bedtime. Tap opens the app. All widgets have real preview images | Home screen widgets |
| **Stop timers with volume down** (off by default): while a timer rings, volume down stops it, screen on or off | Settings, General |
| **Headphones only** per alarm, for trains: plays only in the headphones (at least 40 % media volume). No headphones, or they disconnect while ringing: vibration only. The alarm list marks these alarms with a yellow headphones line, so the setting is not forgotten. Overrides the must speaker and the backup sound | Alarm editor, sound page |

The matching Home Assistant package (escalation while you stay in bed, wind-down reminder) lives outside this repo.

### Presets

| | Would be nice | Should | Must |
|---|---|---|---|
| Volume | 80 %, 1 min fade-in | 90 %, 1 min | 100 %, 30 s |
| Snooze | 3 times | 2 times | off |
| Dismiss | none | barcode if saved, else math | barcode if saved, else math, then leave the bed (if HA is set up) |
| Afterwards | nothing | nothing | bed watch (HA) or the "I'm awake" check (no HA), 1 min after dismiss or ring-out |
| Headphones | system routing | system routing | phone speaker forced, headphone keys do nothing |
| Turning it down while ringing | free | down to half the maximum | locked |

Home Assistant opens lights and blinds for every level and adds announcements for must (package outside this repo).

### Safety

- The bed step never locks you in: no answer from Home Assistant for 45 s, or a wrong token or entity, turns it into a math problem.
- An offline sensor never counts as an empty bed. In the bed watch it does not count as occupied either (no ringing in the kitchen when the ESP drops): after 2 min without an answer the upstream "I'm awake" prompt takes over, which rings again unless confirmed.
- Priority and Home Assistant settings live in their own DataStore, not in the alarm table, so the fork needs no Room migration. They are not part of backups or shared alarms.

## Build

```bash
JAVA_HOME=/usr/lib/jvm/java-21-openjdk bash ./gradlew assembleFdroidDebug
```

The APK lands in `app/build/outputs/apk/fdroid/debug/`. The debug build installs next to a release build (`.debug` suffix).

For the phone, use the release build. The debug build is far slower in the UI (tab switch: 90 % of frames in 23 to 57 ms
instead of 11 ms).

```bash
JAVA_HOME=/usr/lib/jvm/java-21-openjdk bash ./gradlew assembleFdroidRelease
```

It needs `keystore.properties` (absolute `storeFile` path, the app module resolves relative paths against `app/`) and the
key in `signing/` (CN=BlackCube4). Both are git-ignored and backed up via Nextcloud. Losing the key means no more updates,
only a reinstall.

## License

- Files from upstream: Apache-2.0 (`LICENSE`). Changed ones carry `Modified by BlackCube4`.
- New files: MIT (`LICENSE-MIT`), marked with `SPDX-License-Identifier: MIT`.
- `.githooks/pre-commit` adds both markers on commit. Enable it once per clone: `git config core.hooksPath .githooks`.

---

## Technical notes

- Upstream remote is `upstream`, tracking `upstream/main`. Merge upstream into `main`; conflicts stay small because most new code is in new files.
- Changed upstream files: `ChallengeGenerator.kt` (enum `BED_EXIT`, `Challenge.BedExitChallenge`), `Alarm.kt` (valid types),
  `AlarmFiringViewModel.kt` (`onBedExitConfirmed`, `onBedExitUnavailable`), `AlarmFiringScreen.kt` (view and three label maps),
  `AlarmEditSupport.kt` (labels), `AlarmEditViewModel.kt` (`wakePriority` state, load, save, `applyWakePriority`),
  `AlarmEditScreen.kt` (section), `SettingsScreen.kt` (section), `WebhookService.kt` (`priority` field),
  `WakeConfirmWorker.kt` (bed watch, `refire()`), `AlarmFiringActivity.kt` (volume keys), `AlarmService.kt` (volume guard, auto-silence schedules the must wake check; `forceBuiltInSpeakerForPriority`: a must alarm uses the existing "use phone speakers" path;
  headphones only: `headphonesOnlyRing`, `headphonesLost`, `beginHeadphonesOnlyRing`, noisy receiver),
  `AlarmAudioRouting.kt` (`headphonesOnly` parameter = `USAGE_MEDIA`, `headphoneOutput`),
  `ui/navigation/AppNavigation.kt` (tab switches: direction from the tab bar order instead of push/pop, shared-axis timing with
  fixed tweens so the old tab is gone before the new one shows; other pops fade out fully instead of lying over the screen
  below at 72 %), `gradle/verification-metadata.xml` (see below).
- Timer volume down: `TimerAlarmService` has no ringing screen, so it watches `VOLUME_CHANGED_ACTION` for a drop of
  `STREAM_ALARM` while the timer plays, puts the volume back and dismisses all ringing timers. Setting `timerVolumeDownDismiss`.
- Headphones only: the alarm list reads `AlarmExtrasStore.headphonesOnlyIds` and shows a warning line on those cards.
- Headphones only plays as `USAGE_MEDIA`, because Android duplicates `USAGE_ALARM` to the speaker while headphones are connected.
  On `ACTION_AUDIO_BECOMING_NOISY` the player gain goes to 0 (same path as the call mute), so there may be a split-second blip on
  the speaker before it mutes. Headphones that reconnect mid-ring stay muted until the next ring or snooze.
- Other UI changes: next-alarm notification can be switched off (`nextAlarmNotificationLeadMinutes = -1`, `NextAlarmNotifier`
  dismisses and returns); settings home has no "Preferences" heading and "Defaults" reads "General"; alarm list drag handle
  sits inside the card and starts on touch, the drag reorders a local `dragOrder` and saves once on release
  (`AlarmListViewModel.saveManualOrder`), the dragged card skips `animateItem`.
- Hardcoded texts: upstream wrote many UI texts straight into Kotlin. They now live in `values*/strings_bc4_i18n.xml`
  (`bc4i_` prefix). Where tests check the English text (backup warnings, AlarmPublicText, Guardian message, ringtone warning),
  the English stays in the code and the UI translates at display time (`BackupLabelText`, worker strings).
  Date formats go through `util/LocalizedDates` (best pattern for the locale). German typing, speed and reading phrases in
  `ChallengeGenerator` (`isGerman()`); Wordle and handwriting stay English. Calendar auto-alarm labels ("Before: …") stay
  English because existing alarms are matched by them.
- German: `res/values-de/strings.xml` (all upstream strings, informal "du") and `values-de/strings_blackcube4.xml`. `AppLanguageOption.GERMAN`,
  `locales_config.xml` and the settings label were extended. Strings upstream hardcodes in Kotlin (for example the dashboard's
  "Feels like") stay English. On upstream merges, new strings in `values/strings.xml` need a German entry too.
- Widget previews: PNGs in `drawable-nodpi` and `drawable-de-nodpi` (`bc4_widget_preview_*`), rendered once with Pillow. ColorOS shows
  `previewImage` and ignores `previewLayout`; upstream's next-alarm widget pointed at the app icon, so it got one too.
- Clock widgets: `widget/ClockWeatherWidgetReceiver.kt` holds both receivers and the shared `ClockWidgets` loader (plain RemoteViews, `TextClock` ticks without updates), layouts
  `bc4_widget_clock_weather.xml` and `bc4_widget_clock_compact.xml`, weather icons `bc4_ic_weather_*`. Weather comes from `WeatherRepository` with the location and unit the app last used
  (`lastKnownLatitude`, else the phone's last known location), cache first, network at most every 15 min. Redraws every
  minute through a non-waking RTC alarm (`ClockWidgets.ACTION_TICK`), every 30 min by the system and via `WidgetUpdater`.
  Countdown line: only the duration, the moon or alarm icon says what it counts to (the full sentence is the
  content description). Until bedtime (Bedtime reminder time if enabled, else next alarm minus sleep goal), then until the
  alarm. The one-row widget hides the big time below 230 dp width (`OPTION_APPWIDGET_MIN_WIDTH`, redrawn in
  `onAppWidgetOptionsChanged`).
- New code: `data/extras/AlarmExtrasStore.kt`, `ui/alarmedit/HeadphonesOnlySection.kt`, `integration/homeassistant/` (store, REST client, `BedExitTracker`), `ui/alarmedit/WakePriority*.kt`,
  `ui/alarmfiring/challenges/BedExitChallengeView.kt`, `ui/settings/HomeAssistantSection.kt`, `res/values/strings_blackcube4.xml`.
- Polling: `GET /api/states/<entity>` every 2 s, 5 s connect/read timeout, no redirects. `on` = occupied, `off` = empty, anything else = unknown.
- Bed watch: `WakeConfirmWorker` checks the priority first. Must + HA configured: polls every 5 s with `BedReturnTracker`
  (occupied 60 s without a break = ring again, unusable 120 s = fall through to the prompt). One run stays under 8 min
  (WorkManager limit 10 min) and appends the next with `KEY_BED_WATCH_UNTIL` until the 30 min window ends. Re-rings capped at 6
  (`BedReturnTracker.MAX_REFIRES`; upstream's prompt allows 3). The refire code moved into `refire()` unchanged.
- `AlarmService` auto-silence: a must alarm with wake check on schedules the wake confirmation as well, test runs included.
- Volume guard (`service/RingVolumeGuard.kt`): should and must rings get a guard on the ringing stream (`STREAM_ALARM`, or
  `STREAM_MUSIC` for headphones only). It reacts to the hidden `android.media.VOLUME_CHANGED_ACTION` broadcast and polls every
  1 s, so it also works with the screen off. Reference = the level the app set, or higher; must keeps it, should allows down
  to half the maximum. The app's own volume changes go through `setOwnAlarmStreamVolume`, and the guard stops before
  `stopAlarmPlayback` restores anything. `AlarmFiringActivity.onKeyDown` swallows the keys the guard would undo, so the volume
  slider does not jump. Upstream's "hardware button action" (snooze or dismiss on volume keys) still wins when set.
- Network in Doze: the watch needs the app exempt from battery optimization, else HA reads fail and the prompt takes over.
- `BedExitChallenge.instanceId` keeps two bed steps in one chain from comparing equal, so the polling effect restarts per step.
- Dependency verification: upstream's metadata lacked `guava-parent:33.7.2-android`, `kotlinx-coroutines-bom:1.10.2` and the
  Linux `aapt2` jar (upstream builds on Windows). Each was checked against the SHA-1 that Maven Central or Google Maven publishes.
- Tests: `BedExitTrackerTest`, `BedReturnTrackerTest`, `RingVolumeGuardTest`, `WakePriorityPresetsTest` (also covers the webhook payload).
- On a German system `AlarmServiceControllerTest.postDismissControllerBuildsAnnouncementAndBriefingPayload` fails
  (expects "Thursday, July", gets "Donnerstag, Juli"). Upstream test, unrelated to the fork. It passes with
  `JAVA_TOOL_OPTIONS="-Duser.language=en -Duser.country=US"`. All other unit tests pass (1036 in total with the fork's).
