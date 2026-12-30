# Kapi-Kluska Infernal Wave — Unity 3D / Windows `.exe` Port Guide

This repository builds and runs as a **native Android APK** (Kotlin + OpenGL ES 3.0 + Jetpack Compose). Because this cloud build environment cannot run the Unity Editor or compile Windows `.exe` binaries, use this guide when porting the exact same game architecture to **Unity 6 (C#)** for **Windows x64 `.exe`** and **Unity Android `.apk`**.

## 1. Retro 480x270 Rendering Pipeline
- **Create RenderTexture**: `480 × 270`, `FilterMode.Point`, `AntiAliasing = 1`, `Depth Buffer = 16-bit`.
- **Main Camera**: Output to the `480×270` RenderTexture, clear flags `Solid Color` (`#000000`), `FOV` linked to settings (`70°–115°`).
- **Fullscreen Display**: Render the RenderTexture on a UI `RawImage` spanning the screen (`Canvas Scaler` → `Scale With Screen Size`).
- **Atmosphere**: Disable `Ambient Light` (Environment Lighting Intensity = `0`), enable `Exponential Squared` black fog with density `0.052f`.
- **Point-Light Budget**: Limit real-time dynamic lights to `20` prioritized slots (Player hand, Squid weak-point crystals, Homing daggers, active red gems, and ~20% of Spray daggers). Use `Emissive` unlit/standard materials for all glowing silhouettes.

## 2. Physics & Weapon Exact Values (Match Kotlin Core)
- **Arena**: Flat cylinder, `radius = 24 m`, death void threshold `Y < -6.5 m`.
- **Frame Clamp**: `float dt = Mathf.Min(Time.deltaTime, 0.05f);`
- **Quake Movement**:
  - Ground friction `7.8f`, ground accel `11.5f`, max ground wish speed `11.4f`.
  - Air accel `14.2f`, air wish speed clamp `2.8f`, gravity `24.0f`, jump velocity `9.4f`.
  - Jump buffer `0.12f`, coyote time `0.085f`.
- **Dagger Jump**: When firing Shotgun downward (`Vector3.Dot(lookDir, Vector3.down) > 0.42f`), add upward impulse `11.8f + dotDown * 4.5f` and horizontal recoil opposite `lookDir`.
- **Power Tiers**:
  - Tier 1 (Start): `20/s` Spray, `10` Shotgun, Homing locked.
  - Tier 2 (`10` gems): `20/s` Spray, `20` Shotgun, Homing locked.
  - Tier 3 (`70` gems): `40/s` Spray, `40` Shotgun, Homing unlocked (`charges = 0`).
  - Tier 4 (`150` unspent Homing charges after Tier 3): `100/s` Spray, `60` Shotgun, Homing unlocked (`charges = 0`).
  - Tier-up hitstop: `Time.timeScale = 0.22f` for `0.24s` real time.
- **Gem Magnet Rule**: Gems attract toward player **only while NOT firing** (`gemMagnetLockout = 0.22s` after any LMB/Fire input). Shotgun adds radial push inside forward cone.

## 3. Object Pools & Swept Hits
Pre-allocate fixed arrays at `Awake()`:
- Daggers: `260`
- FX Sparks: `200`
- Gems: `140`
- Squids: `8`, Skull I: `80`, Skull II: `40`, Centipedes: `4 × 14` segments (ring buffer length `220`), Spiders: `26`, Eggs: `16`.
- Hit detection: Use `Physics.Linecast` or manual segment-to-sphere check from `prevPos` to `nextPos` each frame to prevent tunneling at 100/s.

## 4. Input System Bindings (Unity New Input System)
- **Keyboard + Mouse**: `WASD` move, `Space` jump, `LMB` tap Shotgun / hold (`>0.11s`) Spray, `RMB`/`E`/`Shift` Homing, `R` instant restart, `Esc`/`P` pause. Lock cursor via `Cursor.lockState = CursorLockMode.Locked`.
- **Gamepad**: Left Stick move, Right Stick look, `RT`/`R1` fire, `LT`/`L1`/`X` homing, `A` jump, `B`/`Y` restart, `Start` pause.
- **Android Touch**: Isolated pointer ID zones mirroring `TouchControlsOverlay.kt` with presets (`Standard`, `Left-Handed`, `Compact`, `Wide`), scale, opacity, and visibility mode (`Auto` / `Always` / `Hidden`).

## 5. Building Windows `.exe` & Android `.apk` in Unity
1. Create a new **Unity 6 URP 3D** project and name it `Kapi-Kluska Infernal Wave`.
2. **Project Settings → Player**:
   - **Windows**: Fullscreen Window (`1280×720` default), Architecture `x86_64`, Scripting Backend `IL2CPP`.
   - **Android**: Orientation `Landscape Left/Right` (`Auto Rotation`), Minimum API `24`, Graphics API `OpenGLES3` / `Vulkan`, Package Name `com.aistudio.infernalwave.kpklsk`.
3. **File → Build Profiles**:
   - Select **Windows** → `Build` → outputs standalone `Kapi-Kluska Infernal Wave.exe`.
   - Select **Android** → `Build` → outputs `Kapi-Kluska-Infernal-Wave.apk`.

## 6. Deterministic Spawn Timeline Reference
See `app/src/main/java/com/example/game/engine/SpawnDirector.kt` for the exact 2-minute escalating `SpawnEvent[]` array and endless loop wave formulas.
