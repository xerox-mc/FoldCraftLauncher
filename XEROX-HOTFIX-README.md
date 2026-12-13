# XEROX Launcher – v4 Tablet & Mobile Hotfix

This source package merges the user's `XEROX-v4.zip` changes into the complete
`FoldCraftLauncher-1.3.5.2` source tree and adds the manual device-layout profile
and floating control edit-bar positioning fixes.

## Changes in this hotfix

- First launch asks the user to select **Mobile phone** or **Tablet**.
- The selected profile is saved in the `launcher` SharedPreferences under
  `xerox_device_mode`; there is no automatic device-type detection.
- The same profile can be changed from Launcher Settings > Device layout profile.
- The in-game control edit bar waits for a valid measured size before positioning.
- The edit bar is re-positioned when the live game window changes size and is
  clamped/scaled against the current game window bounds.
- Mobile and tablet profiles use different edit-bar button density.

## Version

- Android `versionCode`: 1353
- Android `versionName`: `1.3.5.2-XEROX-Hotfix`

## Build status

The source changes and XML resources were statically checked. An Android APK was
not built in this environment: the Gradle wrapper could not download Gradle
8.14.4 because network access to `services.gradle.org` was unavailable, and no
Android SDK installation was present. Do not treat this package as an installable
APK until it is built and tested on Android devices.
