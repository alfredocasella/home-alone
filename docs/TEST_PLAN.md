# Test plan

## Automated checks

| Check | Command or evidence |
| --- | --- |
| Kotlin import validation | `./gradlew testDebugUnitTest` covers boot archive creation, nested startup paths and long wrapper folders, missing or malformed startup files, path traversal, duplicate or conflicting DOS paths, skipped ancillary archives, disk images and reserved configuration, entry limits, damaged CRCs and preservation of the prior archive. |
| Build and lint | `./gradlew lintDebug testDebugUnitTest assembleDebug`. |
| ARM64 output | `scripts/verify-native.sh` compiles the API 23 probe. `scripts/verify-dos-apk.sh` checks both packaged native libraries, ELF dependencies and load alignment, 16 KiB ZIP alignment, license text, and APK signature. |
| Linux native runtime | `scripts/test-dos-host.sh` boots the original diagnostic twice with the pinned core and shared frontend. It checks VGA colors, corrected display aspect, nonzero audio samples, a keyboard-driven color change and clean shutdown. |
| Delivery | The Actions workflow runs the build and runtime checks and publishes the signed APK with diagnostic and corresponding source. |

Linux checks exercise the core and frontend callbacks. They do not execute Android JNI, system document picker, AudioTrack, on-device rendering, or Activity lifecycle. The original Home Alone has not been used in automated testing.

## Physical-device acceptance

Record phone model, Android version, page size if known, workflow run, game edition and startup filename. On an ARM64 device:

1. Download and install `app-debug.apk` from the workflow artifact. If a debug signing mismatch blocks installation, uninstall the previous debug build after preserving your original ZIP. Confirm the app opens in landscape and requests no permissions.
2. Before importing, tap Start Game and check that the app explains what is missing. Import a non-ZIP, or a ZIP with no executable, and check that the app reports the error and returns to the menu.
3. Import the included `dos-diagnostic.zip` without extracting it and choose `DIAG.COM`. Start Game should show a centered blue 4:3 image and play a tone. Drag the floating stick to the right. The image should turn green and the tone stop. Press Escape, then use Android Back and launch the diagnostic again. Check that the second launch begins blue with the tone again.
4. While the diagnostic tone is playing, background the app and confirm the tone stops. Resume and confirm the image and audio continue, with no stuck directional keys. Test Android Back, then relaunch the app and confirm the import remains available. Recheck on a 16 KiB-page Android phone if one is available.
5. ZIP your legally obtained **original MS-DOS Home Alone** installed files with the startup file at the root or in a subfolder such as `HOME/HOME.EXE`. Import the ZIP and choose the executable or batch file that launches the game. Try another invalid ZIP and verify that the previous title still starts. Enable airplane mode, fully close and relaunch the app, then tap Start Game.
6. Confirm the original title reaches interactive gameplay, landscape graphics retain the display aspect, game audio is audible if enabled in the DOS files, and directional and keyboard input work. Check Pick up (F1), Select (F2), Place (F3) and Ready (N) during trap setup. Check Jump and Fire with the matching DOS keyboard pair in Settings, and try holding a direction while tapping Jump, then picking up an object midair. Check that the floating stick disappears on release and disappears when Android backgrounds the app. Test backgrounding, resuming and quitting with the title running. Report the exact screen and error if launch fails.

Product acceptance requires step 6 with original game files on a physical device.

For the opt-in personal build, install on an ARM64 phone with no existing import and launch from the Android icon. Verify that Home Alone starts without the ZIP picker or launcher menu. Quit back to the app menu, open Settings and relaunch. Check that the normal CI APK has no `assets/home-alone.zip` entry.

On the phone, tap the gear to open the original pause menu and verify that the five symbols line up with the five options. Press × or Resume and check that play resumes and × jumps again. Verify Music and Sound change the two sound settings. Check △ and Quit separately since they restart the game or open the quit prompt.

On the phone, tap ⓘ during gameplay and check that movement and the game clock pause. Verify the guide lists the configured Jump / Fire pair and the separate pause-menu controls. Dismiss it and check that gameplay resumes, including after backgrounding while the guide is open. Verify the bottom G button still sends Space and the app controls remain English on an Italian phone. Open Quit, verify ○ or Cancel cancels the DOS prompt, then open Quit again and verify × opens Game ended without showing the DOS prompt. Test New Game and Exit App separately.

For the personal build, check that × advances the text splash with Space and the code-card screen with Enter. Code Card reveals the original row and column if needed. Prev / Next select a letter and □ types it. Verify the system bars hide during play and ⓘ and G stay outside the DOS picture.

Check that the personal build produces music and effects on an Android speaker. The personal build replaces the Roland MT-32 mode with AdLib. Verify the backpack, check mark, double arrow and gear all send the expected inputs.
