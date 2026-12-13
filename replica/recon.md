# Recon map: Radio Singapore - online radio (Android, com.appmind.radios.sg)

Scope: the core listening loop: browse, search and play live Singapore stations, favourites, recents, sleep timer, alarm and theme. Ads, ad SDKs, tracking and the paid "remove ads" upsell are left out on purpose.
For: the user's own ad-free use (assumed; rebrand only if it will be published)
Date: 2026-12-13
Proposed platform for the clone: installable PWA (works on Android, iPhone and desktop, background audio through the Media Session API). Kotlin native is the alternative if a true Android alarm is required.

## Sources

| # | source | URL | notes |
| --- | --- | --- | --- |
| 1 | Google Play listing | https://play.google.com/store/apps/details?id=com.appmind.radios.sg | features, station list, ads, data-safety section, review themes |
| 2 | AppGoblin listing mirror | https://appgoblin.info/apps/com.appmind.radios.sg | description, installs, ratings |
| 3 | BlueStacks page | https://www.bluestacks.com/campaign/com.appmind.radios.sg/en | description restated |
| 4 | Same developer's iOS app (Radio Singapore FM Live Online) | https://apps.apple.com/app/id6502572248 | adds genre sorting, station playlists, history |
| 5 | Radio Browser public API (station data source for the clone) | https://api.radio-browser.info | open community directory of stream URLs; replaces the original's station database |

Not used: the APK, its network calls, its station database, its images. Screens are inferred from the listing and from how this app family usually looks. Before the build, screenshot S01–S08 from the user's own installed copy into screens/ to check the layout.

## Core loop

Open the app, tap a Singapore station and it plays straight away, then keeps playing in the background.

## Screens

| ID | screen | route / how to reach | purpose | key components | states seen |
| --- | --- | --- | --- | --- | --- |
| S01 | Home / Stations | app launch | grid or list of all SG stations, grouped by network or genre | top bar, search icon, station tile, mini-player, bottom nav | loading, filled, offline/error |
| S02 | Search | search icon on S01 | find a station by name, frequency or genre | search field, results list | empty query, results, no results |
| S03 | Full player | tap mini-player or station | now playing, play/pause, favourite, share, cast, sleep timer | artwork, station name, now-playing title, controls | buffering, playing, paused, stream offline |
| S04 | Favourites | bottom nav | saved stations | station list, reorder/remove | empty, filled |
| S05 | Recents / history | bottom nav or player | recently played | station list | empty, filled |
| S06 | Sleep timer sheet | player menu | stop playback after N minutes | preset chips, custom picker, countdown | off, running |
| S07 | Alarm | settings or menu | wake up to a station | time picker, days, station picker, toggle | none, set, ringing |
| S08 | Settings | menu | theme (light/dark/system), about, audio quality | toggle rows | default |
| S09 | Genre / category list | home tab or filter | stations by genre (news, music, Chinese, Malay, Tamil, religious) | chips, list | filled |
| — | Ad interstitials, banners, upsell paywall | throughout | ads | — | **dropped from the clone** |

## Flows

```
F01 Play a station
    S01 -> tap tile -> plays (mini-player) 
    happy path clicks: 1
    edge: stream offline, slow network buffering, switching station mid-buffer, audio-focus loss (call)

F02 Find a station by name
    S01 -> S02 -> type -> tap result
    happy path clicks: 3
    edge: no results, Chinese/Malay/Tamil names, frequency search ("933")

F03 Favourite a station
    S03 -> heart -> appears in S04
    happy path clicks: 1
    edge: unfavourite, empty favourites state

F04 Fall asleep with a timer
    S03 -> S06 -> pick 30 min -> fades/stops
    happy path clicks: 2
    edge: cancel timer, timer running when station changed

F05 Wake to a station
    S08/S07 -> set time + station -> save -> rings at time
    happy path clicks: 4
    edge: phone locked, no network at alarm time (fallback tone), PWA closed (browser limitation)

F06 Listen in background / lock screen
    play -> leave app -> lock-screen controls
    edge: Bluetooth controls, headphone unplug pauses

F07 Cast / share
    S03 -> cast icon or share
    edge: no cast device found
```

## Components

| component | variants | states | used on |
| --- | --- | --- | --- |
| Station tile | grid, list row | default, playing (equaliser badge), favourited, offline | S01, S02, S04, S05, S09 |
| Mini-player | — | hidden, buffering, playing, paused, error | all except S03 |
| Player controls | play/pause, fav, share, cast, timer | default, active, disabled | S03 |
| Bottom nav | 3–4 tabs | active, inactive | S01, S04, S05, S08 |
| Search field | — | empty, typing, clear | S02 |
| Bottom sheet | timer, options | open, closed | S03, S06 |
| Time picker | — | — | S06, S07 |
| Toggle row | — | on, off | S07, S08 |
| Chips | genre, timer presets | selected, unselected | S06, S09 |
| Toast/snackbar | info, error | — | stream offline, added to favourites |
| Empty state | favourites, recents, no results | — | S02, S04, S05 |

## Inferred data model

```
Station   id, name, stream_url, logo_url, frequency, network (Mediacorp | SPH | So Drama! | independent | international),
          genres[], language, country, homepage, is_online
          evidence: listing station list, genre sorting on the iOS sibling
          confidence: high (fields map onto Radio Browser's station record)

Favourite station_id, position, added_at          (stored on device)
          evidence: one-tap favourites, S04         confidence: high

RecentPlay station_id, played_at                  (on device, capped ~30)
          evidence: history feature on iOS sibling  confidence: high

Alarm     id, time, days[], station_id, enabled, volume_ramp
          evidence: wake-up alarm feature           confidence: medium

Settings  theme, sleep_timer_default, quality      confidence: medium

NowPlaying station_id, title (ICY metadata), started_at   transient
          evidence: song-identification feature    confidence: guess
```

Relationships: Station 1-n Favourite, Station 1-n RecentPlay, Station 1-n Alarm. No user accounts needed; everything is local.

## Feature matrix

See `features.csv`. Must: 9, should: 7, could: 5, skip: 5.

## Out of scope (cannot or should not be cloned)

- Ads, ad SDKs, location and device-ID sharing with third parties, the paid ad-free upgrade: the whole point is to drop them.
- The developer's station database, logos and artwork: stream URLs come from the public Radio Browser directory instead, and the user's clone shows station logos only as Radio Browser provides them.
- The stations' broadcasts themselves belong to Mediacorp, SPH Media and the others. The clone only links to their public streams, so it is fine for personal listening. Publishing it as an app would need a check of each broadcaster's streaming terms.
- Podcasts and following shows (separate content catalogue).
- Song identification (needs a licensed service such as ACRCloud or Shazam).

## Size

Screens 9, flows 7, entities 5. Hard parts: (1) reliable background playback and lock-screen controls on Android/iOS as a PWA, (2) a working wake-up alarm, which a PWA cannot fire with the app closed (true alarm needs native Android), (3) stream URLs that change or die, plus HLS vs MP3/AAC formats (hls.js). Size: S (a weekend) for the PWA without native alarm; M with a native Android build.
