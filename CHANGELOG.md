# Changelog

## 1.0.1

Bug fixes and camera-guide cosmetics for the Stage 1 app. This release does not add diagnostics, camera sweep, cable-idle setup, or automatic carb-setup detection.

- RPM lock now requires the loudness envelope to repeat at the chosen firing rate. A missing pulse train or silence stays unlocked instead of inventing RPM.
- A double-rate lock from extra peaks between exhaust barks is demoted to the firing rate when half that rate is the one that actually repeats.
- Stability scoring treats ordinary idle wander as wander. Hunting needs a repeating swing of about 6% or more. While pulses are still being collected, the score shows a dash instead of 0.
- Training review no longer fills the queue with an automatic clip every 20 seconds. With review on, automatic clips wait 60 seconds and stop after 3 items are waiting. Review shows the waiting count, plus Approve all and Discard all.
- `TRAINING_API_BASE_URL` is `https://tuner-training.apps.grok.bot`. Uploads still happen only after opt-in.
- Camera guide: the preview fills the screen, the screw that needs a turn gets a highlight ring, a curved clockwise or counterclockwise arrow, and the turn amount. Other marks are dimmed. Landscape keeps the preview large and moves the controls to a side rail.

`versionCode` 5.
