# 212 Tuner privacy policy

**Effective date:** 31 December 2026  
**App:** 212 Tuner (`com.ryanbond.tuner212`)  
**Developer contact:** `212tuner.app@gmail.com`

212 Tuner is an on-device carburetor tuning aid for Predator 212 and clone engines. This policy describes what the app does with information on your phone.

## What stays on the device by default

- **Microphone.** The app listens to engine sound to estimate RPM and stability. Audio is processed in memory unless you opt in to the training program below. The app does not record audio files for ordinary tuning.
- **Camera.** The optional camera guide shows a live preview so you can mark the idle screw, mixture screw, and float bowl. Frames are processed on the device for overlay tracking unless you opt in to the training program.
- **Sessions and settings.** RPM snapshots, stability scores, jet-change notes, mixture-direction learning, and the carb profile are stored in the app’s private storage on the phone.
- **Crash and app log.** If the app crashes, it saves the last stack trace and a short local app log on the phone so a later feedback email can include them.

There is no account system, advertising SDK, or analytics SDK. Ordinary tuning does not upload microphone audio or camera images.

## Feedback you choose to send

Setup includes **Report a bug / Send feedback**. After a crash, the next launch also offers to open that form.

If you use it, the app opens **your** email app with a draft addressed to `FEEDBACK_EMAIL` (placeholder `feedback@example.com` until the developer sets a real address). The draft can include:

- what happened and what you expected
- app version and versionCode
- device model and Android version
- the current carb profile (screw type, jet size, mods, altitude)
- recent on-device app log lines
- the last session’s RPM/stability log as a CSV attachment
- the last crash stack trace, if one was saved
- an optional screenshot you pick

Nothing is sent unless you review the draft and tap Send in your email app. The developer receives only the email you choose to send. Your email provider’s privacy policy then applies to that message.

## Optional training program: Help improve 212 Tuner

This program is **off by default**. Closed-test builds ask once whether you want to consider it. You can also turn it on or off in Setup.

If you opt in, the app may collect:

- **Audio:** short recordings of the engine sound, about 5–10 seconds, only while the app is measuring. Clips can include the app’s RPM and stability estimates and labels you add, such as idle smooth, hunting, rich, lean, a screw turn, jet size, or an optional tach reading. Audio may pick up nearby voices or background sound. Review before upload is off by default for new installs and new opt-ins. You can see and delete what you have sent in My contributions.
- **Photos:** camera frames of the carburetor when you mark screws. Your tap marks become keypoint labels. Location and other EXIF data are stripped.
- **App activity:** the carb profile fields needed for training — screw type, jet, mods, and an altitude bucket only.
- **Install ID:** a random ID created on the phone. There is no account, and the app does not collect contacts or other personal data.

Uploads are queued on the phone and sent on Wi-Fi unless you allow cellular. Review before upload is off by default for new installs and new opt-ins. You can see and delete what you have sent in My contributions. Data is encrypted in transit (HTTPS).

You can withdraw in Setup. **Delete my contributions** removes the local queue and asks the server to delete data stored for this install ID.

The developer uses opted-in contributions to train a carb/screw detector and better RPM or tune-state models.

## Permissions

- **Microphone (`RECORD_AUDIO`):** required to estimate RPM from exhaust pulses. Used for training clips only if you opt in.
- **Camera (`CAMERA`):** optional; used by the camera guide. Used for training frames only if you opt in.
- **Internet:** used only for optional training uploads and deletion requests.

## Children

212 Tuner is a workshop tool for adult users working on small engines. It is not directed at children.

## Changes

If this policy changes, the updated text will be posted with a new effective date.

## Contact

Questions about privacy, or requests to delete emailed feedback: `212tuner.app@gmail.com`
