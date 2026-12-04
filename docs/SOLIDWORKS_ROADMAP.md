# SolidWorks-focused CAD roadmap

## Agreed product scope

DG 3D Viewer remains an Android-only, offline-first viewer. The accepted feature scope is:
- STEP: AP203, AP214 and AP242 where supported by the selected kernel.
- IGES: 5.1 and 5.3 where supported by the selected kernel.
- Native SolidWorks documents: SLDPRT and SLDASM are a required target, but require a separately validated native reader/SDK. They are not implemented by Assimp or by the current application.
- Assembly browser/tree, per-component visibility, basic geometric measurement and section view.

## Kernel strategy

### Open CASCADE Technology (OCCT)
Use OCCT as the first candidate for STEP and IGES. Its XDE document model and STEPCAFControl_Reader / IGESCAFControl_Reader paths are important because plain shape import alone does not preserve the names, colors and assembly organization needed by this product. Triangulate shapes on-device and export to a renderer-friendly representation, or build a dedicated bridge that transfers mesh buffers and component metadata to the Android layer.

OCCT supports Android NDK/CMake builds, but the integration must be tested for the chosen OCCT release, Android ABIs, dependency set, memory footprint and APK size. It is distributed under LGPL 2.1 with the OCCT exception; preserve notices and review distribution obligations before release.

### Assimp
Keep Assimp for mesh-oriented formats (FBX, OBJ, STL, PLY, glTF and others supported by the selected build). Do not use it as a claim of native SLDPRT/SLDASM support.

### Native SLDPRT / SLDASM
Do not promise direct native-file support from an open-source library without demonstrated format coverage. Evaluate a licensed reader such as ODA MCAD SDK, or an officially supported SolidWorks export/conversion pipeline. A commercial SDK must be evaluated for Android runtime availability, offline use, redistribution rights, per-device/user royalties and pricing before adoption. If the SDK is not affordable or Android-compatible, the reliable offline fallback is to export STEP AP242 from SolidWorks.

## Data model required for assembly and inspection

The CAD import bridge must return:
- document metadata and source units;
- a hierarchical component tree with stable IDs and parent-child relationships;
- component names, instance names, visibility and local transforms;
- one or more triangulated meshes per component;
- per-face or per-mesh material/color data when available;
- original geometric measurements when available, otherwise clearly labeled mesh approximations.

Do not flatten the assembly into one mesh: doing so breaks tree selection, visibility toggles and component-level inspection.

## Viewer feature acceptance criteria

1. Assembly tree: expand/collapse nested assemblies; select a node and highlight its geometry.
2. Visibility: hide/show a component or subassembly without re-importing the file.
3. Measurement: point-to-point distance first; then edge/diameter/angle. Clearly distinguish exact B-rep values from mesh-derived approximations.
4. Section view: movable clipping plane with axis presets and drag control; section caps are a later enhancement.
5. Large assemblies: background import, progress, cancellation, staged mesh loading, memory limits and graceful failure.

## Delivery phases

### Phase 4 — STEP and IGES
- Build and package OCCT for Android arm64-v8a first; add other ABIs only after validation.
- Implement STEPCAFControl_Reader and IGESCAFControl_Reader import.
- Preserve XDE names, colors and assembly hierarchy.
- Triangulate components with configurable deflection/angular tolerance.
- Validate AP203/AP214/AP242 and IGES 5.1/5.3 using real SolidWorks exports.
- Add file-size/memory guardrails and import progress.

### Phase 5 — assembly and inspection UI
- Add component tree and component selection/visibility.
- Add distance measurement.
- Add section plane and axis presets.
- Verify touch controls remain independent from tree and measurement gestures.

### Phase 6 — native SolidWorks
- Complete SDK/license/Android feasibility evaluation.
- Integrate a native reader only after a written redistribution and cost decision.
- Validate SLDPRT and SLDASM with external references, configurations, suppressed components and large nested assemblies.
- If no suitable offline Android reader is available within the free constraint, keep native files explicitly unsupported and guide users to export STEP AP242.

## Validation matrix

Every supported claim requires physical-device tests with:
- a single part, a multi-body part and a nested assembly;
- AP203/AP214/AP242, IGES 5.1/5.3;
- units, colors, names, repeated instances and component transforms;
- large models with low-memory behavior;
- distance and section accuracy compared with SolidWorks measurements.

## Current status

This document records the agreed implementation plan. It does not claim that OCCT, STEP/IGES, SLDPRT/SLDASM, assembly tree, measurement or section view have already shipped. The current app's actual support is listed in SUPPORTED_FORMATS.md.
