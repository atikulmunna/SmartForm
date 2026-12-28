<p align="center">
  <img src="marketing/readme/banner.webp" alt="SmartForm: every rep, counted and coached" width="100%">
</p>

<p align="center">
  <a href="https://github.com/atikulmunna/SmartForm/releases/latest/download/SmartForm-arm64-v8a.apk"><img src="https://img.shields.io/badge/Download-APK-C6FF3D?style=for-the-badge&logo=android&logoColor=black" alt="Download the APK"></a>
  <a href="https://smartform.en.uptodown.com/android"><img src="https://img.shields.io/badge/Get%20it%20on-Uptodown-00A6FF?style=for-the-badge" alt="Get it on Uptodown"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0 or newer">
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin and Jetpack Compose">
</p>

SmartForm turns your phone's front camera into a workout coach. It follows your body while you do **curls, squats and push-ups**, counts each rep, scores its depth and tempo, and tells you in a few words what to fix. You start and pause with a hand gesture, so you never have to walk back to the phone. The camera picture is analysed on the device and never leaves it.

<details>
<summary><h2>Screenshots</h2></summary>

| Pinch to start | Counts and scores | Tells you what to fix | Sums it up |
|:---:|:---:|:---:|:---:|
| <img src="marketing/readme/1-pinch-to-start.webp" alt="Holding a pinch starts a set" width="200"> | <img src="marketing/readme/2-squat.webp" alt="Twelve squats counted, the last one perfect" width="200"> | <img src="marketing/readme/3-go-lower.webp" alt="A shallow squat gets the tip Go lower" width="200"> | <img src="marketing/readme/7-summary.webp" alt="Summary with one bar per rep and one piece of advice" width="200"> |

| Curls | Push-ups | First-time guide |
|:---:|:---:|:---:|
| <img src="marketing/readme/4-curl.webp" alt="Curls with both arms tracked" width="200"> | <img src="marketing/readme/5-push-up.webp" alt="Push-ups seen from the side" width="200"> | <img src="marketing/readme/6-guide.webp" alt="Guide card showing how to squat" width="200"> |

<sub>The person is a 3D model. The tracking, counts, scores and tips are the app's own output for those pictures.</sub>

</details>

## Features

- **Rep counting that follows your movement.** Works from the front, at an angle or side-on, with a slightly tilted phone, and the same way on slow phones. Alternating curls count for each arm.
- **A score for every rep.** Depth is measured against a target, tempo against the clock. Shallow and rushed reps are marked, and reps done mostly out of position don't count.
- **One number, one cue.** During a set you see yourself, the count and a short tip such as "Go lower" or "Slow down", in type made to be read from a distance.
- **Hands-free.** Pinch to start and pause, show an open palm to switch exercise. Every gesture also has a button.
- **An animated guide.** The first time you open an exercise, a short loop shows how it's done. Gestures can be practised right on the card.
- **Fits your range of motion.** One tap, then a countdown and two poses calibrate an exercise to you.
- **A summary at a glance.** One bar per rep and one piece of advice for the next set. The score and time under tension are a tap away.
- **Stays up to date.** When there is a new version, the app shows what changed, downloads it and hands it to Android to install.
- **Your choice.** Body lines, sounds and update checks can be switched off.

<p align="center">
  <img src="marketing/readme/guide-squat.webp" alt="Animation of a squat" width="30%">
  <img src="marketing/readme/guide-curl.webp" alt="Animation of a curl" width="30%">
  <img src="marketing/readme/guide-pushup.webp" alt="Animation of a push-up" width="30%">
</p>

## Download

