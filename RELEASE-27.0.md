# GTA SA Port 27.0

GTA SA Port 27.0 is the Android arm64 release that follows 26.1.2. It includes the changes built as 26.1.3 through 26.1.8.

Version 27.0 uses versionCode 27000001. It installs over 26.1.x with the same signing key. Save files, settings, mods, and user tracks keep their locations.

## Download

- APK: `GTA-SA-Port-poarthy-27.0.apk`
- Version: 27.0 (versionCode 27000001)
- Requirements: Android 7.0 (API 24) or newer, arm64-v8a, OpenGL ES 2, and your own PC copy of GTA San Andreas 1.0.

The GitHub release for 27.0 lists the APK size, SHA-256 hash, build run, and download link.

## New features

### Optional in-game cheat menu

- The Display tab has a **Cheat menu** switch. When it is on, the game shows a **Cheats** button. The native layer enforces the same switch, so cheats stay off when the launcher switch is off.
- The menu is an overlay that runs without pausing the game. It has four tabs: Player, Vehicle, Weapons, and World.
- Player cheats: God mode, max health and armor, health cap 200, infinite sprint, never wanted, no fall or drown, run speed (Normal, Fast, Very fast), jetpack, freeze position, health pickup, and Add $100,000.
- Vehicle cheats: spawn vehicles from Sports, Sedans, Off-road, Bikes, and Air & sea classes; repair vehicle; flip upright; lock or unlock doors; unbreakable car; speed boost; hydraulic jump; fly cars; change vehicle color; delete the spawned vehicle.
- Weapon cheats: add individual weapons such as AK-47, M4, MP5, Desert Eagle, Shotgun, Sniper Rifle, Minigun, and Rocket Launcher; All weapons; Full kit; Starter kit; Max weapon skill; Infinite ammo; No reload; Rapid fire; Explosive bullets; Super punch.
- World cheats: weather (Auto, Extra sunny, Sunny, Cloudy, Rain, Storm, Foggy, Sandstorm); time (Dawn, Noon, Dusk, Midnight); wanted level controls; population and traffic density (Off, Low, Normal, High); Clear traffic; Riot mode; Show map icons; game speed (0.5x, 1x, 2x); Reset all.
- Cheats reset on New Game and after loading a save. Saved cheat side effects are cleaned after a load.
- Fixed the cheat trigger staying disabled after it appeared, the cheat tick's game state declaration, the model id include, and the weapon pointer use in the cheat tools.

### F9 screen recorder

- Press F9 in game to start or stop a recording. You can also add an F9 touch button in the layout editor.
- The recorder copies the game back buffer with the Android hardware encoder and saves an MP4 file to `GTA-SA/Recordings`. A red **REC** badge appears on screen while recording and is not included in the video.
- The recording uses the game's display resolution by default. When the device encoder rejects a chosen size or frame rate, the recorder uses a smaller size or lower rate and tells you what it used.
- Video codec choices: Auto (HEVC when supported, with H.264 fallback) and H.264.
- Recording size: 100%, 75%, 50%, or 25% of the game's display resolution.
- Frame rate: 60, 30, or 24 fps.
- Video quality: Data saver (50% bitrate), Balanced (100%), High (150%), or Maximum (200%).
- Audio: game sound is recorded by default. The recorder taps OpenAL's final mixed output and encodes it as AAC on the recorder worker thread, muxed into the same MP4. The microphone is not used. Sound is recorded only when game **Sound** is on. Audio quality choices: Auto (128 kbps stereo, 64 kbps mono), 64, 96, 128, or 192 kbps.
- Long recordings split into a new file at 4 GB or 2 GB by default. **Stop after** can be Off, 1, 5, 10, 30, or 60 minutes.
- Recording stops on app pause, stops cleanly when free storage is low, and uses bounded stop and finalize timeouts so the UI does not hang.
- The top navigation **Recorder** item opens the recorder settings dialog. It has **Reset to defaults** and saves changes for the next recording.
- Fixed the EGLBoolean type in the recorder fence callback and added the storage permission flow for Android 10 (API 29) and older.

### Redesigned launcher

- New shell with a snow scene, city skyline, palm trees, dark gray gradient palette, Passion One Black title, bundled Inter and JetBrains Mono fonts, custom icons, filled button tiers, and a new Play screen. The snow scene has moving snow only; the static scene dots are gone.
- New navigation: top bar for Community, Display, Graphics, Audio, and Recorder; bottom bar for Game files, Saves and music, and Touch controls.
- Settings pages use compact two-column layouts. The settings keep their earlier controls.
- Buttons no longer draw outlines. Five fill tiers use separate lightness and text brightness, with text contrast at 4.5:1 or more.
- Arrow icons are centered, and the old mouse body decoration is removed. Touch keys and the joystick use the neutral launcher theme.
- Community tab shows the new official **Parethy** Discord server, with a large round server picture and **Join server** action. A **BASED ON** link credits **GTA SA Ports** by Yexclsv, the original port, with its own round picture and **Visit original server** action. Both pictures are embedded in the APK and centered in their circles. **Copy log (port.log)** sits below the credit card.
- The launcher's About support text and the Discord fallback message now show the Parethy invite.
- Fixed launcher startup flash, cutout strip, fullscreen setup before the decor view, and dialog bounds and header cleanup.
- Reduced launcher redraw work: cached shell, backdrop, and tab layers; an in-window dialog overlay; skipped backdrop pixels hidden under dialogs; removed redundant full-screen overdraw; avoided GPU clip paths for control ripples; and cut synchronous logging and transitions. The Play spinner now stops when the launcher is hidden.
- Fixed stuck press highlights while scrolling dialogs, handled press touches directly, and cancelled press ripples hidden behind dialogs or scroll gestures.

