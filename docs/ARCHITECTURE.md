# Architecture

The single `:app` module uses Kotlin and Android framework views. `MainActivity` displays the scrollable landscape menu. `MenuAction` maps each action to its label and availability message. Resources contain all visible strings. No account, storage, network, or native runtime is required by the app.

The build uses JDK 21, Gradle 8.11.1, AGP 8.9.2, Kotlin 2.1.20, compile and target API 35, min API 23, and Build Tools 35.0.0. The independent NDK smoke test uses r27 with the API 23 ARM64 target. Its shared library is outside the APK.

## DOSBox Pure feasibility

[DOSBox Pure upstream](https://codeberg.org/schelling/dosbox-pure) describes a Libretro core. The [Libretro source snapshot examined](https://github.com/libretro/dosbox-pure/tree/e39497e7c2a32c67c26e6598dd14f6d58c384bfd) has shared-library targets and documents use through a Libretro frontend. Its Linux AArch64 support and Android's ARM64 NDK make an Android port plausible. The NDK probe tests the compiler and linker with a small C library. It does not establish that the core compiles or runs on Android.

An in-app spike would need to pin the upstream source, build and load the core as an Android shared library, and implement or adopt a Libretro frontend. The frontend would own lifecycle, video, audio, input, and file access through the core callbacks. A device spike should load redistributable test content and measure frame pacing, audio latency, and correct pause/resume behavior. The full core build and device checks are pending.

The core is GPL-2.0-or-later per its upstream README. Review compatible licensing for the combined distribution, notices, and corresponding-source obligations before bundling or distributing it. Milestone 1 ships no core code, binaries, or game assets.
