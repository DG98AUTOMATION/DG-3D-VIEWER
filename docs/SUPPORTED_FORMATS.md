# Supported format status — Phase 1

| Format | Phase 1 status | Limitations |
|---|---|---|
| GLB | Implemented with Filament glTF runtime | Requires device validation with sample models |
| glTF | Implemented for self-contained JSON with data-URI buffers / textures | External sibling .bin / texture files are not yet resolved; use GLB |
| OBJ | Implemented via offline mesh-to-GLB adapter | Geometry and vertex normals; MTL / external textures are not imported |
| STL | Implemented for binary and ASCII STL via offline mesh-to-GLB adapter | Geometry only |

## Next validation
- Test binary and ASCII STL, OBJ with negative indices / polygons / normals, and GLB with textures / animations.
- Add folder-based glTF external resource resolution.
- Add memory and large-mesh profiling on real Android devices.
- Verify share intents from Zalo and common file managers.
