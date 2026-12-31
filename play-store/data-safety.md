# Data safety answers — 212 Tuner

Use these answers in Play Console. Update them if collection changes.

## Data collection and sharing

**Does the app collect or share any of the required user data types?**  
Yes, but only if the user opts in to **Help improve 212 Tuner**, or if the user sends a feedback email.

Ordinary tuning keeps microphone audio, camera frames, RPM sessions, the carb profile, crash traces, and app logs on the device.

## Optional training program

Collected only after a clear opt-in. Off by default.

| Data type | Collected | Shared | Optional | Purpose | Encrypted in transit | Deletable |
| --- | --- | --- | --- | --- | --- | --- |
| Audio (engine clips; may include nearby voices) | Yes, opt-in | No third-party SDK; stored by the developer’s training service | Yes | App functionality / model training | Yes, HTTPS | Yes |
| Photos (carb frames when screws are marked; EXIF/location stripped) | Yes, opt-in | No | Yes | App functionality / model training | Yes, HTTPS | Yes |
| App activity (RPM/stability estimates, labels, screw type, jet, mods, altitude bucket) | Yes, opt-in | No | Yes | App functionality / model training | Yes, HTTPS | Yes |
| Device or other IDs (random install ID only) | Yes, opt-in | No | Yes | Delete and rate-limit contributions | Yes, HTTPS | Yes |

- **Required or optional:** optional. The app works fully without opting in.
- **Users can request deletion:** yes, in the app with **Delete my contributions**, which deletes local files and requests server deletion by install ID. Users can also email `212tuner.app@gmail.com`.
- **Account creation:** none.

## Optional user-initiated email

If the user opens **Report a bug / Send feedback**, the app prepares a draft in the user’s email app. The user reviews it and sends it.

- **Data types the user may include:** crash logs, diagnostics, app activity, photos, other user-generated content.
- **Collected:** only if the user sends the email.
- **Encrypted in transit:** depends on the user’s email app and provider.

## Security practices

- Training uploads happen only after opt-in and use HTTPS.
- Users can delete opted-in contributions.
- Independent security review: No
- Committed to Play Families policy: No (app is not for children)

## Ephemeral processing

When the user is opted out, microphone audio and camera frames are processed on device and not stored as training files.
