# SmartForm v2 tasks

Worked through one at a time, top to bottom. A task is done when its "Done when" line is
true and the unit tests pass.

- **1.1.0**: fixes for problems current users are hitting, and the new look. Was planned as 1.0.3.
- **2.0**: the foundations, better counting and an update check.
- **After 2.0**: "a coach you can trust". New pose engine, voice, history, sets, guided setup.

Status: `[ ]` to do, `[~]` in progress, `[x]` done, `[?]` needs a decision

---

## Phase 0: Baseline

- [x] **0.1 Build and test on any machine**
  Add `.gitattributes`, remove the hard-coded Windows Java path from `gradle.properties`.
  Done when: `git status` is clean of line-ending noise and unit tests pass on Mac.
  On a machine whose default Java is not 17+, set `JAVA_HOME` instead.

---

## Phase 1: Release 1.1.0

### Engine correctness

- [x] **1.1 End-to-end engine test harness**
  The counter and scorer were only tested separately, which hid most of the bugs below.
  `SessionEngine` now holds the per-frame logic, and `SessionEngineTest` feeds it simulated
  front, side and tilted bodies. Tests for unfixed bugs are wrapped in `knownBug("1.x", ...)`:
  they pass while the bug exists and fail once it's fixed, so remove the wrapper with the fix.
  Done when: tests reproduce 1.2 to 1.6 and fail for the right reason. (1.7 is covered too.)

- [~] **1.2 Form check rejects side views and tilted phones**
  Code done, waiting for the phone check. Shoulders are now compared with the hips instead of
  the screen, so a leaning phone cancels out, and the comparison is skipped when side-on.
  Also replaced the "not standing" push-up check, which blocked slightly sagging hips but let
  someone bent over pass.
  Done when: side-on push-ups and squats count 10/10 in simulation, as does a front squat
  with the phone tilted 5° (all true now). Confirm with 10 real side-on push-ups.

- [x] **1.3 One bad frame loses a whole rep**
  Form is now judged over the whole rep: it counts if form was good for at least half of it,
  not counting time at rest. The on-screen form message is steadied so it no longer flickers.
  Done when: brief form flickers never drop a rep; a mostly bad rep still isn't counted.

- [x] **1.4 Depth score is always 100%**
  Depth is now a share of the target. Reps count from half depth: under 90% is SHALLOW with a
  lower score, 90% and up is GOOD, and reaching the target is EXCELLENT. Below half is ignored.
  All exercises now count when the joint is straight again, so a curl counts once the arm is
  back down, and raising a hand to pinch isn't a curl. Reps that stop just short of straight
  at the top now count too.
  Done when: scores vary with real depth, and shallow reps are flagged instead of ignored.

- [x] **1.5 Tempo includes rest time**
  Each rep is now timed by itself, from bending past a quarter of the target depth until back.
  Shown as time under tension, about two thirds of the full rep on a stopwatch. The "too fast"
  limits match full reps of about 1.6s (squat), 1.4s (push-up) and 1.1s (curl), as before.
  The first rep is now checked too.
  Done when: a 0.9s squat is TOO FAST however long the rest, and pausing doesn't affect tempo.

- [x] **1.6 Counting depends on frame rate**
  Smoothing and confirmation now use elapsed time instead of frame counts, and the gap that
  dropped rushed reps is shorter.
  Done when: 1.2s and 2s reps count 10/10 at 30, 15, 10 and 8 fps, and depth stays within 5
  points.

- [x] **1.7 Alternating curls are missed**
  Each arm is now followed on its own. Arms that start a curl together count once.
  Curls also count with the other hand on the hip or holding something.
  Done when: 20 non-stop alternating curls count as 20, and two-arm curls aren't doubled.

- [x] **1.8 Calibration can save unusable thresholds**
  Captures use the middle of the last 0.6s and ask you to hold still if you're moving. Poses
  less than 40° apart, or without a straight one, are refused with a reason. Broken settings
  saved by 1.0.2 fall back to the defaults.
  Done when: any calibration that saves can count the movement it was made from.

### Things that break a workout

- [x] **1.9 Keep the screen on during a session**
  Done when: the screen stays on while running and times out normally otherwise.

- [x] **1.10 Stop losing workouts by accident**
  Once there are reps, an open palm no longer switches exercise, and the exercise chips and the
  reset button ask first. Back puts the app in the background instead of closing it.
  Done when: no gesture can erase reps without confirmation.

- [x] **1.11 Summary screen fixes**
  The camera and both models are off while the summary is open. Done starts over; Back returns
  to the paused session with its reps, so tapping End by mistake loses nothing.
  Done when: gestures are off, Back closes the summary, rotation keeps it, models are paused.

- [x] **1.12 Permission dead end**
  Once camera access is permanently denied, asking does nothing, so the screen now offers settings.
  Done when: that case shows an "Open settings" button that works.

