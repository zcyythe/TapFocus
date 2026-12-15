# TapFocus Google Play Readiness

This document prepares TapFocus for legitimate Google Play distribution. It is not a submission.

## Current compliance gaps

1. Play Protect warns on sideloaded builds because the app declares an Accessibility Service.
2. The in-app Accessibility disclosure exists in Setup, but it should be shown as an explicit consent dialog before opening Android Accessibility Settings.
3. A privacy policy document has been added, but it must be published at a public URL before Play submission.
4. The Google Play Accessibility declaration has not been completed.
5. The Google Play Data safety form has not been completed.
6. The store listing has not been prepared.
7. The app has not been tested on a physical Android device.
8. The app has no release-track testing history in Play Console.

## Permission audit

| Permission or access | Status | Reason |
|---|---|---|
| `android.permission.NFC` | Essential for real tag taps | Reads the registered tag UID. NFC is optional in the manifest. |
| `android.permission.RECEIVE_BOOT_COMPLETED` | Essential for timed sessions | Clears a session that expired while the phone was off. |
| `android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Optional | Opens the system prompt for battery exemption. It is not required to use the app. |
| Accessibility Service | Essential for app blocking | Detects selected apps in the foreground and shows the pause screen. |

No internet, storage, location, camera, microphone, contacts, SMS, phone, or install-package permission is used.

## Required code changes

1. Add an explicit Accessibility disclosure dialog before opening Accessibility Settings.
2. Require the user to accept the disclosure before continuing.
3. Keep the disclosure text accurate:
   - Why the permission is required.
   - That selected apps are detected when they become active.
   - That a pause screen is shown.
   - That only the foreground app package name is read.
   - That screen content and typed text are not collected.
   - That processing is local.
4. Keep TapFocus positioned as a focus app, not an accessibility tool.
5. Do not set `isAccessibilityTool="true"`.

## Required documentation

1. Publish `PRIVACY_POLICY.md` at a public URL.
2. Complete the Google Play Accessibility declaration.
3. Complete the Google Play Data safety form.
4. Prepare a store listing with screenshots and a short description.
5. Document the Accessibility use case clearly in the listing.

## Testing requirements

1. Test on a physical Android phone with NFC.
2. Test on a phone without NFC using Developer/Test Mode.
3. Test Accessibility enable, revoke, and re-enable.
4. Test app blocking, pause screen, Home, and Back behavior.
5. Test timer expiry and manual session end.
6. Test reboot behavior.
7. Test sideload install and Play Protect behavior after Play distribution.

## Target SDK requirements

- Current target SDK: 35.
- Current compile SDK: 35.
- Current min SDK: 26.
- Keep the target SDK current before submission.

## Policy compliance checklist

- [ ] Accessibility declaration completed.
- [ ] Prominent in-app disclosure shown before enabling Accessibility.
- [ ] Explicit user consent recorded before opening Accessibility Settings.
- [ ] Privacy policy published at a public URL.
- [ ] Data safety form completed.
- [ ] Store listing prepared.
- [ ] Physical device testing completed.
- [ ] Release APK signed with the release key.
- [ ] No debug APK submitted.
- [ ] No claim of Play Protect approval or safety certification.

## Remaining policy uncertainties

1. Whether Google Play will accept Accessibility usage for app blocking as a valid use case.
2. Whether Google will require a narrower API instead of Accessibility.
3. Whether the app will pass Play Protect review after Play distribution.
4. Whether additional disclosure wording changes will be required by Google Play review.

## Approval status

No rebuild, commit, or publication has been performed for this preparation. Wait for approval before proceeding.