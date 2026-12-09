# RegrindW

This repository builds one native Android app, **Focus Wallet** (`app.focuswallet`), with two areas:

- **Wallet** — earn and spend screen-time credits, manage your block list, and view wallet transactions.
- **Focus Zone** — open it from **Wallet → Open Focus Zone** for face-down focus sessions, statistics, and Social guard. Tap **Wallet** in the Focus Zone navigation to return.

The unified APK updates an existing Focus Wallet installation signed with the same key. The Wallet balance, history, block list, and existing Wallet service permissions stay with that installation. The former standalone Focus Zone used a different package ID, so its settings, session history, and permissions stay in the old app. Enable any Focus Zone permissions you want in the unified app. Focus Zone sessions have their own history and do not earn Wallet credits.

## Build and install

The app requires Android 9 (API 28) or later. To build it, use JDK 17 or later and install Android SDK Platform 37.0. From the repository root:

```sh
export ANDROID_HOME="$HOME/Android/Sdk"
./gradlew :app:assembleDebug :app:lintDebug :focuszone:testDebugUnitTest :focuszone:lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
./gradlew :focuszone:connectedDebugAndroidTest
```

## Focus Zone

Scan a flat surface, tap to anchor the holographic box, and adjust it with drag, pinch, or rotate before confirming. The smallest box is **8 × 12 × 5 cm**. Put the phone face-down and hold it still for two seconds to start. A detected exit or pickup triggers a repeating alert at your media volume and a vibration, subject to your sound and haptic settings. The alert stops when you put the phone back down or the session ends. Gentle mode gives unlimited reminders. Standard starts with two chances by default; Strict gives one fewer (minimum one). Each distinct pickup uses one chance, and setting the phone back down does not extend the deadline.

### Permissions and limitations

- **Camera** provides AR placement and box-boundary checks while the app is visible and ARCore is tracking. It requires a supported device with Google Play Services for AR. With the display off or tracking unavailable, the service detects pickups from motion sensors. It cannot verify an exact box position or guarantee detection of a slow, flat slide without live AR. You can also start a timer without motion detection.
- **Notifications** show the foreground timer and optional reminders. If permission is denied, the session can still run, but its notification may only be visible in Android's active-apps interface.
- **Usage access** is optional. Enable it and select watched apps to receive reminders during a session. The optional accessibility service can also show reminders and, when explicitly enabled in Strict mode, return to Home. It observes package names and cannot retrieve window content. Focus Zone has no account or backend.
- The timer uses Android's monotonic clock. The foreground service holds a partial wake lock so monitoring can run with the display off; it releases the lock when the session ends. Unstarted placement expires after ten minutes. Force-stop and some device battery restrictions can still stop the service. The app saves the active session locally for relaunch; movement during monitoring gaps cannot be reconstructed.

### Social guard

In **Focus Zone → Settings → Social guard**, turn on the rules you want. If the screen says **Not blocking yet**, tap **Focus Zone social guard → Open Accessibility**. On Samsung, open **Installed apps** and turn on **Focus Zone social guard**. This is separate from **Focus Wallet app blocking**. The social rules work outside sessions too. If TikTok is fully locked by Wallet's **Block list** or Focus Zone's **Watched apps**, that whole-app block can still prevent Inbox access.

On a blocked screen, tap **Open TikTok Inbox**. This uses TikTok's own link and account permissions. Screen detection uses only Android window and view identifiers; message text is never read or stored. TikTok can change its screen identifiers or link handling in an update, so unrecognized TikTok screens are blocked and Inbox access can depend on the installed version.

Turn on **Block Instagram Reels** to close the dedicated Reels viewer while allowing the rest of Instagram. The guard covers recognized viewer screens opened from the Reels tab, links, messages, or profiles. It does not filter Reel previews embedded in the regular feed. Instagram updates can change which viewer identifiers are exposed.

### Physical-device checks

On an unlocked ARCore-compatible device, verify placement and gestures on a well-lit table, then confirm face-down stabilization, one warning per lift, and resumption after placing the phone back down. Repeat with the screen off and after relaunch. Test with camera and notification permissions denied, then verify optional app reminders and Strict mode Home redirection with a nonessential test app.

## Wallet

The Wallet is inspired by the screen-time wallet in PlotPilot's Regrind. Choose apps to lock, earn credits during Wallet focus sessions, and spend those credits to open your selected apps for a set time.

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

Android blocking is voluntary and works at the app level in ordinary foreground use. It depends on Android delivering window events to the [Accessibility Service](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService). Android may still show an earlier static app thumbnail in Recents. Users can disable the service or uninstall the app. Website and category blocking, biometric withdrawals, coupons, leaderboards, and widgets are outside this version. The app has no account or analytics; wallet data and selected package names stay on the device.

To also dismiss notifications from locked apps, open **Block list → Block notifications** and allow **Focus Wallet** in Android's Notification access settings. Android delivers notifications before Focus Wallet can dismiss them, so an alert may briefly appear or sound, and Android may keep protected notifications. New notifications can come through during an unlock; any still visible when the apps re-lock are dismissed. Previously dismissed notifications aren't restored. Focus Wallet uses the package name and notification key for filtering and doesn't read message contents or log notifications.

With Notification access enabled, Focus Wallet can also tell Android to pause supported media sessions from locked apps. This helps with apps that continue playing audio in the background. Apps that don't expose compatible pause controls can't be paused through this permission. Other apps' playback is unaffected.

### Desk Focus

1. Choose **Start focus → Desk Focus**, select a duration, and allow camera access.
2. Scan a well-lit, textured desk or table, then tap the surface to place the 3D rectangle. Before the timer starts, you can tap another spot or use **Resize rectangle** to set its width, depth, and height, down to **8 × 12 × 5 cm**. The app remembers the last size you applied.
3. Lower the phone **screen-up** into the rectangle and let it settle to start the timer. If the desk covers the rear lens near the end of placement, motion sensors can keep the timer running while the phone rests flat. A stand with a clear rear camera view also works.

After Desk Focus has seen the phone inside the rectangle, put it flat and screen-up. The timer and motion monitoring can continue when the desk covers the rear lens or the screen is off. Losing the camera view alone does not sound the alarm. If the phone is picked up or moves out of the rectangle, the countdown pauses and the app repeats a tone at your media volume and vibrates. To resume, show the rectangle’s area to the rear camera with the screen on, then set the phone down inside it again. **End session** stops monitoring any time. Motion sensors can detect a pickup without the camera, but they cannot locate the rectangle or reliably detect a slow, flat slide. Focus Wallet doesn't record or upload camera frames.

Desk Focus requires a compatible device with [Google Play Services for AR](https://developers.google.com/ar/develop/java/enable-arcore). The camera needs an initial clear view of a well-lit, textured surface to place the rectangle. **Timer only** is still available without camera access and works with the screen off.

### Set up app blocking

In **Focus Wallet**, tap **Set up blocking**, read the disclosure, then enable **Focus Wallet app blocking** in Android Settings. Return to the app, select a test app in **Block list**, and open it to see the lock screen. Two focused minutes earn enough for a one-minute unlock at the default rate.

The APK above is debug-signed. Publication on Google Play would require a release build and the [Accessibility Service declaration and review](https://support.google.com/googleplay/android-developer/answer/10964491).