- [x] **1.13 Camera failure shows a blank screen**
  Also covers phones that accept all the camera streams and fail a moment later, and a camera
  taken by another app, which recovers by itself.
  Done when: a failed start retries without the hand stream, then shows a clear message.

- [x] **1.14 Calibration out of the Debug panel**
  A Calibrate button explains it, resets the current exercise, and starts it. One tap runs both
  poses: a countdown, then each pose is captured once it's held still, with a beep. Until then
  it says what to change. Pinching no longer captures a pose. Debug is left out of releases.
  Done when: push-ups can be calibrated without a pinch, and nothing user-facing is in Debug.

- [x] **1.15 Show the coaching tip, and clear stale warnings**
  One line after every rep says what to do next, worded for the exercise. It clears after 4s.
  Done when: the tip shows after each rep and warnings clear by themselves.

### Release

- [~] **1.16 Honest store listing**
  Text rewritten in `marketing/uptodown-description.txt`: says what ML Kit sends to Google, and
  what counts as a rep. The new screenshots are in `marketing/screenshots`.
  Submitted to Uptodown on 2026-12-25, waiting for their approval.
  Done when: both are on Uptodown together with 1.1.0, in place of the old ones.

- [~] **1.17 Ship 1.1.0**
  On GitHub since 2026-12-25, and submitted to Uptodown (arm64 file), waiting for their approval.
  On an emulator it installs over 1.0.2 and keeps a saved calibration.
  Keep `app/build/outputs/mapping` for every release so crash reports stay readable.
  Done when: it's live on Uptodown, and one real set of each exercise counts right on a phone.

### Found with the first real sets

There is no separate 1.1.1. These go out with 2.0, together with everything below.

- [~] **1.18 Walking to and from the phone counts as squats or curls**
  A movement now only counts if the body stays the same size in the picture. In a squat the hips
  also have to go down from standing, for longer than a step takes, with the legs in view and far
  enough from the phone to fit into the picture. A curl needs a second of standing still before it.
  The limits were measured on real sets, at 7 to 30 frames per second.
  Done when: the recorded sets count right (true now), and new sets on the phone do too.

- [~] **1.19 Tapping Start can pause the set again**
  Close to the camera the tapping hand looks like a pinch. Gestures now wait 1.5s after a touch.
  Done when: tapping Start on a real phone never pauses the set.

- [~] **1.20 Closing the gesture guide also skips the Curl guide**
  On the first start all three were one card, and closing it marked them all as seen. Closing the
  gestures now leaves the exercise, which then opens by itself.
  Done when: the Curl guide shows on a first start, however the gestures are closed.

- [x] **1.21 Push-ups facing the phone never count**
  The form check only knew a plank from the side. From the front the body points at the camera and
  looked like standing. Hands level with the feet now count as push-up position too.
  Done when: push-ups from the front count on a real phone.

---

## New look

Part of 1.1.0. One rule: during a set you see yourself,
one number, and one short cue. Everything else waits for the summary or sits behind one button.

- [~] **N1 Workout screen and body lines**
  Full-screen camera without a title bar, cards or charts. Lime lines on the working limbs that
  light up at full depth, thin white lines elsewhere, amber on the part that needs fixing.
  A ring shows how long to hold a gesture. Debug sits in Options, in debug builds only.
  Done when: it reads well from two metres on a real phone, in a bright and a dark room.

- [~] **N2 Summary and options**
  Reps, the depth of each one, and one piece of advice. Score and time under tension moved
  behind "Details". Options has switches for body lines and sounds.
  Fixed: a rep that is both shallow and too fast was listed twice, so the numbers didn't add up.
  Fixed: "good" and "shallow" looked nearly the same to people with red-green color blindness.
  Done when: approved on a real phone.

- [~] **N3 Launch animation**
  The logo draws itself and the name rises in, then its brackets open onto the live camera.
  Once per cold start, 1.4 seconds, during which the camera is already starting. A tap skips it.
  Not shown when coming back to the app, or when the phone's animations are turned off.
  Done when: approved on a real phone.

- [~] **N4 First-time guide**
  A floating card with a realistic person: first how to pinch and how to show an open palm, then
  the exercise, each with a looping animation and three short tips. Shown once, and again from a
  help button. The gestures can be practised right on the card.
  132 pictures, 1.6 MB, played by the app itself, so Android 8 works too.
  The open palm now works from about 3 m (it needed 1 m), and the raised hand wins over a hanging one.
  Done when: approved on a real phone, including the gestures from two to three metres.

---

## Phase 2: Foundations for 2.0

- [~] **2.1 Record and replay real sets**
  Development builds install as "SmartForm Dev" next to the real app and record every set: joint
  positions without face or fingers, never video. After a set they ask for the true rep count.
  `RecordedSetsTest` replays every file in `app/src/test/resources/recordings`; its README says how
  to add one. Release builds contain none of this. So far: 6 squat sets, 4 curl sets (none from the side) and 3 push-up sets.
  Done when: at least 5 real sets per exercise replay as unit tests, including side views.

