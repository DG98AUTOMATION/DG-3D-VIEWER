# Architecture

## Application layers
- Android UI: file picker, Android share intents, viewport controls.
- File access: Android Storage Access Framework and ContentResolver; treat incoming files as content URIs, never assume raw filesystem paths.
- Renderer: Filament real-time GPU rendering and camera manipulation.
- Format adapters: GLB / glTF native gltfio path; OBJ / STL offline geometry conversion to GLB.
- Reader failures are reported to the UI rather than silently presenting an empty viewport.

## Engine selection
Filament is the rendering engine for the first Android milestone. Its Android sample app uses ModelViewer and a camera manipulator for orbit, pan and pinch zoom. Additional CAD readers will be evaluated independently.
