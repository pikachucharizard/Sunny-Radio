# Sunny Radio

An ad-free Android app for Singapore and Malaysia radio, with MUIS prayer times and a radio prayer time alarm. Written from scratch for personal use.

- Singapore and Malaysia stations from the Radio Browser directory, with genre chips and search (by name, genre or frequency)
- Keeps playing in the background, with lock-screen, notification and Bluetooth controls
- Favourites and recently played, stored only on the phone
- Shows the current song title when the station sends it
- Sleep timer with a fade-out
- Prayer tab: today's MUIS prayer times (Subuh, Zuhur, Asar, Maghrib, Isyak)
- Radio prayer time alarm for each prayer: plays Warna 94.2, can ring 30 seconds early, turns itself off after 3 minutes, repeats on the days you pick
- Light, dark or system theme
- No ads, no analytics, no account

## Get the APK

### Option A: Android Studio (simplest)
1. Unzip, then in Android Studio choose **File > Open** and pick the `SGRadio` folder.
2. Let Gradle sync (the first time takes a few minutes).
3. Plug in your phone with USB debugging on, then press **Run**.
   Or use **Build > Build App Bundle(s) / APK(s) > Build APK(s)** and copy the APK to your phone.

### Option B: GitHub, no Android Studio needed
1. Create a private GitHub repo and push this folder to it.
2. The **Build APK** workflow runs on its own. Open **Actions > latest run > Artifacts** and download `SunnyRadio-apk`.
3. Copy the APK to your phone and open it. Android will ask you to allow installs from that source.

## Notes
- Needs Android 8.0 or newer.
- On first launch, allow notifications so the playback controls show up.
- The alarm uses Android's alarm-clock API. If Android asks, allow "Alarms & reminders" for SG Radio.
- Streams come from each broadcaster. If one stops working, pull down on the Stations tab to refresh the list.
- `replica/` holds the planning notes (recon map, feature matrix, build log). The app doesn't use it.
