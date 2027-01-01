# Closed testing checklist — 212 Tuner

New personal Google Play developer accounts must run a closed test before production.

## Requirement

- At least **12 testers** opted in
- Closed test running for at least **14 days**
- Testers must remain opted in for that period

Confirm the current Play Console rule for your account type before you start. Organization accounts can differ.

## Before you invite testers

1. Replace `FEEDBACK_EMAIL` in `app/build.gradle.kts` with a real inbox. Privacy contact is `212tuner.app@gmail.com`.
2. Host `play-store/privacy-policy.html`.
3. Publish the training backend and paste its HTTPS origin into `TRAINING_API_BASE_URL` in `app/build.gradle.kts`.
4. Create an upload keystore and `keystore.properties` (see `keystore.properties.example`). Never commit the keystore.
5. Build a signed bundle: `./gradlew bundleRelease`
6. Create the app in Play Console with package `com.ryanbond.tuner212`.
7. Complete store listing, data safety, content rating, and target audience.
8. Upload the AAB to a **closed testing** track.

## Tester instructions

Ask testers to:

1. Install from the closed-test link and stay opted in for 14 days.
2. Grant microphone permission. Grant camera if they try the Cam tab.
3. Try Demo signal in Setup if they do not have an engine available.
4. Open Live, Tune, Cam, Log, and Setup.
5. Open **Report a bug / Send feedback** and confirm the email draft appears. They do not have to send it.
6. When asked to consider **Help improve 212 Tuner**, they may decline. If they opt in, review before upload is off unless they turn it on. They can see and delete what they sent in My contributions.
7. Report install problems, permission problems, and any crash.

## After 14 days

- Review crash reports and tester email.
- Fix blocking issues and upload a new versionCode if needed.
- Apply for production access when Play Console allows it.
