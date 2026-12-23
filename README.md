<div align="center">

<img src="assets/images/cover.jpg" width="640" alt="Gun Godz Android Port">

<img src="assets/branding/gungodz-banner.svg" width="900" alt="Gun Godz Android Port Banner">

# Gun Godz — Android Port

### Native Android port of the Vlambeer classic running the original GameMaker runner on your phone

[![Android](https://img.shields.io/badge/Android-5.0%2B%20%7C%20API%2021%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](#)
[![Version](https://img.shields.io/badge/Version-1.0.7-gold?style=for-the-badge)](#)
[![ABI](https://img.shields.io/badge/ABI-arm64--v8a%20%2F%20armeabi--v7a-blue?style=for-the-badge)](#)
[![Original Game](https://img.shields.io/badge/Original%20Game-Vlambeer-red?style=for-the-badge)](#)
[![Port By](https://img.shields.io/badge/Port%20By-The%20Soim-orange?style=for-the-badge)](https://t.me/thesoim)

</div>

## About the Game

Gun Godz is the fast and brutal first-person shooter from Vlambeer where you fight your way down through a cursed temple filled with cultists and monsters guarding an ancient statue of a god with a gun You descend level by level through dark corridors and deadly rooms using pistols rifles and a knife while every fight pushes you deeper toward the final confrontation This Android port runs the original game data with the original YoYo Games runner so the look the sound and the gameplay stay exactly as the creators intended

## Screenshots

<div align="center">
<img src="assets/images/screenshot-1.png" width="800" alt="Gun Godz gameplay corridor">
<br>
<img src="assets/images/screenshot-2.png" width="800" alt="Gun Godz boss fight">
<br>
<img src="assets/images/screenshot-3.png" width="800" alt="Gun Godz combat against cultists">
</div>

## Features

- Native Android build running the original `libyoyo.so` runner with the original `game.droid` data and music
- Full touch controls with a floating movement stick on the left side and drag-to-look aiming on the right side
- Four dedicated weapon buttons matching the in-game weapon keys 1 to 4 plus fire and knife buttons
- Full multi-touch support so you can move aim and shoot at the same time
- Gamepad support for wired and Bluetooth controllers with separate keyboard and gamepad input paths
- Adjustable settings screen with frame rate limit render resolution touch opacity button size and vibration controls
- Correct 60 FPS game speed on 90 Hz and 120 Hz screens with no stretched image and no cropped HUD
- Built-in menu overlay with Settings and Port Credits and a direct link to the porter Telegram channel

## Controls

| Action | Touch | Gamepad | Keyboard |
|---|---|---|---|
| Move | Left floating stick | Left stick or D-Pad | WASD |
| Look | Drag on the right side | Right stick | Mouse |
| Shoot | Cartridge button | A or R1 or R2 or RT | Left mouse button |
| Knife | Knife button | B or L1 or L2 or LT | Space |
| Weapons 1 to 4 | Four weapon buttons | X and Y | Keys 1 to 4 |
| Pause and Back | Pause button | Start and Select | Esc |

## Installation

1. Download the latest APK from the Releases section of this repository
2. Allow installation from unknown sources if your device asks for it
3. Install the APK and launch Gun Godz from your app drawer
4. Play in landscape orientation for the best experience

## Requirements

- Android 5.0 Lollipop or newer with API 21 or higher
- ARM64 or ARMv7 processor with OpenGL ES 2.0 support
- Around 50 MB of free storage space for the app and its data

## Build from Source

```bash
git clone https://github.com/Thesoim/GunGodz-Android.git
cd GunGodz-Android
./gradlew assembleDebug
```

The debug APK will be created at `app/build/outputs/apk/debug/app-debug.apk` and the release APK at `app/build/outputs/apk/release/app-release.apk` Android Studio Hedgehog or newer is also fully supported

## Project Structure

| Path | Description |
|---|---|
| `app/src/main/java/thesoim/gungodz/` | Android port host touch controls settings and gamepad input |
| `app/src/main/java/com/yoyogames/runner/` | Java bridge expected by the original runner library |
| `app/src/main/assets/` | Original game data `game.droid` and all music tracks |
| `app/src/main/jniLibs/` | Original runner libraries for arm64-v8a and armeabi-v7a |
| `docs/PORTING_REPORT.md` | Full porting report with every revision and known limitation |
| `docs/tests/` | Touch and camera control tests |
| `assets/images/` | Cover art and gameplay screenshots used in this page |

## Technical Notes

This port is not an emulator and not a wrapper The original GameMaker Studio 1.4 runner library and game data are used byte for byte inside a real native Android application with a Java host built from scratch All 72 runner callback names and signatures were recovered directly from the runner binary The missing ASTC textures from the original package were fully decoded and rebuilt into `game.droid` so the game renders with its real pixel art instead of placeholder blocks The camera spinning bug on touch devices was traced to the empty Android mouse-set function in the runner and fixed with a dedicated look mapper that keeps the camera perfectly still when you are not touching the screen

## Credits

- Original game Gun Godz by Vlambeer and Venus Patrol presented by Vlambeer and Venus Patrol
- Android port by The Soim
- Telegram channel https://t.me/thesoim

## License

The original Gun Godz game data and runner libraries belong to their respective owners and are included here for preservation of this fan port only The distribution permission letter from Vlambeer is preserved in `docs/LICENSE.GUNGODZ.txt` and the LLVM libc++ and gmloader notices are kept in the `docs` folder Please support the original creators by owning Gun Godz on Steam
