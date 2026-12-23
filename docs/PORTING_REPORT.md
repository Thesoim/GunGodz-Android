# Gun Godz – Android port: status report (v1.0.0, The Soim)

## What the supplied project actually is
`gungodz.zip` is a **PortMaster** package (Linux handhelds), not engine source.
- Engine: **GameMaker Studio 1.4.x** (`game.droid`, bytecode 17, VM mode, runner "YoYo Games Android Runner V0.1").
- `game.port` is an Android-style archive holding the **original Android runner `libyoyo.so`** (arm64-v8a + armeabi-v7a),
  `libc++_shared.so`, `assets/game.droid` and 10 `.ogg` tracks. `gmloader-next` only emulated the missing Java side on Linux.
- `game.droid` does **not** contain the real textures: all 825 texture pages were replaced by 2x1 placeholder PNGs, and the real pixels
  live in `saves/textures/N.pvr` (ASTC 4x4, PVR3 container) which gmloader swapped in at run time. (Revision 1-3 wrongly treated these
  as a disposable cache and dropped them; that was the cause of the red/white vertical stripes and solid-colour blocks.)

So a real Android port = the original runner + game data + a real Java host. That is what this project is. It is not a wrapper/emulator.

## What was done
- Gradle project (`thesoim.gungodz`, 1.0.0, minSdk 21, ABIs arm64-v8a + armeabi-v7a, sensor-landscape, cutout `shortEdges`).
- Original `game.droid`, all `.ogg`, `libyoyo.so`, `libc++_shared.so` copied byte-for-byte (APK keeps them uncompressed).
- `com.yoyogames.runner.RunnerJNILib`: the Java half libyoyo.so expects. **All 72 static callback names and their JNI signatures were
  recovered from libyoyo.so** by decoding its `adrp/add` string references (no guessing of names). Unused GameMaker services are no-ops.
- `MainActivity`: GLES2 surface (RGBA8888, 24-bit depth, 8-bit stencil), `Startup` on first GL context, `Process` per frame,
  `Pause`/`Resume` forwarded on the GL thread, EGL context preserved across pause, immersive mode, cutout-safe layout.
- `OverlayView`: menu overlay (Telegram badge top-left, "Port By: The Soim" bottom-left, "Release: v1.0.0" bottom-right,
  SETTINGS and PORT CREDITS buttons), pixel-art virtual stick + buttons with per-pointer binding (multi-touch), move/resize/opacity
  settings persisted in SharedPreferences. Telegram opens `tg://resolve?domain=thesoim`, falling back to https://t.me/thesoim.
- Gamepad (wired/Bluetooth): D-pad / left stick = WASD, right stick = cursor, A/R1/R2/RT = fire, B/L1/L2/LT = shank, X/Y = Q/E,
  Start = Enter, Select/Back = Esc (same mapping as the original PortMaster `.gptk`). Touch controls hide while a pad is in use.

## NOT verified / NOT done – read before building
1. **Nothing was built or run.** This sandbox has no Android SDK/NDK/Gradle and no network. Java was syntax-checked with javac
   (no syntax errors found), but full compilation against the Android SDK was not possible. No on-device test was performed
   (touch, gamepad, audio, lighting, performance, lifecycle are all untested).
