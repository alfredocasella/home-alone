# Home Alone for Android

Version 0.2.0 embeds DOSBox Pure and runs user-supplied DOS game files offline. It targets ARM64 phones running Android 6.0 or later. The app includes no original Home Alone game files.

## Install from a smartphone

1. Open a successful [Android debug APK workflow run](https://github.com/alfredocasella/home-alone/actions/workflows/android.yml). During review, use the run linked from the pull request.
2. Sign in to GitHub and download `home-alone-debug-apk` under **Artifacts**. Extract the outer ZIP and open `app-debug.apk` on your phone. If Android prompts, allow APK installation for the app opening the file.
3. CI debug keys can differ between runs. If Android rejects an update because the signer changed, back up your original game ZIP elsewhere, uninstall the previous app, and install the new APK. Uninstalling clears private imports and saves.
4. To check the emulator first, keep the included `dos-diagnostic.zip` intact. Select **Import Game ZIP**, open that ZIP in the system picker, choose `DIAG.COM`, and select **Start Game**. Expect a blue 4:3 image and a tone. An arrow key turns the image green and stops the tone.

## Import your own game

Make a standard ZIP of the files from a legally obtained DOS installation. Put the startup EXE, COM, or BAT with an 8.3 name at the ZIP root or in a subfolder, for example `HOME/HOME.EXE`. Keep its companion files and relative subdirectories. The importer can remove a shared outer folder with a longer name, such as `Home Alone/`. Other startup path components must use DOS 8.3 names. Select **Import Game ZIP**, pick the ZIP, then choose the file that starts the game. Start Game uses this selection after you relaunch the app. A successful import replaces the previous selection.

The importer accepts plain ZIPs up to 64 MiB with at most 2,048 entries, 64 MiB per file, and 128 MiB of total expanded data. It rejects unsafe paths, conflicting filenames, and malformed game files. It skips nested archives, disk images, and the reserved DOSBox files `DOSBOX.BAT`, `DOSBOX.CONF`, and `AUTOBOOT.DBP`. A package that contains only a disk image or another archive must first be prepared as a ZIP with the installed DOS files. For editions with a separate DOS setup utility, prepare the game files and desired DOS settings before importing.

Touch the left half below the top buttons and drag to move. The stick appears under your thumb and disappears on release. The overlay supports movement and action at the same time. × jumps, ○ fires, □ picks up (F1), and △ places (F3). The backpack selects a trap (F2), ✓ sends Enter, the double arrow skips the rest of trap setup (N), and the gear opens Options. In the original pause menu, the overlay replaces keyboard-letter hints with controller symbols. × or **Resume** continues, **Music** toggles music, **Sound** toggles sound, △ restarts, and **Quit** opens the quit prompt. In the quit confirmation, × sends Y and ○ or **Cancel** sends N. After confirming, choose **New Game** to start a new session or **Exit App** to close the application. The lower-left G (Game) button sends Space. The ⓘ button above it pauses the game and shows the controls and current Jump / Fire profile. The original code-card prompt accepts a physical keyboard. Android Back returns to the Home Alone menu. In Settings, choose the Jump / Fire pair that matches your DOS game. The personal build uses the setting in its bundled HA.CFG by default. A physical keyboard also works. See the [physical-device acceptance instructions](docs/TEST_PLAN.md#physical-device-acceptance).

## Build in a Linux x86-64 cloud shell

The setup uses Bash, curl, unzip, tar, sha256sum, Python 3 and Git. The host runtime test also requires GNU make, g++, binutils and zip. Confirm the [Android SDK license terms](https://developer.android.com/studio/terms) before opting into noninteractive setup.

```bash
export ACCEPT_ANDROID_SDK_LICENSES=1
source scripts/setup-android.sh
./gradlew --no-daemon lintDebug testDebugUnitTest assembleDebug
scripts/verify-native.sh
scripts/verify-dos-apk.sh
scripts/test-dos-host.sh
scripts/package-delivery.sh
```

The Gradle build fetches the pinned DOSBox Pure source from Codeberg and compiles ARM64 libraries with NDK r27. The bootstrap and all generated files stay in ignored project directories. After the first build, the APK operates offline. CI packages the APK, the diagnostic ZIP and the corresponding source archives together.

See [product](docs/PRODUCT.md), [architecture](docs/ARCHITECTURE.md), [decisions](docs/DECISIONS.md), [roadmap](docs/ROADMAP.md), [test plan](docs/TEST_PLAN.md), and [third-party licensing](docs/THIRD_PARTY.md).

## Personal build with Home Alone included

From the cloud shell, pass your own legally obtained game ZIP to the build. Use a ZIP with a single valid `HA.EXE` and its data files.

```bash
./gradlew --no-daemon -PembeddedGameZip=/absolute/path/to/your-game.zip assembleDebug
scripts/verify-dos-apk.sh
```

The personal APK installs alongside the standard APK and uses its own private saves. It prepares the bundled game in private storage and starts it directly on launch. Press × to advance the startup screens using their normal DOS keys. Press **Code Card** on the code-card screen to see the original row and column if needed. Android Back returns to the Home Alone menu, where control settings are available. The personal build uses AdLib when the supplied Home Alone configuration selects Roland MT-32. The original ZIP, keyboard profile, and existing save directory are preserved. The personal build is intended for private use. The public delivery script rejects an APK containing game files. Build again without the property to produce the standard APK, which launches the saved game automatically after its initial import and on subsequent cold launches.
