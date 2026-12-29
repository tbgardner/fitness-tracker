# The three app pictures

`workout.webp`, `calendar.webp` and `records.webp` are pictures of the real app (780 × 1400 pixels, a phone screen at two pixels
to the dp) with made-up workouts and faked answers. They are taken by `AppPicturesTest` (`app/src/wasmJsTest/`) in Chromium.
The page shows them (ARCH-007 D-2, CP-007/US-1.AC-3). This file is not published.

To make them again, run this from the repository root. It needs Chrome or Chromium (set `CHROME_BIN` to its binary when it isn't
in the usual place), and it overwrites the three files:

```sh
./gradlew :app:wasmJsBrowserTest -Pfitness.pictures=true
```

Only the picture test runs then. In a normal test run it does nothing and writes no file. Run it again when the workout screen,
the calendar or the records change, and commit the new files. The test fails if a text on a pictured screen holds an `@`, or
if a file is larger than 266 kB (the three together stay under 800 kB).
