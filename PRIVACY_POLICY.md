# TapFocus Privacy Policy

Last updated: December 15, 2026

TapFocus is an offline Android focus app. It does not require an account, and it does not use the internet.

## Information TapFocus stores on your device

TapFocus stores the following information locally on your device using Android DataStore:

- Selected apps to pause (`blocked_packages`).
- The registered NFC tag UID (`tag_uid`).
- Selected session length (`duration_minutes`).
- Active session state (`session_active`, `session_started_at`, `session_ends_at`, `session_blocked_packages`, `session_origin`).
- Last scan time for the 2-second scan debounce (`last_scan_at`).
- First-run state (`onboarded`).
- Developer/Test Mode state (`developer_mode`).

This data stays in the app's private storage on your device. TapFocus has no internet permission and does not send this data anywhere.

## Accessibility Service

TapFocus can use an Android Accessibility Service. The service is used only during an active focus session.

The service:

- Detects when a selected app comes to the foreground.
- Shows a full-screen pause screen over that app.
- Reads only the foreground app package name.

The service does not:

- Read screen content.
- Read typed text.
- Read notifications.
- Read passwords.
- Collect or transmit data.

All processing happens on the device.

## NFC tags

TapFocus reads the UID of an NFC tag when you register it. The UID is stored locally on the device. TapFocus does not write data to the tag.

A tag UID is not a secret. It can be copied with another NFC reader.

## Battery optimization

TapFocus may ask you to exempt it from battery optimization. This is optional. The request opens the Android settings screen. TapFocus does not collect data through this step.

## Developer/Test Mode

Developer/Test Mode can simulate a tag tap without NFC hardware. Simulated taps use the same session logic as real NFC taps. A simulated session is clearly labeled as simulated. No physical NFC scan is claimed.

## Data sharing

TapFocus does not share data with third parties. TapFocus does not use analytics, advertising, accounts, or cloud sync.

## Data deletion and user control

You can change or remove your selected apps at any time in the app. You can register a different tag. You can end a session manually. You can turn Developer/Test Mode off.

Uninstalling TapFocus removes the app and its locally stored data from the device. You can also clear the app's storage from Android settings.

## Children

TapFocus is not directed to children. It does not knowingly collect personal information from anyone.

## Changes to this policy

If this policy changes, the updated version will be included with the app or its repository.

## Contact

Questions about this policy can be raised through the project's GitHub repository.