### PC keyboard and mouse touch controls

- The PlayStation-style overlay is replaced by on-screen PC keyboard and mouse buttons. Each button sends a real PC key, mouse button (LMB, RMB, MMB), or mouse wheel action to the game.
- Buttons show only in the situations they are assigned to: On foot, Driving, Car with hydraulics, Menu, Map, Cutscene, and Conversation.
- The default layout includes a joystick for movement and steering, plus PC keys and mouse actions for on-foot play, driving, menus, the map, cutscenes, conversations, and hydraulics. It uses a toggle-mode RMB button. The layout editor can add any PC key, mouse button, or wheel action, including F9 for the recorder.
- Layout editor: drag to move, drag a corner to resize, grid snap, Undo and Redo, and Props for Name, Size, Opacity, Mode (Hold or Toggle), and Show in situations. It can Duplicate or Delete a button, add buttons from Keyboard, Navigation & Numpad and Mouse tabs, and add or move the optional joystick. The joystick stays square when resized.
- Fixed buttons added from the Add screen losing their ids and vanishing after save. New buttons get ids at creation, saved entries with empty or duplicate ids are repaired on load, and the success toast shows only after the save is confirmed.
- Fixed mouse button drags that could turn the camera.

### Aiming and mission card

- Added **Gyro aiming** with a launcher switch, separate horizontal and vertical sensitivity, and invert switches. It is off by default. It turns the camera only while aiming, such as holding R1 on foot or in a drive-by, or using a scoped or first-person weapon.
- R3 is hidden in vehicles where it has no action. It appears for side jobs (Taxi, Paramedic, Firefighter, Vigilante, Burglary, Freight, Pimping, and Bike Courier), hydraulic suspension, retractable landing gear, and Cropduster or Stuntplane controls.
- Mission failed is now a non-modal card in the game window. It slides and fades in at the top right, closes after 10 seconds with a progress bar, and offers Retry, Skip mission when allowed, and Not now. Touches outside the card go to the game.
- The in-game FPS counter uses the neutral launcher theme.

### Crash diagnostics

- Native crashes now write a report to `<game folder>/port.log` on Android (on `/sdcard` by default) and to `crash.log` and stderr on desktop builds. The report includes the signal, fault address, device and hardware details, runtime state, registers, a stack trace with module offsets, and executable mappings. The Android writer uses async-signal-safe writes.
- Added a Java crash handler for the launcher and game activities. Java crashes append the exception, stack trace, device, memory, and launcher settings to the same `port.log`.
- `port.log` now records the port version in the build line.

## Bug fixes and small changes

- Fixed launcher startup and fullscreen failures listed above.
- Fixed the touch layout save bug and the empty ids already in saved layouts.
- Fixed recorder encoder setup and audio/video muxing issues listed above.
- Fixed cheat trigger, cheat tick, and cheat tool issues listed above.
- Replaced the mission failed prompt with the new card, with automatic close and outside-touch pass through.
- Fixed Discord server pictures so the full square picture fits in the circular badge instead of showing a zoomed crop.
- Community server cards use one reusable view with round pictures, accent rings, adaptive height, wrapped subtitles, content descriptions, and focus and press states.
- Added launcher performance instrumentation during development and removed the dead performance accessors. Unused trial layer and ripple changes were reverted; the launcher keeps the cached shell, in-window dialogs, and simpler ripple path.
- Removed the temporary debug self-test code and debug APK build before this release.

## Version and compatibility

- Version: 27.0
- versionCode: 27000001
- APK name: `GTA-SA-Port-poarthy-27.0.apk`
- Signing key: same release key as 26.1.x. Install over 26.1.x without uninstalling.
- Save files and settings stay in `<game folder>/user`; user tracks stay in `<game folder>/user/User Tracks`; recordings go to `GTA-SA/Recordings`.
- Requirements: Android 7.0 (API 24) or newer, arm64-v8a, OpenGL ES 2, and your own PC GTA San Andreas 1.0 files. The APK contains no game assets.

## Install

1. Copy your PC GTA San Andreas 1.0 folder to `/storage/emulated/0/GTA-SA/` or pick another folder in the launcher.
2. Install `GTA-SA-Port-poarthy-27.0.apk` over your current 26.1.x build.
3. Open **GTA SA Port**, grant **All files access** when asked, and tap **PLAY**.
4. Optional: open **Display** and turn on **Cheat menu**; open **Recorder** to change F9 recorder settings; open **Community** for the Parethy and GTA SA Ports Discord links.

## Notes and limits

- Screen recording uses the phone's hardware encoder. A device without a supported encoder shows a message and does not record. The microphone is not recorded.
- Cheats are off by default and reset on New Game and after loading a save.
- The game still has no Vulkan renderer, modloader, or Windows `.asi` and CLEO support. Native arm64 plugins with an `InitializeASI` export load as before.
- The default touch layout is for landscape phones. Use **Edit Layout** for other screens.
- Back up saves. This is a hobby port with no warranty.
