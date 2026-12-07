# RegrindW

This repository contains two independent, native experiments inspired by Regrind's focus tools:

- **Focus Zone** in [`ios/`](ios) — a SwiftUI app that places a 3D focus zone on a desk with ARKit, watches the iPhone's orientation and movement, and can block selected apps with Apple's Screen Time APIs.
- **Focus Wallet** in the repository root — an Android screen-time wallet that locks selected apps and lets you earn unlock time by focusing.

## Focus Zone for iOS

Focus Zone turns a spot on your desk into a physical commitment. Place a 3D rectangle over the area with AR, put your iPhone face-down inside it, and the app starts a session. If the phone is picked up, moved away, or turned over, the session shows a warning. Standard and Strict modes spend one of the session's chances on each pickup. The deadline never pauses.

The app is offline, has no account, and stores session history on the device. Camera frames and motion samples are processed live and are never saved or uploaded.

### Capabilities

- **AR placement** with ARKit and RealityKit: tap a tracked desk or table, drag to reposition, pinch to resize, rotate to align, reset, and confirm. A center-placement control and a camera-free fallback are available.
- **Face-down detection** through CoreMotion, including a two-second stability check before a session starts. When AR tracking is available, the phone's estimated position inside the rectangle is also checked. A timer-only mode is offered when motion sensors are unavailable.
- **Movement violations** with mode-specific sensitivity. Gentle mode gives unlimited reminders; Standard and Strict use the configured 1–5 chances. One pickup spends at most one chance, and returning the phone face-down resumes the session without extending the deadline.
- **Real Screen Time blocking** through FamilyControls, ManagedSettings, and DeviceActivity. Strict mode shields only the apps, categories, and web domains the user selects. Shield extensions show a Focus Zone screen and can end the session. No simulated blocking is used.
- **Session recovery** from a saved snapshot, including the original absolute deadline, interruptions, and focus time. The session state machine survives relaunches and handles the app being backgrounded.
- **Statistics** for today, this week, this month, streak, completed/interrupted counts, a weekly bar chart, a month calendar, and session history, backed by SwiftData.
- **Native finish**: dark-first design system, glass-like cards, spring transitions, SF Symbols, haptics, VoiceOver labels and identifiers, Dynamic Type support, Reduce Motion, and an optional completion notification.

### Requirements

- iOS 17 or later.
- Xcode 16 or later to open and build `ios/FocusZone.xcodeproj`.
- A physical iPhone for AR placement, CoreMotion, and Screen Time shields. The iOS Simulator cannot provide camera tracking, device motion, or Family Controls authorization.
- An Apple Developer team. The Family Controls capability requires Apple's approval; the app group must be registered for the app and its extensions.

### Build

```sh
cd ios
xcodebuild -project FocusZone.xcodeproj -scheme FocusZone \
  -destination 'generic/platform=iOS Simulator' \
  CODE_SIGNING_ALLOWED=NO build
```

The portable session engine is a SwiftPM library and can be tested without Xcode:

```sh
cd ios
swift test
```

On Linux, run the same tests in Docker:

```sh
docker run --rm -v "$PWD/ios:/source" -w /source swift:6.2 swift test
```

The Xcode scheme also contains `FocusZoneUITests`, which exercise the dashboard, AR setup, warning, resume, and end-session flows in a simulator-only preview mode. To launch that preview manually, pass `-focus-zone-preview` as a launch argument. The preview uses simulated motion and reporting only; it never applies Screen Time restrictions.

### Signing and Screen Time setup

1. Open `ios/FocusZone.xcodeproj` and select the **FocusZone**, **FocusMonitor**, **FocusShield**, and **FocusShieldAction** targets. Choose your development team and update the bundle identifiers under **Signing & Capabilities**.
2. Register the app group used by the project (`group.com.ivandjumbishliev.focuszone` by default) in the Apple Developer portal. Add it to all four targets. You can change it in one place by editing the user-defined `FOCUS_ZONE_APP_GROUP` build setting; the entitlements and Info.plists read that setting.
3. Add the **Family Controls** capability to the app and all three Screen Time extensions. Apple approves the entitlement per bundle ID for distribution. The extensions also need the app group; all four targets are embedded and provisioned together.
4. On a device, open **Focus → App restrictions**, allow Screen Time access, and choose the apps, categories, or websites to shield. Select **Strict** mode before starting a session. The app reports a clear message and continues without restrictions if authorization, selection, or app-group access is unavailable.
5. Keep the selected list to distractions. Phone calls, emergency features, and device controls are not shielded by Focus Zone.

### Device testing checklist

1. Place the zone on a textured, well-lit desk. Confirm that drag, pinch, rotate, reset, and continue-without-AR behave correctly.
2. Put the phone face-down inside the zone and verify that the session starts only after the stability delay.
3. Pick the phone up, turn it over, and move it away. Verify the warning, chance count, haptic, and face-down resume. Exhaust the chances to verify interruption.
4. Force-quit and relaunch during a session. Verify that the saved session, original deadline, and accumulated focus time are restored.
5. In Strict mode, open a shielded app and verify the branded shield. Use the shield's secondary action to end the session, then verify that the restrictions are removed.
6. Test camera denial, motion unavailability, timer-only mode, Reduce Motion, VoiceOver, large Dynamic Type, and a missed completion notification.
7. Let the session reach its deadline while the app is in the background. Confirm that the deadline is enforced and that the next launch records the session correctly.

### Limitations

