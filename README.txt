SuGee Always-On for Android tablets  v1.0
DIRECTION -> STRUCTURE -> PRECISION
==========================================

A floating SuGee window that stays on top of every app (MT5, TradingView, browser),
keeps running in the background, and can stop your tablet sleeping with one tap.
Works on Android 8.0 or newer. Designed for tablets (two-column layout in
landscape), and also works on phones.


GET THE INSTALLABLE APK  (pick ONE route)
-----------------------------------------
Route A - GitHub (free, no software to install, about 5 minutes the first time)
  1. Sign in at github.com and create a NEW PRIVATE repository
     (it must be Private: the folder contains your app signing key).
  2. On the repository page choose "uploading an existing file" and drag in
     EVERYTHING inside this folder, including the hidden ".github" folder.
     Tip: on Windows, turn on View > Show > Hidden items first.
  3. Click "Commit changes". The build starts automatically.
  4. Open the "Actions" tab and wait for the green tick (about 4 minutes).
  5. Click the finished run and download "SuGeeAlwaysOn-APK" under Artifacts.
     Unzip it to get SuGeeAlwaysOn.apk.

Route B - Android Studio (on your PC)
  1. Install Android Studio (free) and open this folder with File > Open.
  2. Wait for "Gradle sync" to finish, then choose Build > Build App Bundle(s) / APK(s) > Build APK(s).
  3. The APK is in  app/build/outputs/apk/  (click "locate" in the pop-up).

Either way you get the same signed SuGeeAlwaysOn.apk.


INSTALL ON THE TABLET
---------------------
1. Copy SuGeeAlwaysOn.apk to the tablet (WhatsApp to yourself, Google Drive,
   email or USB) and tap it.
2. If asked, allow "Install unknown apps" for the app you opened it from.
3. Open SuGee Always-On and tap ALLOW on each item in the Permissions card:
   - Display over other apps  (needed for the floating window)
   - Notifications            (Show / Keep-awake / Exit controls)
   - Unrestricted battery     (stops Android closing it)
4. Tap LAUNCH FLOATING WINDOW.

Tecno / Infinix / itel / Xiaomi / Oppo / Vivo tablets: also open the phone
manager or security app and allow "Auto-start" for SuGee Always-On. Otherwise
it may not reopen after a restart.


WHAT IT DOES
------------
- Always on top        Floats over every app. Drag it anywhere.
- Resize               Drag the gold dots in the bottom-right corner,
                       or use the Window size slider in the app (70%-200%).
- Compact bar          The ^ button shrinks it to a slim bar (clock + ON/OFF).
- Background running   The - button hides the window into your notifications.
                       The service keeps running. Tap the notification (or
                       "Show window") to bring it back. Exit is in the notification.
- Start on boot        Opens automatically when the tablet restarts.
- Keep-awake           One tap on the gold button (window, app, notification,
                       or the "SuGee Awake" Quick Settings tile). While it is ON the
                       tablet will not sleep. "Keep screen on" also keeps the screen lit.
- Transparency         Slider in the window or the app (30-100% opaque).
- Lock position        Stops the window moving if you touch it while trading.
- Lightweight          No internet, no ads, no tracking. Redraws once a second.

Add the Quick Settings tile: swipe down twice, tap the pencil (Edit), and
drag "SuGee Awake" into your tiles.


GOOD TO KNOW
------------
- Pressing the power button still turns the screen off. Keep-awake stops
  automatic sleep; it does not override you.
- Keeping the screen on uses more battery. Keep the tablet on charge for
  long sessions.
- Updates: always build with the included sugee-release.jks key so new
  versions install over the old one without losing settings.
- Project: native Android (Java), no third-party libraries.
  Package name org.sugee.alwayson, minSdk 26, targetSdk 34.
