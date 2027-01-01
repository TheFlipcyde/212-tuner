# Changelog

## 1.0.5

Bug fix, plus labels on the Live graph. This release does not add tuning features.

- The microphone starts only from Listen, or from a guided step you started.
- Switching tabs never starts a session.
- If you started listening, it keeps running when you change tabs, and Live and Cam keep showing STOP.
- The Live graph labels the Y axis RPM and the X axis Time (s), with tick values.

`versionCode` 15.

## 1.0.4

Review-before-upload default and shorter consent text. This release does not add features.

- New installs and new opt-ins leave **Review each item before upload** off. Existing installs keep the saved choice.
- Consent text says training clips are short recordings of the engine sound, that they may pick up nearby voices or background sound, and that you can review, see, and delete what you have sent in My contributions.

`versionCode` 13.

## 1.0.3

Contrast fix for the consent and training screens. This release does not add features.

- Consent, review, and My contributions use readable text on both light and dark backgrounds.
- Switch labels use the theme text color. Disabled buttons stay readable.
- The app follows the phone light or dark theme.

`versionCode` 11.

## 1.0.2

Text declutter for the Stage 1 app. This release does not add a problem picker, diagnostics, camera sweep, cable-idle setup, automatic carb-setup detection, or choke.

- Live shows the RPM and a one-line muffler instruction. Firing Hz, the RPM formula, and the stability score sit under Details.
- Lean and rich hints, the live sound hint, and the guided-tune step text sit behind Why.
- Setup notes, safety text, healthy-sound notes, feedback, and training copy sit behind Why.
- The camera guide keeps the current screw advice on screen. Direction notes, detector help, bowl detail, and bowl safety sit behind Why.

`versionCode` 8.

## 1.0.1

Bug fixes and camera-guide cosmetics for the Stage 1 app. This release does not add diagnostics, camera sweep, cable-idle setup, or automatic carb-setup detection.

- RPM lock now requires the loudness envelope to repeat at the chosen firing rate. A missing pulse train or silence stays unlocked instead of inventing RPM.
- A double-rate lock from extra peaks between exhaust barks is demoted to the firing rate when half that rate is the one that actually repeats.
- Stability scoring treats ordinary idle wander as wander. Hunting needs a repeating swing of about 6% or more. While pulses are still being collected, the score shows a dash instead of 0.
- Training review no longer fills the queue with an automatic clip every 20 seconds. With review on, automatic clips wait 60 seconds and stop after 3 items are waiting. Review shows the waiting count, plus Approve all and Discard all.
- `TRAINING_API_BASE_URL` is `https://tuner-training.apps.grok.bot`. Uploads still happen only after opt-in.
- Camera guide: the preview fills the screen, the screw that needs a turn gets a highlight ring, a curved clockwise or counterclockwise arrow, and the turn amount. Other marks are dimmed. Landscape keeps the preview large and moves the controls to a side rail.

`versionCode` 5.
