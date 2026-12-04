# DG 3D Viewer

Android-first, offline-capable 3D model viewer. This repository is independent from DG-AUTOMATION and the existing DG CAD Viewer.

## Implemented
- Filament real-time 3D renderer for GLB / glTF.
- Offline OBJ and STL mesh adapters.
- Phase 2 offline PLY importer (ASCII and binary little / big endian).
- Phase 2 offline 3MF mesh importer.
- Phase 3 initial DAE / COLLADA mesh geometry importer (triangles and polylist).
- Touch camera: orbit, pan and pinch zoom.
- Fit All / reset camera.
- Open through Android file picker and Android share intents.
- File parsing and mesh conversion run locally on the phone; no conversion server is required.

## Known limitations
- glTF JSON supports embedded data-URI resources. For external .bin and texture files, use **MỞ THƯ MỤC GLTF (BIN / TEXTURE)**, select the folder containing the model and its resources, then choose the .gltf file. Relative resource paths are resolved offline; remote and out-of-folder references are rejected.
- OBJ geometry is imported; MTL materials and external textures are not imported.
- STL geometry only.
- PLY vertex positions, optional normals and polygon faces are imported; colors and other attributes are ignored.
- 3MF mesh vertices and triangles are imported; component/build transforms, materials, textures and color groups are not applied.
- DAE / COLLADA initial importer handles triangles and polylist geometry; scene transforms, skins, animations, materials and textures are not applied.
- FBX, STEP / STP, IGES / IGS, BREP and IFC are not implemented. FBX native Assimp integration is under evaluation.
- Additional formats are not considered device-validated until tested with real sample files on Android hardware.

## Build
Open in Android Studio or run `./gradlew assembleDebug`. GitHub Actions builds and uploads the debug APK on every push to main.