2. **Native signatures (decoded from libyoyo.so's AArch64 code, revision 2).** Startup = 3 strings + 1 int; Process = 4 ints + 4 floats
   (no Activity object); TouchEvent = 2 ints + 2 floats; KeyEvent = 4 ints; Pause/Resume = none. Argument *counts and types* are verified.
   The *meaning/order* of Startup's three strings (apk, save dir, package) and of Process's last two ints is inferred, not proven.
3. **All 71 Java callbacks now use the exact name+signature pairs read from libyoyo.so** (revision 1 had ~15 wrong guesses, e.g.
   `AchievementEvent`, `ShowMessageAsync`, `HasVsyncHandler`; a single wrong one makes GetStaticMethodID throw NoSuchMethodError inside
   Startup and the app closes immediately - this was the most likely cause of the instant exit reported on first test).
   Still unverified: that the game then runs - no device/emulator was available.
4. **Colour/rendering fix (revision 3).** The supplied PortMaster build ran the game with `force_platform: os_windows` (the data is the
   Windows/Steam build). libyoyo's `os_type` getter (both ABIs) is patched to return 0 = os_windows, exactly what that option did, and the
   GL context is now OpenGL ES 3.0 (ES 2.0 fallback) so non-power-of-two repeat textures are legal. Both are untested on a device.
5. **Menu/gameplay detection without editing the game:** `RoomWatcher` reads libyoyo's exported `Current_Room` from `/proc/self/mem`.
   Rooms (from game.droid): 0 romIntro, 1 menLevelSelect (main menu - Telegram badge/Port By/Release shown only here),
   2 romCredits, 3 menRemap, 4+ levels (touch controls shown only here). Reading `Current_Room` is inferred from the symbol name; if it
   does not behave this way on a device the overlay stays hidden and controls stay off (logcat tag `GunGodz`, "room index = N").
6. Settings / Port Credits are no longer drawn on screen. (superseded in revision 5)
7. **Save/Continue:** the original save mechanism (GML writing to the app files dir) is untouched. No extra Continue system was added
   because it cannot be done safely outside the game's own code.
8. The app process is killed on a real exit (libyoyo has process-global state); this is deliberate, not a crash-hider.

## Build
Open `GunGodz-Android` in Android Studio (Hedgehog+) or run `gradle wrapper && ./gradlew assembleDebug`
(gradle-wrapper.jar is not included: no network here).

## Revision 4 - rendering and controls
- **Textures restored:** a from-scratch ASTC LDR decoder (docs/astc_decoder.py) converted all 825 `.pvr` files (322,545 blocks, 0 undecodable;
  13 void-extent blocks are genuinely magenta in the source data) to PNG, and `assets/game.droid` was rebuilt with those PNGs in the TXTR chunk
  (chunk table, FORM size and all 99 AUDO pointers re-based and re-verified). The original PNGs are not available, so pixels are the
  ASTC-compressed versions the PortMaster build used. Not yet run on a device.
- **Touch controls redesigned** (controls only; game menus untouched). Only real game functions: move (WASD), shoot (cartridge icon),
  shank (knife, Space), previous/next weapon (pistol + chevron, Q/E), pause (Esc). Aiming = touching the free screen area.
  Per-button position (drag), size (SIZE -/+ in edit mode), visibility (Settings switches), global opacity and size, all persisted.
- Tools used: docs/a64_disasm_tool.py, docs/astc_decoder.py.

## Revision 5 - menus, input, settings
Root causes found by decompiling the game's GML bytecode (docs/gm_bytecode_tool.py) and libyoyo.so's input code:
- **Back / keys did nothing.** libyoyo's Android key handler (IO_UpdateM) takes the GameMaker virtual-key from the *unicode* argument of
  `KeyEvent` for ordinary keys (letters must be upper-case ASCII), maps Android BACK to vk_backspace, and needs keycode 109 for Enter.
  Earlier builds passed unicode = 0, so Esc/W/A/S/D/Q/E/Space never reached the game. `MainActivity.keyMap` now translates them.
  The game leaves CREDITS with Esc (`Credits_KeyPress_27`), Android Back now sends that.
- **CREDITS "black screen":** the credits object draws white text starting below the 200 px view and scrolls it up 0.05 px per drawn
  frame (`Credits_Draw_73`), so the first seconds are black by design; it was just impossible to leave. Left unchanged (game content).
- **SETTINGS replaces CONTROLS:** `STRG` "CONTROLS" -> "SETTINGS" (same length), and the first instruction of `RemapButton_Mouse_4`
  (`room_goto(3)`) is replaced by `exit`, so the old remap room is no longer reachable. The tap is intercepted in the overlay
  (`GameLayout`: plate at 108,160, 48x20 in the 320x200 view, letter-boxed like the game) and opens `SettingsActivity`.
  Gamepad-generated clicks are intercepted the same way.
- **Aspect ratio:** the game view is 320x200 (16:10); the side bars are the correct letter-boxing, not a bug. Nothing is stretched or cropped.
- **Settings screen** is drawn with the game's own font (fntS) and gold plate (sprLevelButton) extracted from game.droid.
  Settings: FPS limit (frame pacing in the render loop), render resolution (surface size; touch input is rescaled), show FPS,
  sustained-performance mode (only listed when the device supports it), touch controls on/off, opacity, button size, vibration,
  move/resize buttons, reset, per-button visibility, gamepad aim sensitivity. All persisted; all applied in MainActivity.onResume.
- Main-menu overlay shows the Telegram badge (top-left), "By Port The Soim" (bottom-left) and "v1.0.0" (bottom-right) in the game's font.
- Build check: all 31 classes compile against API stubs (javac, Java 8 level). A real Gradle/Android build and on-device run were not possible here.

## Revision 6 - game speed and HUD overlap (from the latest video)
- Measured in the video: the game ran at ~113-120 logic frames/s. Every room in game.droid has `speed = 0`, and libyoyo then steps the game once per
  Process() call (MainLoop_Process / DoFrameTiming), i.e. at the display refresh rate. On the PortMaster build (60 Hz) that meant 60 steps/s, so a
  120 Hz phone ran the game at twice its speed. Fix: render loop locked to 60 fps by default (30 optional) plus `preferredRefreshRate = 60`.
  Values above 60 are intentionally not offered because they would speed the game up. Do not pass the display refresh to Process(): with a room
  speed of 0 the runner would then throttle itself to 1 frame/s.
- Default touch layout no longer covers the HUD (health bottom-left, ammo bottom-right).

## Revision 7 - camera / movement / touch controls (PUBG style)
Root cause of the camera spinning by itself (found in the game's GML and libyoyo.so, not guessed):
- `Player_Step_0` rotates the player by `(window_mouse_get_x() - window_get_width()/2) / 5` degrees on EVERY step, then calls
  `window_mouse_set(width/2, height/2)` to put the mouse back on the centre. On Android the runner's `GR_Window_Mouse_Set` is an empty
  function (4 bytes: `ret`), so the "mouse" stayed wherever the last touch ended and the camera kept turning every step, even with no finger on the
  screen. Entering a level from a menu click (`LevelButton_Mouse_4` also relies on window_mouse_set) started the level with a big offset = the 180 degree spin.
- Fix: touch never reaches the game as a mouse position in a level any more. The finger movement of the look pointer is converted into a
  mouse offset (`LookMapper`: 0.28 deg/dp x sensitivity, 5 mouse px = 1 deg, sub-pixel carry, max 45 deg/frame) and placed at
  `centre + offset` with a hover event (`TouchEvent` type 4: updates the mouse position, never presses a button) right before each step, and put back on the
  centre right after it. Idle = offset 0 = no rotation. The surface size is forced even so `window_width/2` is exact (an odd width would add 0.1 deg/step).
- Shoot: `mouse_check_button` reads device 0 only, so the fire button (and pad fire) now holds the left button of device 0; its position is overwritten every frame.
- Weapons: the game selects weapons with the number keys 1-4 (or wheel); Q/E do nothing, so the old prev/next buttons were removed and replaced by
  four weapon buttons (keys 1-4). Back = Esc, Enter, letters etc. use the unicode-based key path found earlier.
- Controls: left half = floating stick (WASD, can be switched off), right half = look drag, buttons take priority, multi-touch with one pointer per role.
  Gamepad right stick = look in levels, hover cursor in menus; keyboard and gamepad paths are separate from touch.
- Tests: `docs/tests/ControlTest.java` (49 checks, run against API stubs) covers menu routing, SETTINGS/Telegram, 8 stick directions, release, look deltas,
  two-hand + fire multi-touch, every button, ACTION_CANCEL, idle camera drift = 0, rotation accuracy, spike limit. Not run on a device.
