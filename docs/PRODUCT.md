# Product

Home Alone 0.2.0 is a landscape Android launcher and embedded DOS emulator for legally obtained game files. It requires an ARM64 Android device running Android 6.0 or later. After import the app uses local storage and requires no network or Android permissions.

| Action | Behavior |
| --- | --- |
| Import Game ZIP | Uses the system document picker, validates a ZIP and asks which DOS executable or batch file should launch. Successful import replaces the active title. |
| Start Game | Starts the imported selection, or explains how to import if no game is available. The personal build includes Home Alone and starts it directly on launch. |
| In-game controls | Provides arrows, Jump, Fire, Pick up, Select, Place, Ready, and general DOS keys. A physical keyboard can supply additional keys. |
| Quit DOS | Stops the emulator and returns to the menu. Android Back has the same effect during a session. |
| Settings | Remembers the selected DOS keyboard pair for Jump and Fire. |
| Exit | Closes the task from the menu. |

The initial import format is a conventional ZIP of an installed DOS game, with the startup file at the archive root or inside a subfolder. The chooser displays the full ZIP path and the game starts from its own directory. The app provides structural validation and checks the selected startup file. It cannot verify edition-specific game data without launching the title. A title library, disk-image import, save states and configurable controls are outside this milestone.

Product acceptance is pending until Home Alone boots and is playable on a physical Android device with the owner's legally obtained files.
