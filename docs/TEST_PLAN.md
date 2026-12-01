# Test plan

| Check | Command or procedure |
| --- | --- |
| Menu availability mapping | `./gradlew testDebugUnitTest` verifies the two placeholder messages and that Exit is available. |
| Android static analysis | `./gradlew lintDebug`. |
| Debug packaging | `./gradlew assembleDebug`. |
| APK signatures | `apksigner verify --verbose` against `app/build/outputs/apk/debug/app-debug.apk`. |
| ARM64 output | `scripts/verify-native.sh` compiles and links a C shared library for Android ARM64 API 23 and verifies its ELF type and architecture. |
| GitHub Actions delivery | Confirm a successful Android debug APK run and download `home-alone-debug-apk`. |

## Device smoke test

Device execution is pending. On Android 6.0 or later, install the downloaded APK, launch it and verify landscape layout. Tap Start Game and Settings, check each dialog, and dismiss it. Tap Exit and confirm the task closes. Check that system bars and cutouts leave the menu usable on an Android 15 phone. Emulator gameplay and native runtime loading are outside this milestone's test coverage.
