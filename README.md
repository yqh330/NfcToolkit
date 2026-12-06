# NFC Toolkit

Android NFC utility built with Java.

## Features
- Read NFC tag UID, technology list and NDEF records.
- Read and write NDEF text / URI records.
- Copy NDEF messages to another writable NDEF tag.
- Keep a local history of recent scans.
- HCE demo card using a custom test AID (`F0010203040506`).

## Safety and compatibility
This app does not bypass access controls, derive MIFARE keys, or clone payment, transit, or real access-control credentials. UID values are generally read-only and cannot be copied to another tag. The HCE feature is a custom demonstration card only; it is not a replacement for a real building-access credential.

Writing requires a writable NDEF-compatible tag. HCE requires Android Host Card Emulation support and NFC hardware.

## Build
Push to GitHub and open **Actions → Android Debug APK → Run workflow** (or push to the main branch). Download the `app-debug` artifact from the completed workflow run.

The APK is a debug build. Review the source and permissions before installing.
