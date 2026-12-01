# Engineering decisions

| Decision | Rationale |
| --- | --- |
| Landscape Kotlin framework activity | One activity and platform widgets cover the current menu and dialogs with no runtime UI libraries. |
| JDK 21, Gradle 8.11.1, AGP 8.9.2, API 35, Build Tools 35.0.0 | Preserve the verified baseline. Kotlin 2.1.20 supports this Android build stack. |
| NDK r27 `27.0.12077973` | Pin a separate native compiler probe for the app's minimum Android API and the ARM64 Android target. |
| CI debug signing and downloadable workflow artifact | Reviewers can download builds directly on a phone. Android's generated debug key avoids repository signing secrets. |
| Defer emulator distribution | Core portability, runtime behavior and GPL distribution requirements need review before bundling. |

## Milestone 2

| Decision | Rationale |
| --- | --- |
| DOSBox Pure at `9cccfa21cb117edf94fbcd1a26b2dee8b12db598` | Upstream provides Android ndk-build support and a ZIP boot path. Pinning source makes the build auditable. |
| Software rendering and interpreter | Old DOS game workloads can use software video and avoid privileged executable memory or dynamic recompiler page assumptions. Game performance remains a phone acceptance check. |
| Fresh Libretro loader per session | Core globals can survive normal deinitialization. Reloading the library enables repeatable independent sessions. |
| SAF ZIP import and a generated boot file | A copied and validated archive works offline and avoids broad storage permissions, archive extraction and persistent provider grants. |
| GPLv3 distribution for the combined APK | DOSBox Pure permits GPLv3, which is compatible with the Apache-2.0 Kotlin runtime. The delivery includes matching sources and notices. |
| Keep ephemeral debug signing on pull requests | A recurring key simplifies in-place updates but exposes a signing credential to build code. A future stable signing workflow should use a protected GitHub environment, a dedicated development key, and a trusted branch or approved manual run. PR artifacts use generated debug keys. |
