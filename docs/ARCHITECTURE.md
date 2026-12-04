# Architecture

## Application layers

- Android UI: file picker, Android share intents, recent-file list, viewport controls.
- File access: Android Storage Access Framework and ContentResolver. Treat incoming files as content URIs; never assume a raw filesystem path.
- Renderer: isolated adapter interface, with GPU rendering and camera controls owned by the viewer layer.
- Format readers: independent adapters so a parser crash or unsupported format cannot take down the app.
- Native engines: JNI modules only where a format reader requires native code.

## Planned engine strategy

1. GLB/glTF, OBJ and STL as the first tested formats.
2. Evaluate Assimp for additional mesh formats and Open CASCADE for STEP/IGES/BREP.
3. Evaluate IFC reader portability on Android before committing to an implementation.
4. Proprietary CAD formats require licensing and SDK feasibility checks.

No format is marked supported until there is a device-level import and rendering test.
