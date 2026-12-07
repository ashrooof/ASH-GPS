# ASH GPS

**ASH GPS — © أشـــــــروف**

ASH GPS is an Android mock-location controller for location testing and app QA.

## Current release
- Version: 0.7.1
- Manual latitude/longitude entry with range validation.
- Saved locations (Location Stack) stored locally on the device.
- Foreground location service with an ongoing notification and explicit Stop action.
- Session state recovery when the app returns to the foreground.
- Light blue interface and official ASH GPS launcher branding.
- The supplied square logo is used for adaptive, round, and themed launcher icons.

## Requirements
- Android 8.0 (API 26) or newer.
- Location permission (precise or approximate).
- Enable Developer options and select **ASH GPS** as the mock location app.

## Background behavior
The app uses a foreground location service and a partial wake lock while a session is active. Some Android manufacturers apply additional battery controls. Allow the requested battery-optimization exemption if you want continuous sessions.

Android may still stop a service after a force-stop, reboot, permission revocation, or manufacturer-specific restrictions. Reopen ASH GPS to restore a wanted session when possible. The app does not promise persistence after a force-stop or reboot.

## Privacy
- Saved locations are stored locally using Android app preferences.
- The app has no account system, advertising SDK, or analytics integration.
- Internet access is used for external font resources and links that the user chooses to open.
- Location simulation is controlled by the user and requires selecting ASH GPS in Developer options.

## Build and verification
Run static analysis, unit tests, and the debug build with:

```bash
gradle --no-daemon :app:lintDebug :app:testDebugUnitTest :app:assembleDebug
```

A signed release build requires a private keystore supplied through environment variables:
- `ASHGPS_KEYSTORE_PATH`
- `ASHGPS_KEYSTORE_PASSWORD`
- `ASHGPS_KEY_ALIAS`
- `ASHGPS_KEY_PASSWORD`

Never commit the keystore or its passwords. The GitHub Actions workflow runs release lint and unit tests, then produces only a signed, R8-minified release APK. It fails closed when any signing secret is missing; no debug APK is uploaded.