- [~] **2.2 Trial: MediaPipe pose with 3D joints**
  Measured on a Galaxy S23+ with the 3D person, whose true angles are known, seen from 0, 30, 60 and
  90 degrees. Code on the branch `trial/mediapipe-pose`.
  - Processor time per picture: ML Kit 61 ms, MediaPipe lite 34 ms, MediaPipe full on the GPU 30 ms.
  - Average error of the angle. Squat: 27° with ML Kit, 12° with MediaPipe's 3D joints. Curl: 15° and
    14° (flat joints). Push-up: 31° and 25° (flat joints). So squats would use 3D, the others flat.
  - A full squat from 30° off-centre reads 121° with ML Kit and 80° with MediaPipe. The truth is 75°.
  - Neither sees anyone in an empty room.
  - Without ML Kit the APK would lose about 27 MB and gain 6 to 9 MB, and nothing in the app would
    need the internet any more, so that permission could go too.
  Decision: switch only if it is at least as accurate on real sets. The trial app records both models.

- [~] **2.3 One camera analysis stream for both models**
  Preview plus two analysis streams isn't guaranteed on lower-tier cameras, and phones that refused
  lost their gestures. Now both models share one stream, which every phone can run. Hands are
  searched about 8 times a second while waiting and 4 times during a set, and closely as soon as a
  gesture shows up. The hand picture reuses its memory.
  Measured on a Galaxy S23+, together with 2.4: from 294% to 211% of one core while waiting, and from
  319% to 223% during a set. Hands are read the same as before, to within 0.6 pixels.
  Done when: pinch and palm work on a real phone.

- [x] **2.4 Redraw less**
  What changes with every camera frame (skeleton, angle, hand) is separate from what changes now and
  then, and is only read while drawing. The main thread went from 24% to 12% of one core.

- [x] **2.5 Exercises as data**
  `exercise/ExerciseMode.kt` holds everything about each exercise: what bends, range, tempo, form
  rules, how to tell it from walking, words and guide. Adding one touches that file, its guide
  pictures and its tests. Verdicts are an enum. Replaying all recorded sets gives the same counts,
  angles and scores on every frame as before.
  Still assumed: every exercise starts straight, bends, and straightens. An overhead press starts bent.

- [x] **2.6 Split up `MainActivity.kt`**
  Done with N1. Navigation moved to 3.4: until there is a history, there is nothing to navigate to.

- [~] **2.7 Automated builds**
  `.github/workflows/build.yml` runs the unit tests and a release build on every push. Tried on a
  fresh copy of the repository without the release key.
  Done when: the first run on GitHub is green.

- [x] **2.8 Crash reporting**
  Decision: keep the privacy promise. After a crash or a freeze the next start offers a short report
  to share. The app never sends one itself. Crashes inside the camera and tracking libraries are
  noticed on Android 11 and newer, but only by name, without where they happened.

- [x] **2.9 Update check**
  Once a day, and on request in Options, the app reads `latest.json` from the newest GitHub release.
  If there is a newer version it shows what changed, downloads the file for this phone, compares its
  checksum and opens Android's installer. Android only accepts it if it's signed with the same key.
  It never asks during a set. "Later" keeps quiet about that version for three days.
  Every release must have `latest.json` attached (`scripts/latest_json.py`), or nobody hears of it.

---

## Phase 3: Features after 2.0

- [ ] **3.1 Voice and sound coaching**: spoken counts, short cues (including hips sagging in push-ups), a tone per rep, mute setting
- [~] **3.2 Workout screen readable from 2 metres**: now part of N1
- [ ] **3.3 Guided setup**: "step back", "phone is tilted", "turn sideways", then a 3-2-1 countdown
- [ ] **3.4 Workout history**: saved sessions, trends, personal bests, streaks, export. Brings the navigation between screens
- [ ] **3.5 Sets, rep targets and rest timer**
- [ ] **3.6 Rear camera and landscape**
- [ ] **3.7 First-run tutorial**: practise the gestures live, reopen it from Settings
- [ ] **3.8 Accessibility and translations**: move text to `strings.xml`, label charts for screen readers
- [?] **3.9 New exercises**: lunge and overhead press first. Decision: which ones, after 2.5

## Phase 4: Ship 2.0

- [~] **4.4 Release 2.0**
  2.0.0 is on GitHub since 2026-12-28. 2.0.1 followed the same day with the new logo: the figure alone
  on pure black, without brackets, glow or arc.
  With the update check in it, later versions reach people by themselves. So the new pose model (2.2)
  and the features of phase 3 don't have to wait for one big release.
  Done when: it's on GitHub and Uptodown.

Still wanted, now for the versions after it:

- [ ] **4.1 Device testing**: one low-end, one mid-range and one recent phone; 20 real reps per exercise
- [ ] **4.2 Beta with a few current users**
- [ ] **4.3 New screenshots and a demo video**
