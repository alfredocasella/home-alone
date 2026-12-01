# Engineering decisions

| Decision | Rationale |
| --- | --- |
| Landscape Kotlin framework activity | One activity and platform widgets cover the current menu and dialogs with no runtime UI libraries. |
| JDK 21, Gradle 8.11.1, AGP 8.9.2, API 35, Build Tools 35.0.0 | Preserve the verified baseline. Kotlin 2.1.20 supports this Android build stack. |
| NDK r27 `27.0.12077973` | Pin a separate native compiler probe for the app's minimum Android API and the ARM64 Android target. |
| CI debug signing and downloadable workflow artifact | Reviewers can download builds directly on a phone. Android's generated debug key avoids repository signing secrets. |
| Defer emulator distribution | Core portability, runtime behavior and GPL distribution requirements need review before bundling. |
