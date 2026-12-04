# Supported format status

## Phase 1 — core renderer and mesh import

| Format | Status | Limitations |
|---|---|---|
| GLB | Implemented with Filament glTF runtime | Validate textures / animations on target devices |
| glTF | Self-contained data-URI resources supported; external .bin / texture resources supported when opening the containing folder with **MỞ THƯ MỤC GLTF** | External resources are resolved relative to the selected folder; URI references outside that folder and remote URLs are rejected |
| OBJ | Offline mesh-to-GLB adapter | Geometry and vertex normals; MTL / external textures are not imported |
| STL | Offline binary and ASCII mesh-to-GLB adapter | Geometry only |

## Phase 2 — additional mesh formats

| Format | Status | Limitations |
|---|---|---|
| PLY | Implemented for ASCII, binary little-endian and binary big-endian | Reads vertex positions, optional vertex normals and polygon vertex-index lists; other attributes/colors are ignored |
| 3MF | Implemented for zipped 3D/3dmodel.model mesh geometry | Reads object mesh vertices/triangles; component/build transforms, materials, textures and color groups are not applied |

## Phase 3 — CAD interchange formats (initial)

| Format | Status | Limitations |
|---|---|---|
| DAE / COLLADA | Basic offline geometry importer added | Imports mesh POSITION data from triangles/polylist; scene-node transforms, skins, animations, materials and textures are not applied. Validate with real files. |

## Native CAD / SolidWorks roadmap

- STEP / STP and IGES / IGS are the first mechanical-CAD targets. Open CASCADE is the candidate kernel; Android NDK integration and import validation are not complete.
- Native SolidWorks SLDPRT / SLDASM are required product targets but are not currently readable. They need a separately validated native reader/SDK and licensing decision. Assimp is not a native SolidWorks reader.
- Assembly tree, component visibility, measurement and section view are planned; they are not implemented in the current viewer.
- Parasolid X_T/X_B and ACIS SAT/SAB require separate compatibility and licensing evaluation.
- See [SolidWorks implementation roadmap](SOLIDWORKS_ROADMAP.md).

## Native importer build status

- Assimp Android integration has been added to the source tree for FBX, IFC, 3DS, BLEND and DirectX .X (not Parasolid .X_T/.X_B). The current NDK build must complete successfully and the formats must be tested with real sample files before they can be called supported.
- STEP / IGES and native SolidWorks are not included in this Assimp integration.
- Do not treat a format as fully supported until representative files have been tested on physical Android devices.

## Validation still required

- PLY: ASCII and both binary byte orders, with triangle and polygon faces.
- 3MF: typical slicer-exported files, multiple objects and large meshes.
- GLB: embedded textures, animations and large models.
- OBJ: negative indices, polygons and normals.
- Measure memory use and rendering performance on real Android devices.
- Verify opening files from Zalo and common file managers.
