# DG 3D Viewer

Android-first, offline-capable 3D model viewer. This repository is independent from DG-AUTOMATION and the existing DG CAD Viewer.

## Phase 1
- Filament real-time 3D renderer for GLB / glTF.
- Offline OBJ and STL adapters convert mesh geometry into temporary glTF 2.0 binary.
- Touch camera: orbit, pan and pinch zoom.
- Fit All / reset camera.
- Open through Android file picker and Android share intents.
- Processing is local on the phone; no conversion server is required.

## Phase 1 limitations
- glTF JSON supports embedded data-URI resources. External .bin and texture sibling files are not yet resolved; use GLB for self-contained files.
- OBJ geometry is imported; MTL materials and external textures are not yet imported.
- STL geometry only; STL has no standard material or texture data.
- Additional formats are not marked supported until device-level tests pass.

## Build
Open in Android Studio or run ./gradlew assembleDebug. GitHub Actions builds and uploads the debug APK on every push to main.
