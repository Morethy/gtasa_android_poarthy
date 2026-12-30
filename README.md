# GTA SA Android Touch

A native arm64 Android port of the GTA San Andreas 1.0 PC decompilation, built around on-screen PC keyboard and mouse controls, a layout editor, an optional cheat menu, and an F9 screen recorder. The APK contains the engine and the Android shell only. It does not download or include any Rockstar assets, and it runs the PC game files you supply.

This repository also carries the PC matching decompilation that the port runs, plus native Linux and macOS builds.

## Download and install

The current release is [27.0](https://github.com/Morethy/gtasa_android_poarthy/releases/tag/27.0). Download `GTA-SA-Port-poarthy-27.0.apk` from its assets. The full change list is in [RELEASE-27.0.md](RELEASE-27.0.md).

The 26.1.x releases used the `YY.MAJOR.MINOR` version format. Version 27.0 is the next major release and includes all changes since 26.1.2.

| Requirement | Details |
|---|---|
| CPU | arm64-v8a. There is no armeabi-v7a or x86 build. |
| Android | 7.0 (API 24) or newer, target API 34. |
| Graphics | OpenGL ES 2. |
| Game data | Your own PC copy of GTA San Andreas 1.0. |

1. Copy your PC GTA San Andreas 1.0 folder to the default location, or keep it anywhere and pick it in the launcher:

   ```
   /storage/emulated/0/GTA-SA/
   ```

   The folder must contain at least `models/`, `data/`, `audio/`, `anim/`, `text/` and `movies/`, with `models/gta3.img` and `data/gta.dat` present. The launcher's **Choose folder** button browses to another folder, and **Find automatically** searches the usual places.

2. Install the APK on the phone.
3. Open **GTA SA Port**, grant **All files access** when asked, and tap **PLAY**.

The launcher checks the game files before it starts. If something is missing, it says what before the game opens.

### Saves, music and logs

Saves (`GTASAsf1.b` to `GTASAsf8.b`), `gta_sa.set`, `settings.ini` and the gallery live in `<game folder>/user`. The launcher can import and export saves from that folder. The **Add music** button copies MP3, OGG or WAV files into `<game folder>/user/User Tracks`, where the radio's **User Track Player** station plays them.

Recordings from the F9 screen recorder are saved as MP4 files in `GTA-SA/Recordings` (default `/storage/emulated/0/GTA-SA/Recordings`).

`<game folder>/port.log` mirrors the game's output. Native and Java crash reports append to it. The Community tab's **Copy log (port.log)** button copies the end of it, which is the first thing to send with a freeze report. Desktop builds write native crash reports to `crash.log` as well.

## What changed in 27.0

27.0 follows 26.1.2 and includes the work built as 26.1.3 through 26.1.8. The full list is in [RELEASE-27.0.md](RELEASE-27.0.md).

- **New launcher.** Snow scene, city skyline and palm trees, dark gray gradient palette, Passion One Black title, bundled Inter and JetBrains Mono fonts, custom icons, filled buttons without outlines, a new Play screen, and compact two-column settings pages. Text on the new button fills keeps contrast at 4.5:1 or more. The navigation now has Community, Display, Graphics, Audio, Recorder, Game files, Saves and music, and Touch controls. The FPS counter uses the neutral launcher theme.
- **Community.** The Community tab has the official Parethy Discord server (<https://discord.gg/JERenbhD52>) and a BASED ON credit for the original GTA SA Ports server by Yexclsv (<https://discord.gg/q7F2nTwqey>). Both cards show embedded round server pictures and open their invites. About support text shows the Parethy invite.
- **PC keyboard and mouse touch controls.** The PlayStation-style overlay is replaced by on-screen PC keys, mouse buttons, and wheel actions. Buttons show in the situations you choose: On foot, Driving, Car with hydraulics, Menu, Map, Cutscene, and Conversation. The joystick is optional and on by default; the default RMB button uses toggle mode.
- **Layout editor.** Add any PC key, mouse button, or wheel action from the Keyboard, Navigation & Numpad and Mouse tabs. Move, resize, snap to grid, Undo, Redo, change Name, Size, Opacity, Mode (Hold or Toggle) and Show in situations, Duplicate or Delete. The joystick stays square.
- **Optional cheat menu.** A Cheat menu switch on Display adds a Cheats button in game. The overlay runs without pausing and has Player, Vehicle, Weapons, and World tabs. Cheats reset on New Game and after loading a save.
- **F9 screen recorder.** Press F9, or add an F9 touch button, to record the game picture and mixed game sound into `GTA-SA/Recordings`. It uses the hardware encoder, shows a REC badge that stays out of the video, splits long files, stops on pause or low storage, and has settings for codec, size, frame rate, quality, sound, audio bitrate, split size and time limit.
- **Mission failed card.** A non-modal card at the top right offers Retry, Skip mission when allowed, and Not now. It closes after 10 seconds and lets touches outside go to the game.
- **Gyro aiming and R3.** Gyro aiming turns the camera only while aiming, with separate horizontal and vertical sensitivity and invert switches. R3 appears in vehicles only when it has an action, including side jobs, hydraulics, landing gear, and Cropduster or Stuntplane controls.
- **Crash reports.** Native and Java crashes now write device, build and stack details to `port.log` on Android (on `/sdcard` by default) and `crash.log` on desktop builds. The Android writer uses async-signal-safe writes.
- **Fixes.** Fixed launcher startup flash, cutout strip, fullscreen setup before the decor view, dialog bounds, stuck press highlights, the Play spinner when the launcher is hidden, launcher redraw work, touch buttons vanishing after save, mouse button drags turning the camera, the recorder fence callback type, the storage permission flow for Android 10 and older, the cheat trigger and native cheat errors, Discord picture crop, and mission prompts. The temporary debug self-test code and debug APK build were removed.

## What works

- The PC decompilation runs natively on arm64 with OpenGL ES 2. There is no x86 emulation and no Windows compatibility layer.
- Menus, loading, the story, vehicles, weapons, missions, cutscenes, saves and the map run from your own PC data.
- OpenAL Soft outputs through OpenSL ES. Ogg speech, radio and other streams decode with the vendored libogg and libvorbis. If a phone's audio output freezes the game, the launcher's **Sound** switch runs the silent null backend instead.
- A paired Bluetooth or USB controller is merged into the same pad 0, and the game's own Controller Setup menu works. The touch overlay draws PC keyboard and mouse buttons with an optional analog joystick.
- The User Track Player plays your own music as described above.
- The launcher sets resolution, fullscreen, FPS counter, cheat menu, sound, on-screen controls, joystick, camera sensitivity, both camera invert axes, gyro aiming with separate horizontal and vertical sensitivity and invert axes, Shadows, and recorder settings. Game files, saves and music, controls, and the community and About details have their own pages.
- Native arm64 plugins load from the game folder, `scripts/`, `plugins/` and `update/`, with `global.ini` options and name ordering. A plugin exports `InitializeASI`. Windows `.asi` and CLEO files do not load.

The Community tab links to the official **Parethy** Discord server at <https://discord.gg/JERenbhD52> for builds, updates and support. It also credits **GTA SA Ports** by Yexclsv at <https://discord.gg/q7F2nTwqey> as the original port.

## Touch controls

The overlay shows PC keyboard and mouse buttons. Each button sends a real PC key, mouse button, or wheel action to the game, and shows only in the situations assigned to it. Drag on empty screen to turn the camera. The optional analog joystick handles movement and steering. A real controller still works alongside the touch controls.

Default buttons:

| Situation | Default buttons |
|---|---|
| All situations | Esc (pause and back) |
| On foot | Space, L Shift, C, F, LMB, RMB (toggle), Q, E, Tab, V, arrow keys, mouse wheel up/down, joystick |
| Driving | W, S, Space, 2, H, R, F, LMB, Q, E, Tab, V, arrow keys, joystick |
| Car with hydraulics | Num 8, Num 2, Num 4, Num 6 |
| Menu | Arrow keys, Enter, Esc |
| Map | Arrow keys, T, mouse wheel up/down, Esc |
| Cutscene | Enter, Esc |
| Conversation | Space, Y, N, Esc |

In a vehicle, R3 is shown only when it has an action there: starting or operating a side job (Taxi, Paramedic, Firefighter, Vigilante, Burglary, Freight, Pimping or Bike Courier), hydraulic suspension, retractable landing gear, or the Cropduster/Stuntplane extras. In-game help shows PC key names because the buttons send PC keys. A real controller still works alongside the touch controls.

Turning on **Gyro aiming** in the launcher lets tilting the phone turn the camera while aiming: holding R1 on foot or in a drive-by, or using a scoped or first-person weapon. It is off by default and stops when the aim ends. The launcher has separate horizontal and vertical sensitivity and invert switches for it.

The F9 screen recorder starts and stops on F9. Add an F9 touch button in the layout editor to use it from the touch overlay.

## Layout editor

Open the launcher, find **TOUCH CONTROLS**, and tap **Edit Layout**.

- Drag a button to move it. Drag a corner handle to resize it.
- Moves and sizes snap to the grid. **Undo** and **Redo** step through changes.
- **Props** opens Name, Size, Opacity, Mode (Hold or Toggle), and Show in situations (On foot, Driving, Car with hydraulics, Menu, Map, Cutscene, Conversation).
- **Duplicate** and **Delete** act on the selected button. **Add button** opens the Keyboard, Navigation & Numpad and Mouse tabs, including mouse buttons, wheel actions and keys such as F9.
- The optional joystick can be added, moved and resized, and stays square.
- **Save** writes the layout to the launcher's settings, and the next game start uses it.

## Known limits

- **arm64-v8a only.** The project does not build armeabi-v7a or x86 APKs.
- **OpenGL ES 2 only.** There is no Vulkan renderer in the Android build.
- **Windows `.asi` and CLEO plugins do not run.** They are x86 PE code or CLEO bytecode. Native arm64 plugins with an `InitializeASI` export do load.
- **The modloader is not active.** Files in `GTA-SA/modloader/` are ignored, including replacement data and mod IMG merging. The game runs on its own data.
- **User tracks play MP3, OGG and WAV only.** PC's scan also lists `.wma`, `.m4a`, `.aac` and `.mov`, but Android has no decoder for them, so the port skips them. Convert other formats before using **Add music**.
- **Single-player only.** There is no SAMP, MTA or other online multiplayer.
- **Phone support varies.** Performance depends on the device, resolution and graphics driver. Lower the resolution or turn off fullscreen if the game struggles. A phone with limited RAM may kill the game while it loads.
- **The default touch layout is tuned for landscape phones.** The layout editor can adjust it for other screens.
- **The screen recorder needs a supported hardware encoder and storage access.** It records game sound only when **Sound** is on, does not record the microphone, and falls back to a smaller size or lower frame rate when the encoder rejects the chosen values.
- **Cheats are off by default.** The optional cheat menu resets its active cheats on New Game and after loading a save.
- **This is a hobby port.** Back up your saves. There is no warranty and no promise that a future build keeps a save or a mod working. The Android layer and much of the debugging were written with heavy AI assistance.

## Build from source

### Android APK

The Android build is CI-driven through `.github/workflows/android.yml`, which builds, signs and checks the arm64 APK. A local build needs JDK 17, Android SDK 34, build-tools 34.0.0, NDK 26.1.10909125, CMake 3.22.1 and Gradle 8.7.

```sh
export ANDROID_SDK_ROOT=/path/to/android-sdk
export ANDROID_NDK_HOME=$ANDROID_SDK_ROOT/ndk/26.1.10909125
cd port/android
sh tools/fetch-sdl2.sh
sh tools/fetch-rw36.sh
sh tools/fetch-eax.sh
sh tools/fetch-openal.sh
gradle assembleDebug
# app/build/outputs/apk/debug/app-debug.apk
```

CI signs the release APK with the repository's signing secrets. A local build without the `SIGNING_*` environment variables uses the checked-in sideload key in `port/android/keystore/debug.keystore`. [port/android/README.md](port/android/README.md) keeps the 1.0.x port documentation, mods and diagnostic details. The sections above and [RELEASE-27.0.md](RELEASE-27.0.md) cover 27.0.

## The PC matching decompilation

The base of this repository is a byte-matching decompilation of *Grand Theft Auto: San Andreas* 1.0 for PC, using the compact executable as its base.

[![Decompiled](https://decompilati.onl/badge/grand-theft-auto-san-andreas-compact-exe.svg)](https://decompilati.onl/projects/grand-theft-auto-san-andreas-compact-exe)
[![Matching](https://decompilati.onl/badge/grand-theft-auto-san-andreas-compact-exe/matching.svg)](https://decompilati.onl/projects/grand-theft-auto-san-andreas-compact-exe)
[![Functions](https://decompilati.onl/badge/grand-theft-auto-san-andreas-compact-exe/functions.svg)](https://decompilati.onl/projects/grand-theft-auto-san-andreas-compact-exe)

The executable's disassembly is tracked in `asm/`, split by function. Functions move to C++ in `src/` one at a time, and a linker script puts them in their place. Only the game's code and RenderWare are decompiled; libraries are imported where they can be found. The upstream project and its issue tracker are at [Almamu/gtasa-pc-matching](https://github.com/Almamu/gtasa-pc-matching).

## Getting started

This section is for the PC matching build. For the Android app, use the release above.

A matching build needs no game files: only this repository, a toolchain of 2002-2003 compilers and SDKs in `deps/`, and a few modern tools to run them. VS.NET 2002's LINK 7.0 links it, as the original was, and it makes two exes: the compact exe (`build/gta_sa.exe`), the original's byte for byte, and the normal exe (`build/gta_sa_normal.exe`), LINK's own link with no SecuROM pass and no other pass after it, which isn't checked. It ends in `matches` when the compact exe is the original's.

### 1. Clone, and the tools that run the build

```sh
git clone https://github.com/Morethy/gtasa-android-touch
cd gtasa-android-touch
```

- **Linux, with Nix** (what the project is built with every day): install [Nix](https://nixos.org/download/) and [devenv](https://devenv.sh/getting-started/), then `direnv allow` (with direnv) or `devenv shell`. That shell has everything below: wine, Python with `pefile` and `capstone`, and what `tools/extract-deps.sh` unpacks with.
- **Linux, without Nix**: Python 3.8 or later with `pip install pefile capstone`; wine that runs 32-bit Windows programs (a WoW64 build, or `wine32` alongside `wine64`); and for way (b) below `unzip`, `7zz` (the `7zip` package, 7-Zip 21 or later), `msitools` and `unar`. Only the Nix shell is tried here. The compilers run in a wine prefix of the build's own, `deps/wine`, made at the first build.
- **Windows**: Python 3.8 or later from python.org (not the Microsoft Store's stub), with `py -3 -m pip install pefile capstone`. The compilers and LINK 7.0 run natively, with no wine, and nothing of MSYS2 is needed to build (GNU ld was, until #4478). Building from Visual Studio needs no Python at all (below).

What needs Python: `tools/build.py` (Python 3 alone) and the checking and decompiling tools (`pefile` and `capstone` for try-func.py, report.py, check-relocation.py, securom.py). The compact exe's own post-build steps don't: the post-link patcher and the SecuROM pass are C programs the build compiles with the toolchain's cl 13, the SecuROM pass with capstone's C library from `thirdparty/capstone-5.0.9` (#4822).

Clone with `git clone -c core.longpaths=true ...`: some of `docs/`'s file names are over 200 characters, which Git for Windows can't check out under a folder of more than 28 characters without it ("Filename too long"). The build reads none of them.

### 2. The toolchain in `deps/`, one of three ways

`deps/` is gitignored: nothing of it is ever committed. Whichever way you take, the build checks each piece before it starts and names what's missing.

**(a) The prepared zip.** [gtasa-buildtools.zip](https://gtasa.alma.mu/gtasa-buildtools.zip?v=b0b471995898c6ea75ee4750be2c8bfc3e3439a063eb51770ea87e9ca369638d) (136,589,353 bytes) holds everything the build needs, already unpacked, as `tools/package-deps.py` makes it, with VC10 for `tools/dual.py` as well. It's the third-party compilers and SDKs, for building only, and no game files. Its sha256 is in [tools/deps-zip.sha256](tools/deps-zip.sha256), which changes whenever the zip is updated, so check against the one in your checkout. The download names the zip by the start of that sha256 (`?v=`), as the server's cache keeps the plain URL's old copy for a long time:

```sh
curl -fL -o gtasa-buildtools.zip "https://gtasa.alma.mu/gtasa-buildtools.zip?v=$(cut -c1-64 tools/deps-zip.sha256)"
echo "$(cat tools/deps-zip.sha256)  gtasa-buildtools.zip" | sha256sum -c
unzip gtasa-buildtools.zip        # in the repository's root: its paths start with deps/
```

On Windows, download it into the repository's root (the link above, or the URL with `?v=` and the first 16 characters of `tools\deps-zip.sha256`), then in PowerShell compare `(Get-FileHash gtasa-buildtools.zip).Hash` with `tools/deps-zip.sha256` (case aside) and `Expand-Archive gtasa-buildtools.zip -DestinationPath .`.

**(b) From the original downloads.** `tools/fetch-deps.py` downloads each piece from a public copy of its original release (about 2.5 GB, mostly VS.NET 2002's disc image from the Internet Archive) and checks each file's sha256; `tools/extract-deps.sh` then unpacks only what the build uses. Microsoft's, Apple's and vorbis.com's are copies of their releases (discs or downloads) kept by the Internet Archive or a mirror; RenderWare 3.6's SDK and Creative's EAX files have no publisher's download left, and come from the copies `tools/fetch-deps.py` names with each.

```sh
python3 tools/fetch-deps.py       # or tools/fetch-deps.sh; py -3 tools\fetch-deps.py on Windows
bash tools/extract-deps.sh        # bash: on Windows, from an MSYS2 shell (below)
```

A download that's cut off goes on from where it stopped when you run it again. No game file is downloaded (step 3). On Windows, `extract-deps.sh` runs from an MSYS2 shell with `pacman -S unzip mingw-w64-x86_64-7zip mingw-w64-x86_64-msitools` (its `7z.exe` copied as `7zz.exe`, with `7z.dll`); it says what it can't find.

**(c) Your own copies.** If you own these products, put their files where the table says (names as written: Linux is case-sensitive). The library files the build takes code from (LIBCMT, D3DX, `qtmlClient.lib` and the rest) are held to `tools/libraries/libraries.csv`'s sha256s, so a different version of those is caught rather than built with; VC6's five files should have the sha256s at the end of `tools/extract-deps.sh`'s VC6 step. Then run `python3 tools/crt-library.py` once: it writes `deps/vc7/LIB/crt/LIBCMT.LIB`, the LIBCMT LINK 7.0 links with (the zip and `extract-deps.sh` have it made). Any other difference shows as a build that doesn't match.

| Piece | Where it goes in `deps/` | From an install of it |
|---|---|---|
| VS.NET 2002 (7.0, not 2003's 7.1): cl 13.00.9466, LINK 7.00, ML 7, RC, CVTRES, LIB | `vc7/BIN`, `vc7/INCLUDE`, `vc7/LIB`, `vc7/PLATFORMSDK/Include`, `vc7/PLATFORMSDK/lib` | `Vc7\bin`, `include`, `lib`, `PlatformSDK\Include`, `PlatformSDK\Lib`, with `Common7\IDE\MSPDB70.DLL`, `MSOBJ10.DLL` and the system's `MSVCR70.DLL`, `MSVCP70.DLL` copied into `vc7/BIN` |
| Visual C++ 6.0 SP5 with the Processor Pack (RenderWare's compiler) | `vc6/BIN/CL.EXE`, `C1.DLL`, `C1XX.DLL`, `C2.DLL`, `MSPDB60.DLL` | `VC98\Bin` (SP5's cl, the Processor Pack's `C2.DLL`) and `Common\MSDev98\Bin\MSPDB60.DLL` |
| DirectX 9.0b SDK (2003) | `dx90bsdk/sdk/Include`, `dx90bsdk/sdk/Lib` | its `Include` and `Lib` |
| RenderWare 3.6 SDK (Criterion) | `rw36/RW36/Graphics/rwsdk/include/d3d9` | the SDK's `Graphics\rwsdk\include\d3d9` |
| QuickTime 6 SDK for Windows | `qt6sdk/QT6 SDK (Win)/Interfaces & Libraries/QTDevWin/Libraries/qtmlClient.lib` | the SDK's folder as it unzips |
| Windows Media Format 9 Series SDK | `wmfsdk9/sdk/include`, `wmfsdk9/sdk/lib` | `WMSDK\WMFSDK9\include`, `lib` |
| Ogg Vorbis SDK 1.0.1 for Windows (Nov 2003) | `oggvorbis-win32sdk-1.0.1/include`, `oggvorbis-win32sdk-1.0.1/lib` | its `include` and `lib` |
| Creative's EAX 4.0 SDK: `eax.h` | `eax40/include/eax.h` | the SDK's `eax.h` (rev 1.6.3) |
| Creative's EAX Unified: `eax.lib` | `eax-unified/lib/eax.lib` | the EAX 2.0 or Unified SDK's `eax.lib` |
| Microsoft's `Microsoft.DXSDK.D3DX` package 9.29.952.8, optional: only for the IDE projects' Normal x64 | `dxsdk-d3dx/build/native/release/lib/x64/d3dx9.lib`, `dxsdk-d3dx/build/native/release/bin/x64/D3DX9_43.dll` | the June 2010 DirectX SDK's `Lib\x64\d3dx9.lib` and `Redist`'s x64 `d3dx9_43.dll` |
| OpenAL Soft 1.25.2's Windows binaries, optional: only for the IDE projects' Normal (vs2025) | `openal-soft/build/include/AL`, `openal-soft/build/libs/Win32` and `Win64` (`OpenAL32.lib`), `openal-soft/build/bin/Win32` and `Win64` (`OpenAL32.dll`) | `openal-soft-1.25.2-bin.zip`'s `include`, `libs` and `bin` (`soft_oal.dll` renamed `OpenAL32.dll`) |
| FFmpeg 8.1.4's LGPL shared build for win64 (BtbN's), optional: only for the IDE projects' Normal x64 (vs2025) | `ffmpeg-win64/build/include`, `lib` (`avformat.lib`, `avcodec.lib`, `avutil.lib`, `swresample.lib`), `bin` (their DLLs) | the zip's `include`, `lib` and `bin` |
| Visual C++ 2010 SP1, optional: only for `tools/dual.py` | `vc10/bin`, `vc10/include`, `vc10/lib` | [docs/steam.md](docs/steam.md) |

zlib, libpng, libjpeg, libogg and libvorbis aren't in `deps/`: their releases' files are committed in `thirdparty/` ([docs/third-party.md](docs/third-party.md)).

### 3. Game files: yours, optional, never committed

The build reads no game file. These are for the tools that check or play it, and each is yours to supply (`*.exe` and `deps/` are gitignored, so none of them can be committed):

| File | What needs it |
|---|---|
| `deps/compact/gta_sa_compact.exe`, the compact exe (sha256 `23343eaae1b8ec10...`, [link/gta_sa.sha256](link/gta_sa.sha256)) | `tools/check-relocation.py`; with it, a build that doesn't match says where it differs. Not needed to build, and not downloaded by any of the ways above |
| `deps/game/`, an installed copy of the game (1.0) | `tools/playtest.py` and `tools/model-ids.py`; its `gta_sa.exe` for `tools/find-rewritten.py` |
| `deps/steam/gta-sa.exe`, the Steam release | `tools/dual.py` ([docs/steam.md](docs/steam.md)) |

### 4. Build

```sh
python3 tools/build.py                          # must end with "matches"
python3 tools/build.py --nonmatching            # everything in src/, drafts included: must print "built"
```

On Windows that's `py -3 tools\build.py`, or open `ide/vs2025/gtasa.sln` (Visual Studio 2012 to 2026; `ide/vs2010/` and `ide/vs2005/` for those): its **Matching** configuration runs the original's tools from `deps/` (cl 13, VC6, ML, LIB and LINK 7.0) itself, with no Python (the patcher and the SecuROM pass are C programs it builds too), with anything that differs in the error list, and its **Normal** configuration (Win32 or x64) is the game built by Visual Studio's own compiler, as an ordinary project, with no Python ([ide/README.md](ide/README.md)). The first build compiles and assembles everything: about 4 minutes on 24 cores under wine, from a fresh clone; after that, a cache in `build/compiled` keeps it to what changed. Of `tools/`, the build runs only the tools in [tools/README.md](tools/README.md)'s first group; the rest are for decompiling and checking. What every build compiles, and how, is `ide/vs2025/`'s projects' (#4817): a new file is added to its project there ([CONTRIBUTING.md](CONTRIBUTING.md#adding-moving-or-removing-a-file)).

**A clang-built exe, for debugging and modding** (non-matching, never compared): `tools/modern.py --link` compiles `src/` with clang and links it with lld-link into `build/modern/gta_sa.exe`, with a PDB and the D3D9, OpenGL and Vulkan renderers (`--opt` for `-O2`, into `build/modern-opt/`). It needs a matching build first, and LLVM: on Windows llvm.org's installer is enough (no Visual Studio, found in its own folder): the Khronos GL ES, EGL and Vulkan headers are committed in `thirdparty/`, and Vulkan's shaders want the Vulkan SDK's glslc (or a SPIR-V table made elsewhere) ([ide/README.md](ide/README.md#on-windows-with-llvms-installer-4713)). On Linux, the devenv's clang with `lld-link`.

**A PDB for the original exe, to step through this source on it** (opt-in, never part of the matching build or the gates): `tools/build.py --pdb` (after a matching build) compiles every unit again with `/Z7` (the game's, RenderWare's and the libraries'), each precompiled header made with it too, into `build/pdb/`, with its own cache, and links them from the same response file. It writes `build/pdb/gta_sa.pdb`, with types, line numbers, parameters and stack locals, and `build/pdb/gta_sa.exe`, which has to be the compact exe byte for byte (its sha256 is checked), so the PDB describes the original compact exe at its own addresses. The compact exe's debug directory is zeroed, as the original's is, so nothing names the PDB: load it by hand.

- **IDA**: File > Load file > PDB file..., pick `gta_sa.pdb`, address 0x400000.
- **x32dbg**: `symload gta_sa, C:\path\to\gta_sa.pdb, 1` in its command bar (the last argument skips the check against the exe's missing record).
- **WinDbg**: put it next to the exe as `gta_sa.pdb` (or in a folder on the symbol path), then `.reload /f /i gta_sa.exe` (`/i` takes a PDB that nothing names or that doesn't match), and `lm v m gta_sa` to check what was loaded.

What was checked here, under wine: VS.NET 2002's DIA (`msdia20.dll`) and its debug helper library (`dbghelp.dll`) load it at 0x400000 and give each function's lines, parameters and locals at the compact exe's addresses, and Wine's `dbghelp` finds it next to the compact exe by name. The three debuggers' steps above are their usual ones, not tried here.

Its source paths are where `build.py` compiled them (`Z:\...` under wine): point the debugger's source path at your checkout. Locals that `cl` keeps in registers at `/O2` aren't described; parameters and stack locals are. More on what it holds and why some objects are reordered: [docs/decompiling.md](docs/decompiling.md#a-pdb-for-the-compact-exe-buildpy---pdb).

`tools/check-relocation.py` proves the game can move, and `tools/playtest.py` plays a build with scripted keys. Check what it shows: a byte match can't tell whether moved code still works, and a build can look fine with no faults.

## Linux port

`port/linux/` builds the PC game as a native Linux program, `gta_sa`, with CMake: the same `src/`, PC's code and PC's visuals, with Android's GL ES 2 renderer (RWMBR) and an OpenAL sound device in place of Direct3D 9 and DirectSound, and SDL2 for the window, keys, mouse and pads. It's a non-matching build, separate from the exes above, and nothing in it changes them. i386 is the main target; x86-64 builds too. CI builds both on each pull request that touches `port/` or `src/` (`.github/workflows/linux-port.yml`).

**What you need:** your own copy of the game (1.0, the Windows install's folder: `models/gta3.img`, `data/gta.dat`, `audio/`, `movies/` ...). Nothing of the game is downloaded or committed. To build: clang with multilib, CMake, pkg-config, the RenderWare SDK headers from `deps/` (any of the [three ways](#2-the-toolchain-in-deps-one-of-three-ways) gives them), and SDL2, GL ES 2 through EGL (Mesa, or your GPU's 32-bit driver), OpenAL Soft, libvorbis and FFmpeg, all 32-bit for i386.

**Build**, in the nix shell (it fetches the 32-bit toolchain and libraries; `--arg x64 true` and `-DGTASA_PORT_ARCH=x86_64` for x86-64):

```sh
nix-shell nix/linux-port-shell.nix --run 'cmake -S port/linux -B build/linux && cmake --build build/linux'
```

or with your distribution's packages, for example on Debian or Ubuntu (Fedora's and Arch's are in [docs/linux-port.md#dependencies](docs/linux-port.md#dependencies)):

```sh
sudo dpkg --add-architecture i386 && sudo apt update
sudo apt install gcc-multilib g++-multilib clang cmake pkg-config libsdl2-dev:i386 libgles-dev:i386 libegl-dev:i386 \
  libgl1-mesa-dri:i386 libopenal-dev:i386 libvorbis-dev:i386 libogg-dev:i386 libavcodec-dev:i386 libavformat-dev:i386 \
  libswscale-dev:i386
sudo apt install libvulkan-dev:i386 libshaderc-dev:i386 mesa-vulkan-drivers:i386   # the Vulkan renderer (optional)
export CC=clang CXX=clang++ PKG_CONFIG_LIBDIR=/usr/lib/i386-linux-gnu/pkgconfig:/usr/share/pkgconfig
cmake -S port/linux -B build/linux && cmake --build build/linux
```

For x86-64, the same packages without `:i386` (and `g++` for the multilib compilers), no `PKG_CONFIG_LIBDIR`, and `-DGTASA_PORT_ARCH=x86_64`; CI builds both ways from a clean Ubuntu 24.04.

clang is the port's compiler (gcc refuses some of the game's templates). The configure step says which window layer, renderer, audio, user tracks and movies it found; without one it falls back to a null one (`-DGTASA_PORT_WINDOW=headless` builds with no window at all, for tests).

**Run:** `build/linux/gta_sa --data <the game's folder>` (or `GTASA_DATA=<folder>`, or start it in that folder; the folder is remembered). Saves, `gta_sa.set`, `User Tracks/`, the gallery and `settings.ini` (the registry's settings) go in `$XDG_DATA_HOME/gtasa-pc`, by default `~/.local/share/gtasa-pc` (`GTASA_USER_DIR` to choose another), the Linux counterpart of "GTA San Andreas User Files"; PC's saves load as they are. File names are found without case, as on Windows.

- The video modes are PC's list, each a full-screen window at the desktop's resolution with the game scaled to it; `GTASA_PORT_WINDOWED=1` gives a window of the mode's size instead (PC has no windowed mode).
- The menu's frame limiter (Display Setup, Advanced) picks a limit: 25, 30, 60, 90, 120, 140 or 300 fps, or off (uncapped), with every frame evenly spaced. PC's own limiter alternated short and long frames, which made the camera and positional sound jitter (`GTA_FIXES`, #4933, #4939; see the wiki's [Fixes](https://github.com/Almamu/gtasa-pc-matching/wiki/Fixes) page).
- Keyboard and mouse are PC's controls. Pads go through PC's DirectInput code: up to two, any SDL game controller laid out as the PlayStation 2 pad PC's defaults are written for, plugged in or out while the game runs.

**Troubleshooting.** A black window, a "renderer could not start" message or a start that ends at once is almost always a missing **32-bit graphics driver**: the i386 build loads only 32-bit libraries. Every start prints a `diagnostics:` line (the build, SDL's video driver, the renderer and its GPU or why it failed), and `build/linux/gta_sa --diagnose` prints a full report of the system's OpenGL, EGL and Vulkan (paste it into an issue). A renderer that can't start (Vulkan or OpenGL) says exactly why, in a message box too, and the game ends; the next start's selection window shows the reason, so you can pick the other renderer there. The 32-bit drivers: Debian/Ubuntu `libgl1-mesa-dri:i386 libegl-mesa0:i386 mesa-vulkan-drivers:i386`; Fedora `mesa-dri-drivers.i686 mesa-vulkan-drivers.i686`; Arch `lib32-mesa` and `lib32-vulkan-radeon`, `lib32-vulkan-intel` or `lib32-nvidia-utils`; NixOS `hardware.graphics.enable32Bit = true;`. NVIDIA's proprietary driver has its own 32-bit package of the same version. The x86-64 build (`-DGTASA_PORT_ARCH=x86_64`) needs none of them. [docs/linux-port.md#troubleshooting](docs/linux-port.md#troubleshooting) has the details.

**Known gaps** ([#4427](https://github.com/Almamu/gtasa-pc-matching/issues/4427) tracks them): matfx's combined bump-and-environment pass needs a third texture stage the renderer doesn't have yet (no PC surface uses it), the 3D sound levels haven't been compared with Windows', the game has been played through its intro and free roam but not through the missions, and the visuals haven't yet been compared frame by frame with the Windows game. gcc isn't supported. 32-bit libraries are shrinking in every distribution, which is why x86-64 builds too.

[docs/linux-port.md](docs/linux-port.md) has the details: the platform layer, the renderer, audio, input, folders, the x86-64 and arm64 builds, and the CI.

## macOS port

`port/macos/` builds the PC game as a signed `.app` for Apple Silicon and Intel, with the two slices joined into a universal app. The renderer is Metal, and Homebrew's SDL2, OpenAL Soft, FFmpeg, libvorbis and libogg are bundled into the app. The player supplies the game folder; no game assets are included.

On a Mac with Xcode's command line tools and Homebrew:

```sh
brew install cmake pkgconf sdl2 openal-soft ffmpeg libvorbis libogg shaderc spirv-cross
python3 tools/fetch-deps.py
cmake -S port/linux -B build/macos -DCMAKE_BUILD_TYPE=RelWithDebInfo
cmake --build build/macos -j8
build/macos/gtasa-pc.app/Contents/MacOS/gtasa-pc --data "/path/to/GTA San Andreas"
```

CI builds arm64 and x86_64 on macOS runners and joins them. [docs/macos-port.md](docs/macos-port.md) covers the renderer, the bundles, the folder picker and the CI.

## Modding: the symbols file

Every build writes a symbols file next to its exe, from that link's own output, so each build (and each later version of one) says where its own functions and data are: for a modding framework, a debugger or a disassembler (#4750). `tools/linksymbols.py` writes it; nothing needs running by hand.

| Build | Exe | Symbols file | Read from |
|---|---|---|---|
| matching, compact and normal (`build.py`, the IDE's Matching) | `build/gta_sa.exe`, `build/gta_sa_normal.exe` | `build/gta_sa.symbols.txt`, `build/gta_sa_normal.symbols.txt` | LINK's map of that link, with names from `tools/placed.py` and `tools/export-symbols.py` |
| non-matching, LINK 7.0 (`link7.py --nonmatching`) | `build/link7/gta_sa_nonmatching.exe` | `build/link7/gta_sa_nonmatching.symbols.txt` | LINK 7.0's map |
| clang (`modern.py --link`) | `build/modern/gta_sa.exe` (`build/modern-fixes/` with `--fixes`) | `build/modern/gta_sa.symbols.txt` | lld-link's map |
| Linux port, i386 and x86-64 (CMake) | `build/linux/gta_sa`, `build/linux64/gta_sa` | `gta_sa.symbols.txt` next to it | the ELF's symbol table |

The format is one `address name` line a symbol, sorted by address, then, after a tab, the readable name where the linker's name is decorated (when llvm-undname and llvm-cxxfilt are on the PATH or in the devenv). The first line is a comment naming the build:

```
# gta_sa.exe i386 PE, base 0x400000, fixed, sha256 23343eaae1b8ec1091477333cd21c0f59ffcb25fc0e617403c89406379362419
00401000 MD5Init
0053bc80 ?Initialise@CGame@@SA_NPBD@Z	public: static bool __cdecl CGame::Initialise(char const *)
008cd800 ?ms_lodDistScale@CRenderer@@1MA	protected: static float CRenderer::ms_lodDistScale
```

Addresses are where the link put each symbol at the base on that line. `fixed` (the matching exes and `link7.py --nonmatching`'s: no relocations) means the exe is always loaded there, so the address is the address. A `relocatable` exe (the clang one, /DYNAMICBASE) or a `PIE` one (the Linux port, base 0) can be loaded elsewhere: at run time a symbol is at `the module's real base + (address - base)`. Names are the linker's, so they differ between compilers: cl's and clang's decorated names on Windows (`?Initialise@CGame@@SA_NPBD@Z`, a C name without its underscore), Itanium ones in the Linux port (`_ZN5CGame10InitialiseEPKc`), and the asm's Android names where a function is still asm in the matching build. The matching build's file is also exactly the compact exe 1.0's. A symbol one build hasn't got just isn't in its file. Left out, as they aren't names: IDA's placeholders (`sub_`, `unk_`...), names with a `$`, cl's string and float constants, and the linker's own (import tables, absolute symbols). Several names at one address (a constructor's C1 and C2, a folded function) each get a line. If a build can't write its file, it says so and fails.

**Using it from a mod.** A mod reads the file of the build it's loaded into and adds the difference of bases. On Windows (an ASI or a DLL injected into gta_sa.exe):

```c
#include <windows.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

/* resolves a name from the symbols file next to the exe: GetModuleHandle(NULL) is where the exe really is */
void *GameSymbol(const char *path, const char *want)
{
    char line[4096], name[2048];
    unsigned long address, base = 0x400000;
    void *found = NULL;
    FILE *f = fopen(path, "r");
    while (f && !found && fgets(line, sizeof line, f)) {
        char *at = strstr(line, ", base ");
        if (line[0] == '#') { if (at) base = strtoul(at + 7, NULL, 16); continue; }
        if (sscanf(line, "%lx %2047[^\t\n]", &address, name) == 2 && !strcmp(name, want))
            found = (char *)GetModuleHandleA(NULL) + (address - base);
    }
    if (f) fclose(f);
    return found;
}

void ModInit(void)   /* from DllMain's DLL_PROCESS_ATTACH, or an ASI loader's entry */
{
    float (*limitRadianAngle)(float) =
        (float (*)(float))GameSymbol("gta_sa.symbols.txt", "?LimitRadianAngle@CGeneral@@SAMM@Z");
    float *lodDistScale = GameSymbol("gta_sa.symbols.txt", "?ms_lodDistScale@CRenderer@@1MA");
    /* limitRadianAngle(7.0f) is 0.716815, *lodDistScale 1.2 */
}
```

On Linux, the same function with the main program's load bias from `dl_iterate_phdr` (its first entry) in place of `GetModuleHandleA(NULL)`, and the Itanium name (`_ZN8CGeneral16LimitRadianAngleEf`), in a library given to the game with `LD_PRELOAD`: [docs/linux-port.md](docs/linux-port.md#modding-the-symbols-file) has it whole.

**Other tools.** The same file loads into:

- **IDA**: in the Python bar (`File > Script command`), `import ida_name; [ida_name.set_name(int(a, 16), n, ida_name.SN_NOCHECK | ida_name.SN_NOWARN | ida_name.SN_FORCE) for a, n in (l.split()[:2] for l in open(r"build/gta_sa.symbols.txt") if not l.startswith("#"))]` (give the file's full path; SN_FORCE adds a suffix to the few statics that share a name).
- **Ghidra**: its `ImportSymbolsScript.py` (Script Manager) reads `name address [f|l]`, the other column order: `tools/export-symbols.py --format ghidra` writes that for the matching build, to `build/gta_sa.symbols.ghidra.txt`, `f` for functions.
- **x64dbg**: `tools/export-symbols.py --format x64dbg` writes a script of `lbl` commands, `build/gta_sa.symbols.x64dbg.txt`, for its Script tab (load, then run) with gta_sa.exe loaded.

`tools/export-symbols.py` writes the matching build's names from its link, after `tools/build.py` (to `build/gta_sa.symbols.config.txt`; `--demangle` adds the readable column, `--literals` the string and float constants). The clang exe has a PDB too (`build/modern/gta_sa.pdb`), with types, statics and line numbers.

## Release history

| Version | Highlights | Notes |
|---|---|---|
| 27.0 | Launcher redesign, PC keyboard and mouse touch controls, cheat menu, F9 screen recorder, crash diagnostics, Discord cards | [RELEASE-27.0.md](RELEASE-27.0.md) |
| 26.1.2 | Yellow contextual button labels removed | [26.1.2 release](https://github.com/Morethy/gtasa-android-touch/releases/tag/26.1.2) |
| 26.1.1 | Context-aware touch controls, held inputs across state changes, pause map detection, HUD radar waypoint taps removed | [26.1.1 release](https://github.com/Morethy/gtasa-android-touch/releases/tag/26.1.1) |
| 26.1.0 | Gamepad button concept, icon faces and D-pad, grid toggle removed, new version scheme | [26.1.0 preview](https://github.com/Morethy/gtasa-android-touch/releases/tag/26.1.0) |
| 1.1.2 | Joystick base at the touch point, layout editor, flat touch controls | [1.1.2 release](https://github.com/Morethy/gtasa-android-touch/releases/tag/1.1.2) |
| 1.1.1 | Joystick covers its screen half, portrait-safe defaults, tap tolerance | Included in 1.1.2 |
| 1.1.0 | Flat touch controls and layout editor | Included in 1.1.2 |
| 1.0.6 | User Track Player, Shadows setting, saves in the game folder | [RELEASE-1.0.6.md](RELEASE-1.0.6.md) |
| 1.0.5 | Official Discord, drag camera | [RELEASE-1.0.5.md](RELEASE-1.0.5.md) |
| 1.0.4 | Drag camera, conversations, resume fix, every mission | [RELEASE-1.0.4.md](RELEASE-1.0.4.md) |
| 1.0.3 | Mission retry and skip | [RELEASE-1.0.3.md](RELEASE-1.0.3.md) |
| 1.0.2 | Modloader port, stage 1 | [RELEASE-1.0.2.md](RELEASE-1.0.2.md) |
| 1.0.1 | Folder picker and automatic game-folder detection | [RELEASE-1.0.1.md](RELEASE-1.0.1.md) |
| 1.0 | First Android release | [RELEASE-1.0.md](RELEASE-1.0.md) |

[port/android/README.md](port/android/README.md) has the longer release history and the full port documentation.

## Contributing

The decompilation code is split into chunks, each a [GitHub issue](https://github.com/Almamu/gtasa-pc-matching/issues?q=is%3Aopen%20is%3Aissue%20label%3Adecomp-chunk) listing its functions, which you claim by commenting. See [CONTRIBUTING.md](CONTRIBUTING.md), [docs/workflow.md](docs/workflow.md) and [docs/decompiling.md](docs/decompiling.md). If you're working with an agent, start with [docs/contributing-with-agents.md](docs/contributing-with-agents.md) and the `match-chunk` skill.

Code and data may only be copied from the Android decompilation (`../gtasa-android`) and its migrated IDA database, and that's a different compiler and build, so check it against this binary. Everything else comes from reversing it. Don't look at other GTA decompilations or reimplementations.

## AI-assisted decompilation

A large part of this project's work (the tools, the decompilation setup and the decompiled code) has been done with AI coding agents (Claude Code), under human supervision and review. That's the main way the project makes progress and it's expected to stay that way. What follows from it:

- **Nothing is trusted on the AI's say-so.** A function counts as decompiled only when a clean build rebuilds the executable byte-identical with it, whoever (or whatever) wrote it.
- **Contributions from AI-assisted work are welcome**, including with your own AI tooling, as long as they meet the same standard: the executable stays byte-identical, and nothing is presented as more certain than it is. [CONTRIBUTING.md](CONTRIBUTING.md) and [docs/decompiling.md](docs/decompiling.md) are written so that a fresh agent session (or a person) has the context it needs.
- **Names stay honest.** A placeholder (`sub_7A71CB`, `unk_8D6410`, `m_04`) is a valid name. Replace it only when the meaning is clear; an invented name is worse than a placeholder.
- **People make the calls that matter:** what gets merged, how the project is organised, and any judgement that isn't mechanical verification.

If that makes this a project you'd rather not contribute to, that's a reasonable position; just know it going in.

## Licence

This project's own work (the decompiled source in `src/`, the tools, the build files and the documentation) is free software under the [GNU General Public License, version 3](LICENSE) or (at your option) any later version.

It doesn't cover, and nothing here grants any right to:

- **The game.** *Grand Theft Auto: San Andreas* and its executables, data and assets belong to Rockstar Games and Take-Two Interactive. None of the game's files are in this repository; you need your own copy to play what you build.
- **Third-party libraries in `thirdparty/`.** zlib, libpng and libjpeg are their original releases under their own licences, kept with them.
- **The toolchain.** What goes in `deps/` (VS.NET 2002's and VC6's compilers, the DirectX, RenderWare, QuickTime, Windows Media, Ogg Vorbis and EAX SDKs) belongs to its publishers and is under their terms; it's used only to build.

The Android port also uses SDL2, OpenAL Soft, libogg and libvorbis under their own licences. The PC matching decompilation this port is built on is [Almamu/gtasa-pc-matching](https://github.com/Almamu/gtasa-pc-matching).

This is an unofficial fan project, not affiliated with or endorsed by Rockstar Games, Take-Two Interactive or any of those publishers.
