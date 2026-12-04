# OCCT Android integration spike

This isolated native build validates the STEP/IGES kernel before it is linked into the APK.

- Kernel: Open CASCADE Technology **V8_0_2** (pinned tag).
- Target: Android **arm64-v8a**, API 26, NDK 27.2.12479018.
- Toolkits requested: `TKXDESTEP` and `TKXDEIGES`, with their transitive dependencies.
- Reader API intended for the JNI bridge: `STEPCAFControl_Reader` and `IGESCAFControl_Reader`.
- XDE document model is required to preserve component names, colors and assembly hierarchy.
- Libraries are built shared, not statically linked, to avoid introducing static-linking complications. The OCCT LGPL 2.1 license and exception notices are included with the build artifact.

This is a build feasibility stage only. It does not yet add STEP/IGES to the Android file picker or claim that files can be opened in DG 3D Viewer. Integration will follow only after the Android toolchain build succeeds and the produced libraries and dependency closure are inspected.

## Why this is separate from the APK build

OCCT is a substantial native CAD kernel. Building it in a separate workflow prevents every normal Android APK build from recompiling the CAD kernel and makes ABI, size and licensing review explicit.

Official build guidance:
- https://github.com/Open-Cascade-SAS/OCCT/blob/V8_0_2/dox/build/build_occt/building_occt.md
- https://developer.android.com/ndk/guides/cmake