- iOS suspends third-party motion updates while the app is in the background or the screen is off. Movement detection runs while Focus Zone is in the foreground; the absolute deadline still applies when the app is not active. Screen Time shields continue to be enforced by the system.
- AR placement needs a rear camera and an ARKit-compatible iPhone. A case that covers the camera can prevent placement; use the motion fallback or timer-only mode in that case. Motion sensors can confirm pickups but cannot locate the desk rectangle by themselves.
- Screen Time behavior, shield appearance, and background scheduling must be verified on a physical device with Family Controls approved. CI can verify compilation and simulator UI flows but not those system behaviors.
- The app intentionally does not use Private APIs, jailbreak detection, or anti-tamper tricks. The user can always end a session in the app or through the shield, and can disable Screen Time access in iOS Settings.
- The project uses the developer's placeholder bundle IDs and app group. Replace them before installing on a device.

## Focus Wallet for Android

Focus Wallet is an independent Android implementation of the screen-time wallet in PlotPilot's Regrind for iPhone. Choose apps to lock, earn credits during focus sessions, and spend those credits to open your selected apps for a set time.

### What Regrind's iPhone app does

[Regrind's App Store listing](https://apps.apple.com/us/app/regrind-screen-time-wallet/id6756532108?uo=4) is marked “Only for iPhone.” Its key difference from a focus timer is **default locking**: apps stay locked between focus sessions and open only during a paid unlock. The [official website](https://www.regrind.app/) describes the balance as a Focus Card and shows the earn-and-withdraw flow. The App Store also lists website and category blocking, motion detection, bonus coupons, daily limits, biometric confirmation, leaderboards, and widgets.

| Regrind's workflow | Focus Wallet on Android |
| --- | --- |
| Select distracting apps and keep them locked | Search installed apps and enable blocking from Android Accessibility Settings. The blocker brings Focus Wallet's lock screen to the foreground, so the selected app isn't left running under an overlay. |
| Make changes to the block list | Adding an app is immediate. To remove an app, uncheck it and solve a five-letter word scramble. You can request a new puzzle or cancel to keep the app selected. |
| Earn credits through focus | Start a 1–60 minute preset. Earn 0.5 credits per completed focus minute and keep what you've earned if you end early. Timer-only sessions continue with the screen off. |
| Spend credits and re-lock | Unlock all selected apps for the chosen time. The default price is one credit per minute. Configure the exchange rate and daily unlock limit in Wallet settings. |
| Return unused time | Tap **Lock now** to re-lock all selected apps and refund whole unused minutes at the original rate. |
| See transactions | The Focus Card shows available credits and the unlock budget. **Activity** records session deposits, withdrawals, and refunds. |

Unlock time counts down continuously, even with no selected app open. Timers use Android's elapsed clock, so changing the wall clock doesn't advance them. A device reboot discards active timers without adding a deposit or refund; it preserves the balance and history.

Android blocking is voluntary and works at the app level in ordinary foreground use. It depends on Android delivering window events to the [Accessibility Service](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService). Android may still show an earlier static app thumbnail in Recents. Users can disable the service or uninstall the app. Website and category blocking, biometric withdrawals, coupons, social features, and widgets are outside this version. The app has no account, analytics, or network permission; the wallet and selected package names stay on the device.

To also dismiss notifications from locked apps, open **Block list → Block notifications** and allow **Focus Wallet** in Android's Notification access settings. Android delivers notifications before Focus Wallet can dismiss them, so an alert may briefly appear or sound, and Android may keep protected notifications. New notifications can come through during an unlock; any still visible when the apps re-lock are dismissed. Previously dismissed notifications aren't restored. Focus Wallet uses the package name and notification key for filtering and doesn't read message contents or log notifications.

With Notification access enabled, Focus Wallet can also tell Android to pause supported media sessions from locked apps. This helps with apps that continue playing audio in the background. Apps that don't expose compatible pause controls can't be paused through this permission. Other apps' playback is unaffected.

### Desk Focus

1. Choose **Start focus → Desk Focus**, select a duration, and allow camera access.
2. Scan a well-lit, textured desk or table, then tap the surface to place the 3D rectangle. Before the timer starts, you can tap another spot or use **Resize rectangle** to set its width, depth, and height, down to **8 × 12 × 5 cm**. The app remembers the last size you applied.
3. Lower the phone **screen-up** into the rectangle and let it settle to start the timer. If the desk covers the rear lens near the end of placement, motion sensors can keep the timer running while the phone rests flat. A stand with a clear rear camera view also works.

The countdown pauses when the phone moves outside the rectangle or its position can no longer be confirmed. Motion sensors can detect a pickup while the camera is covered, but they cannot locate the rectangle. To resume, briefly let the rear camera see the rectangle's area again before setting the phone back down. The app repeats an alert at your media volume when the phone moves out or tracking stays unavailable for a few seconds. Returning inside silences it, and **End session** stops it anytime. Leaving the Desk Focus screen pauses the camera and countdown. Focus Wallet doesn't record or upload camera frames.

Desk Focus requires a compatible device with [Google Play Services for AR](https://developers.google.com/ar/develop/java/enable-arcore). The camera needs an initial clear view of a well-lit, textured surface to place the rectangle. **Timer only** is still available without camera access and works with the screen off.

### Build and install

Requires Android 8.0 or later on the device, JDK 17 or newer, and Android SDK Platform 36 with Build Tools 36.0.0. Open the repository in Android Studio or use the Gradle wrapper:

```sh
export ANDROID_HOME="$HOME/Android/Sdk"  # Set this to your SDK path.
./gradlew :app:assembleDebug :app:lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

In **Focus Wallet**, tap **Set up blocking**, read the disclosure, then enable **Focus Wallet app blocking** in Android Settings. Return to the app, select a test app in **Block list**, and open it to see the lock screen. Two focused minutes earn enough for a one-minute unlock at the default rate.

The APK above is debug-signed. Publication on Google Play would require a release build and the [Accessibility Service declaration and review](https://support.google.com/googleplay/android-developer/answer/10964491).
