# Third-party software and source

The combined Home Alone 0.2.0 Android application is distributed under [GPL-3.0-only](../LICENSE). The linked emulator, DOSBox Pure, is derived from DOSBox and its upstream source is GPL-2.0-or-later. We use its GPLv3 option in the combined APK so it can ship with the Apache-2.0 Kotlin runtime. [Apache explains the compatibility distinction](https://www.apache.org/licenses/GPL-compatibility.html). An individual source file with an explicit license retains that license.

| Component | Source and attribution |
| --- | --- |
| DOSBox Pure and DOSBox | The [unmodified upstream tree](https://codeberg.org/schelling/dosbox-pure/src/commit/9cccfa21cb117edf94fbcd1a26b2dee8b12db598) is pinned in `native/dos/core-revision`. It includes DOSBox credits and component notices such as those for the Libretro API and BSD-licensed Voodoo emulator. The Android build disables dynamic recompilation through a compiler flag. |
| Kotlin stdlib 2.1.20 and JetBrains Annotations 13.0 | Apache-2.0, copyright JetBrains s.r.o. and contributors. The release includes the matching Maven source JARs. Kotlin's [full tagged source and build scripts](https://github.com/JetBrains/kotlin/tree/v2.1.20) are also available. |
| Android NDK runtime | LLVM libc++ is supplied by the pinned Android NDK r27. It uses Apache-2.0 with LLVM exceptions. The APK includes the libc++ license and the distribution artifact includes the toolchain notices. |
| Gradle wrapper | Apache-2.0, with its license in the wrapper JAR. The wrapper is a build tool. |

The GitHub Actions artifact distributes the debug APK alongside exact application and DOSBox Pure source archives, Kotlin runtime source JARs, license text, notices, build scripts and checksums. Keep these files accessible alongside any redistribution of the APK. The application and core source archives do not include user imports, credentials or signing keys. The Android SDK, NDK, JDK and Gradle distributions are separately obtained toolchains.

Game files are user-supplied. The published files contain no original Home Alone game or assets. The diagnostic COM program is compiled from `native/dos/diagnostic.S`.
