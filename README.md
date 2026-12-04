# DG 3D Viewer

Android-first, offline-capable 3D model viewer. This repository is independent from DG-AUTOMATION and the existing DG CAD Viewer.

## Current status

Initial project scaffold is being established. The first milestone is a buildable Android app with file import, share-intent handling, viewer shell, and CI APK artifacts.

## Planned format roadmap

- First: GLB, glTF, OBJ, STL.
- Next: FBX, DAE, PLY, 3MF.
- CAD: STEP/STP, IGES/IGS, BREP, then IFC after Android compatibility validation.
- Proprietary formats require a separate licensing and SDK feasibility review; they are not claimed as supported until tested.

## Build

Open the project in Android Studio or run `./gradlew assembleDebug`.
