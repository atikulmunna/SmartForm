# Recorded sets

Real sets, saved as joint positions. `RecordedSetsTest` plays each one through the real counting
code and expects the number of reps the person really did. There is no video and no point on the
face or fingers in these files.

## Record

1. Install the development build: `./gradlew installDebug`. It shows up as "SmartForm Dev", next to
   the normal app, and marks the screen with "Rec".
2. Do a set. Then tap Finish and Done, enter how many reps you really did, and save.
3. Copy the sets to this folder:

   ```
   adb exec-out run-as com.app.smartform.dev tar c -C no_backup/recordings . | tar x -C app/src/test/resources/recordings
   ```

A set in which the app counted nothing is offered for saving as soon as it's paused.

## Format

Compressed text. Eight lines say what it is, then there is one line per camera frame: the time in
milliseconds, 1 while the set is running, and `x,y,z,likelihood` for each joint (`-` if it wasn't
found). Positions are in tenths of a pixel and likelihoods in thousandths.
