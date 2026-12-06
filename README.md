# Galaxy Watch apps built with Grok Bot

Four Wear OS apps I use every day on a Samsung Galaxy Watch. I am Kangde Li, a Year 2 student at the University of Birmingham Dubai. I designed the apps, tested them on my wrist, and built them with a team of Grok Bot coding agents.

None of these are on the Play Store. Each folder is a complete Gradle project that sideloads with Android Debug Bridge (ADB).

## Desk Piano (`desk-piano/`) · 桌面钢琴

Installed 9 November 2026.

Rest the watch on a desk and tap the table with your fingers. The accelerometer detects each tap and plays the next note of a song, so you can “play piano” without touching the screen.

**Features**
- Tap mode with a built-in calibration routine and adjustable sensitivity / debounce
- Free play on an on-screen keyboard
- 24 practice songs in four groups: easy, classical, Chinese folk, and a few film/pop transcriptions marked personal-use only
- Recording, playback, bezel volume, haptics, and a software piano synth

**Tech:** Kotlin, Jetpack Compose, Wear OS (minSdk 30). Tap detection was tuned against real accelerometer logs from the watch, with unit tests that replay those logs.

![Desk Piano home](screenshots/desk-piano-home.png)
![Desk Piano play](screenshots/desk-piano-play.png)

**Limitations.** Detection works best when the watch is still on a hard desk, not on your wrist mid-walk. The instrument is monophonic and not studio quality. A few song transcriptions (for example *Castle in the Sky* and *The Moon Represents My Heart*) are simple personal-practice arrangements of copyrighted themes and are labelled as such in the app.

## Tide Compass (`tide-compass/`) · 潮汐指南针

Installed 11 November 2026, for a crab-hunting trip around Abu Dhabi.

An offline tide companion for Mina Zayed (Port Zayed). It shows the current height, the next high and low, a day’s curve, spring/neap context, and a compass that can point back to a parking spot or a start point you save on the beach.

**Features**
- Embedded high/low predictions for 11 November–10 December 2026 (sourced from tide-forecast.com, datum MLLW)
- Cosine interpolation between published extremes, plus sunrise/sunset
- “Better for crabs” windows based on night-time low water — a hint, not a guarantee
- Magnetic compass with optional GPS waypoints (parking / start). Waypoints are stored only on the watch; none are hardcoded

**Tech:** Kotlin, Jetpack Compose, Wear OS. Fully offline after install.

![Tide Compass now](screenshots/tide-compass-now.png)
![Tide Compass compass](screenshots/tide-compass-compass.png)

**Limitations.** The table is for Mina Zayed only, and only for that one forecast window. Estuaries and other beaches can differ by time and height. This is not a navigation or safety instrument. Location permission is used only for the compass waypoints.

## Horse watch face (`hermes-face/`) · 爱马仕风格表盘

Installed 15 November 2026.

A round Wear OS watch face in the spirit of the Apple Watch Hermès horse dials: a flat orange horse, slim hands, and three colourways (classic black, orange radial, tricolor) that you can switch in the face settings.

**Features**
- Analog hands plus an always-on ambient version of the dial
- Customisable complication slots (date, battery, steps, alarms, and similar)
- A one-tap shortcut to the watch recorder

**Tech:** Watch Face Format XML (no Kotlin in this project), packaged as a Wear OS app (`com.kant.hermesface`, minSdk 33). Dial art was generated and then cleaned up for the 480×480 round display.

![Horse watch face](screenshots/hermes-face.png)

**Limitations.** This is an unofficial, personal fan-style face. It is not affiliated with, endorsed by, or associated with Hermès International or Apple. I made it for my own watch after watching a reference video of the official Apple Watch faces.

## Oman Tide (`oman-tide/`) · 阿曼潮汐

Installed 27 November 2026, for Shatti Al Qurum (Qurum Beach), Muscat.

A full-screen beach view that rises and falls with the predicted tide, plus a Wear OS tile (widget) you can add to the bezel tray so the state is visible without opening the app.

**Features**
- Offline Muscat predictions from 26 November–24 December 2026 (tide-forecast.com, station 23.62°N 58.60°E, datum MLLW)
- Illustrated low-to-high beach pair, with cartoon wildlife that appears as the water recedes
- Tide-state chip, tide ring, and an approximate “how far the water has dropped” figure
- Optional GPS pins for a parking space and a marked crab spot, with a simple return heading
- A matching tile with an “open app” button

**Tech:** Kotlin, Jetpack Compose, Wear OS Tiles / ProtoLayout. Beach frames and sprites were generated with Gemini and cropped into the app’s drawable resources.

![Oman Tide app](screenshots/oman-tide-app.png)
![Oman Tide tile](screenshots/oman-tide-tile.png)

**Limitations.** Times are Muscat station forecasts; Qurum itself may differ by a few minutes. The aerial view is an illustration, not satellite imagery of Qurum, and the “receded metres” figure is a calibrated estimate, not a survey. The embedded table covers only that November–December window. Crab “good windows” are tide-based hints. Parking pins are saved on device when you tap; they are not in this repository.

## How to build

You need JDK 17, Android SDK 35, and a Wear OS device or emulator (API 30+; the watch face needs API 33+). Android Studio Ladybug or newer works. Each subdirectory is its own Gradle project (Android Gradle Plugin 8.7.3, Gradle 8.11.1).

```bash
# example: Desk Piano debug APK
cd desk-piano
./gradlew :app:assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk

# likewise
# cd ../tide-compass && ./gradlew :app:assembleDebug
# cd ../oman-tide && ./gradlew :app:assembleDebug
# cd ../hermes-face && ./gradlew :app:assembleDebug
```

On Windows, use `gradlew.bat`. If you open a folder in Android Studio, let it use the wrapper already in the project.

To install on a Galaxy Watch over Wi-Fi:

1. On the watch, enable Developer options, ADB debugging, and Wireless debugging.
2. Pair and connect from your computer with `adb pair` / `adb connect` (the connect port is not the same as the pairing port).
3. `adb install -r path/to/app-debug.apk`.
4. For the watch face, install the APK and then choose it in the watch face picker. For Oman Tide, add the tile by turning the bezel to the end and tapping **+**.

Release builds in these projects are signed with the standard Android debug keystore so they can be sideloaded easily. That is a convenience for personal installs, not a production signing setup.

## How I build

I do not write these apps line by line in Android Studio. I describe what I want — often with a short video or a trip I have coming up — to Grok Bot, and a coding agent (my “program development assistant”) implements it in Kotlin on a shared Linux box. When the UI needs original artwork, a second agent uses Gemini to generate illustrations, and the first agent crops them into resources and wires up the UI. I install each build on my Galaxy Watch the same day, take photos, and send back notes (“too sensitive”, “add a tile”, “lock the screen rotation”). The agents iterate until it feels right on my wrist.

Desk Piano started from a Douyin clip of an Apple Watch desk-tap piano. Tide Compass was built the night before a trip to Abu Dhabi. The horse face came from a video of official Hermès Apple Watch faces. Oman Tide was built for a weekend in Muscat, including a bezel tile so I would not have to open an app with wet hands.

The interesting part for me is the workflow: several specialised bots hand work to each other, I stay the product owner, and a useful watch app ships in a day.

## License

Source code in this repository is released under the MIT License (see `LICENSE`). Tide times remain the work of their original publishers and are included only for offline personal use. Song transcriptions of copyrighted film and pop themes are for personal practice; do not treat them as official arrangements. The horse watch face is an unofficial homage, not a licensed Hermès or Apple product.
