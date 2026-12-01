# Home Alone for Android

Home Alone is a landscape Android shell for an eventual DOS gaming experience. Milestone 1 provides a launchable menu. Start Game and Settings explain their current availability. Exit closes the task. The APK contains no game assets or emulator.

## Install from a smartphone

1. Open the [Android debug APK workflow](https://github.com/alfredocasella/home-alone/actions/workflows/android.yml) and select the successful run for the branch or pull request you want to test.
2. While signed in to GitHub, download `home-alone-debug-apk` from **Artifacts**.
3. Extract the ZIP and open `app-debug.apk` on an Android 6.0 or newer device. If Android prompts, allow APK installation for the app opening the file.
4. Debug keys are generated per build environment. Android may require uninstalling an earlier build signed with a different key before installing this APK. Uninstalling clears that app's data.

## Develop in a Linux x86-64 cloud shell

The bootstrap requires Bash, curl, unzip, tar, sha256sum, Python 3, and network access to Amazon Corretto, Google's Android downloads and Maven, Gradle distributions, and Maven Central. Use Codex Cloud from a phone. Confirm the [Android SDK license terms](https://developer.android.com/studio/terms) before opting into noninteractive setup.

```bash
export ACCEPT_ANDROID_SDK_LICENSES=1
source scripts/setup-android.sh
./gradlew --no-daemon lintDebug testDebugUnitTest assembleDebug
scripts/verify-native.sh
"$ANDROID_HOME/build-tools/35.0.0/apksigner" verify --verbose app/build/outputs/apk/debug/app-debug.apk
```

The bootstrap installs the build tools under the ignored `.toolchain/` directory. Without the opt-in variable, SDK setup can prompt for licenses. The same commands run in CI. The wrapper verifies the Gradle distribution checksum.

See [product](docs/PRODUCT.md), [architecture](docs/ARCHITECTURE.md), [roadmap](docs/ROADMAP.md), [decisions](docs/DECISIONS.md), and [test plan](docs/TEST_PLAN.md).
