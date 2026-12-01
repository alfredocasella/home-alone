# Engineering instructions

- Work on review branches and open pull requests against `main`. Leave merging to a human reviewer.
- Keep the smartphone workflow usable through Codex Cloud and GitHub Actions. Commit and use the Gradle wrapper.
- Use JDK 21, Gradle 8.11.1, Android Gradle Plugin 8.9.2, Android API 35 and Build Tools 35.0.0 as the baseline. Explain toolchain changes in `docs/DECISIONS.md`.
- Favor a single native Kotlin application module while the project remains small. Request Android permissions only for implemented user-facing features that require them.
- Exclude proprietary game assets, credentials, signing keys and generated build output from version control. Review third-party license terms before integrating or distributing dependencies.
- For Android changes run `lintDebug`, `testDebugUnitTest`, and `assembleDebug` via the wrapper, then verify the APK with SDK `apksigner`. Run the ARM64 probe when changing toolchain or native code. Report the checks actually run and any outstanding device checks.
- Update the product, architecture, roadmap, decisions, and test documentation where a change affects them. Label pending functionality accurately in the UI and documentation.
