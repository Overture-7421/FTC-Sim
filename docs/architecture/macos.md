# FTC-Sim on a Mac

How the code supports macOS (Apple Silicon and Intel), how to run and package it there, and what nobody has tried yet. Read it before changing anything that differs between Windows and a Mac.

**Status: experimental, and not agreed by every owner.** "Only Windows" in `AGENTS.md` and [decisions.md](decisions.md) section 11 still stands until they decide. Everything here was written and checked on Windows; **nothing has run on a Mac**.

## Running it from source

With a JDK 17 or newer to start Gradle (it fetches JDK 25 itself):

```text
sh ./gradlew :app:run                                        the application
sh ./gradlew :app:dist                                       app/build/dist/mac/FTC-Sim.app and app/build/dist/FTC-Sim-mac-<arm64|x64>.zip
app/build/dist/mac/FTC-Sim.app/Contents/MacOS/FTC-Sim --self-test    checks that application, no window
```

Importing a project needs Android Studio, which brings the Android SDK and a JDK 21. Logs and settings are in `~/Library/Application Support/FTC-Sim`.

A downloaded, unsigned application is blocked once: try to open it, then System Settings, Privacy & Security, Open Anyway. Move it to Applications first, or it cannot update itself.

## Where the platforms differ

| What | Where |
|---|---|
| Which computer it is, program names, the user's data folder | `HostPlatform` (`dev.ftcsim.contracts.host`) |
| The native libraries a build is made with | `BuildPlatform` (`build-logic`), aliases ending in its id in `gradle/libs.versions.toml` |
| Jolt's library inside its jar | `NativeLibrary` (`sim-physics`) |
| GLFW next to AWT: LWJGL's `glfw_async`, AWT started first, no event polling | `GlfwThread` (`desktop-ui`) |
| Timer: no high-resolution timer, `LockSupport.parkNanos` instead | `HighResolutionParker` (`platform`) |
| Shortcuts with Cmd | `AppShell` (`desktop-ui`) |
| Cmd+Q closes the window like its button, and App Nap does not slow a covered window down | `MacHabits` (`desktop-ui`), `MacActivity` (`platform`) |
| No accent menu while a letter is held: GLFW turns it off when it starts, so there is no code for it | `GlfwThread` |
| Where JDKs are | `jdk-patterns-mac.txt` (`app`) |
| `FTC-Sim.app` and its zip, made by `jpackage`, signed ad hoc; its icon is the window's `icon.png` | `app/mac-app.gradle.kts`, applied on a Mac only |
| Updating: fetch the zip for this processor, check it, swap the application after the window closed | `MacUpdate`, `replace-mac-app.sh` (`app`) |

The update goes through the same `GitHubUpdater` as on Windows ([updates.md](updates.md)), checksum included. It looks for `FTC-Sim-<version>-mac-arm64.zip` or `FTC-Sim-<version>-mac-x64.zip` in the release. The release workflow builds them when *include_mac* is ticked, and only then is a Mac offered that version; a dry run (*publish* off) builds them without releasing anything. A failed swap keeps the old application; `updates/update.log` says why.

`-Pftcsim.platform=mac-arm64` (or `mac-x64`) on a Windows PC checks that the Mac libraries resolve, compile and have licence notices. Do not run or package such a build there.

## Not verified

- Anything on a real Mac: the window, the 3D viewport, controllers, driving with held keys, Cmd+Q, how smooth frames are without the high-resolution timer, importing and running a project.
- The Mac part of the release workflow, `jpackage`, the ad-hoc signature, Gatekeeper's questions, and the update from a real release.
- The test suite on a Mac. Tests of Windows paths, `FTC-Sim.cmd` and its folder are skipped there; `MacUpdateTest` runs the swap script only there. On Windows the script was tried by hand with stand-ins for `ditto` and `open`.