Get the APK from the [latest release](https://github.com/atikulmunna/SmartForm/releases/latest) or from [Uptodown](https://smartform.en.uptodown.com/android). Android 8.0 or newer is required.

| File | For | Size |
|---|---|---|
| [**SmartForm-arm64-v8a.apk**](https://github.com/atikulmunna/SmartForm/releases/latest/download/SmartForm-arm64-v8a.apk) | Nearly every phone since 2017 (recommended) | 49 MB |
| [SmartForm-armeabi-v7a.apk](https://github.com/atikulmunna/SmartForm/releases/latest/download/SmartForm-armeabi-v7a.apk) | Older 32-bit phones | 40 MB |
| [SmartForm-universal.apk](https://github.com/atikulmunna/SmartForm/releases/latest/download/SmartForm-universal.apk) | Any phone, if you're not sure | 138 MB |

## Getting started

1. Lean the phone against something and step back until your whole body is in the picture.
2. Choose an exercise. For push-ups, place the phone beside you so it sees you side-on.
3. Hold a pinch to start. The ring shows how long to hold.
4. Train. Hold a pinch again to pause, then tap **Finish** for the summary.

| Gesture | What it does | Button |
|---|---|---|
| Pinch and hold | Starts and pauses a set | Start, Pause, Resume |
| Open palm and hold | Switches exercise, until you have reps to lose | Curl, Squat, Push-up |

## Privacy

- Body and hand tracking run on the phone. No picture or video is stored or uploaded.
- There is no account, and SmartForm has no server. Your calibration is saved on the phone, and Android may include it in your own device backup.
- The camera is the only permission you're asked for. Installing an update from within the app also needs your OK, once.
- Once a day the app asks GitHub whether there is a new version. Nothing about you or your phone goes with it, apart from the internet address that every download shows. You can switch it off under **Options**.
- If the app crashes, it offers you a short report on the next start. It is only sent if you share it.
- Google's ML Kit library sends Google diagnostics about itself, such as the phone model, app version and detection speed. Camera pictures aren't part of it. [Google lists the details here.](https://developers.google.com/ml-kit/android-data-disclosure)

## How it works

```mermaid
flowchart LR
    camera["CameraX<br>front camera"] --> pose["ML Kit<br>body pose"]
    camera --> hands["MediaPipe<br>hand landmarks"]
    pose --> engine["SessionEngine<br>form, reps, scores"]
    hands --> gestures["Gestures<br>pinch, open palm"]
    engine --> vm["SessionViewModel"]
    gestures --> vm
    vm --> ui["Jetpack Compose UI"]
```

- **Two models, one camera.** Pose and hand tracking run on separate threads, and each always takes the newest picture, so a slow model never builds up a queue. If hand tracking can't run on a phone, everything else still works.
- **Form is judged over the whole rep.** One bad frame can't lose a rep, and one good frame can't save it.
- **Time, not frames.** Smoothing and confirmation use elapsed time, so counting is the same at 8 or 30 pictures per second.
- **Testable core.** Counting, scoring, form checks, calibration, gestures and coaching run and are tested without a phone. The tests put simulated bodies through complete sets, seen from the front, from the side and by a tilted phone.

<details>
<summary><b>Project structure</b></summary>

```text
app/src/main/java/com/app/smartform/
├── MainActivity.kt      permission flow and entry point
├── calibration/         guided capture, checks, storage
├── camera/              CameraX setup and recovery, one stream for both models
├── crash/               a report to share after a crash
├── exercise/            everything about each exercise, in one place
├── gesture/             pinch and open palm, hold to confirm
├── guide/               first-time guide: content, timing, what was seen
├── hand/                MediaPipe hand landmarks
├── pose/                ML Kit pose, joint angles, form check, body lines
├── record/              records sets for the tests, development builds only
├── reps/                rep counter, scoring, thresholds
├── session/             engine, totals, view model
├── settings/            what can be switched on and off
├── update/              looks for new versions and downloads them
└── ui/
    ├── workout/         camera screen, cues, guide card
    ├── summary/         rep bars, advice, details
    ├── launch/          the logo, and how it draws itself
    └── theme/           colours and type
```

</details>

## Build from source

You need JDK 17 or newer and the Android SDK (platform 35). A real phone is best: an emulator's camera has nobody in it.

```bash
git clone https://github.com/atikulmunna/SmartForm.git
cd SmartForm
./gradlew :app:installDebug          # build and install "SmartForm Dev" next to the real app
./gradlew :app:testDebugUnitTest     # run the unit tests
```

<details>
<summary><b>Signed release builds</b></summary>

Create `keystore.properties` in the project root. Git ignores it.

```properties
storeFile=/path/to/your.keystore
storePassword=********
keyAlias=********
keyPassword=********
```

Then run `./gradlew :app:assembleRelease`. It builds one APK per processor type plus a universal one, with code shrinking on. Without `keystore.properties`, release builds are signed with the debug key so they still work for local testing.

Installed apps hear about a new version through `latest.json`. Put the three APKs, named as in the download table, and `whats-new.txt` into one folder, run `scripts/latest_json.py <version> <folder>`, and attach the APKs and `latest.json` to a GitHub release tagged `v<version>`.

</details>

## Good to know

- Good light helps. In a dark room, body and hand tracking are less steady.
- Squats seen from about 30° to the side can be scored too shallow. Face the phone or stand side-on.
- SmartForm gives general feedback on movement. It isn't medical advice.

<details>
<summary><b>Troubleshooting</b></summary>

| Problem | Try this |
|---|---|
| The camera doesn't start | Follow the message in the app. Usually another app is using the camera, or access is turned off in settings. |
| Gestures do nothing | Raise your hand to shoulder height, facing the phone. For the open palm, spread your fingers wide. If the app says gestures aren't available, use the buttons. |
| Reps aren't counted | Read the line under the count, check that the right exercise is chosen, and keep your whole body in the picture. |
| Good reps are called shallow | Open **Options**, then **Calibrate**, to set your own range. |

</details>

## Roadmap

- Spoken counts and cues
- Workout history, sets, rep targets and a rest timer
- More exercises

The full plan is in [V2_TASKS.md](V2_TASKS.md).

## Contributing

Bug reports and ideas are welcome in [Issues](https://github.com/atikulmunna/SmartForm/issues). For a miscount, please include the exercise, the phone model, and where the phone stood. For code, open an issue first, and make sure the unit tests pass.

## Credits

[ML Kit Pose Detection](https://developers.google.com/ml-kit/vision/pose-detection) and [MediaPipe Hand Landmarker](https://ai.google.dev/edge/mediapipe/solutions/vision/hand_landmarker) by Google. [Lexend](https://www.lexend.com) typeface, SIL Open Font License. The person in the guide is based on [MakeHuman](https://static.makehumancommunity.org) assets, CC0.
