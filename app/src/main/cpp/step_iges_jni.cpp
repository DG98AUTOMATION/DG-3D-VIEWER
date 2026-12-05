#include <jni.h>
#include <android/log.h>
#include <STEPControl_Reader.hxx>
#include <IGESControl_Reader.hxx>
#include <IFSelect_ReturnStatus.hxx>
#include <BRepMesh_IncrementalMesh.hxx>
#include <BRep_Tool.hxx>
#include <TopExp_Explorer.hxx>
#include <TopoDS.hxx>
#include <TopoDS_Face.hxx>
#include <TopLoc_Location.hxx>
#include <Poly_Triangulation.hxx>
#include <Poly_Triangle.hxx>
#include <gp_Pnt.hxx>
#include <gp_Trsf.hxx>
#include <Standard_Failure.hxx>
#include <gp_Vec.hxx>
#include <TopAbs_Orientation.hxx>
#include <TopAbs_ShapeEnum.hxx>
#include <algorithm>
#include <cstdint>
#include <cstring>
#include <fstream>
#include <iomanip>
#include <limits>
#include <sstream>
#include <string>
#include <vector>

#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "DGOcct", __VA_ARGS__)

static void appendU32(std::vector<uint8_t>& out, uint32_t v) {
    out.push_back(static_cast<uint8_t>(v));
    out.push_back(static_cast<uint8_t>(v >> 8));
    out.push_back(static_cast<uint8_t>(v >> 16));
    out.push_back(static_cast<uint8_t>(v >> 24));
}
static void appendBytes(std::vector<uint8_t>& out, const void* data, size_t size) {
    const auto* p = static_cast<const uint8_t*>(data);
    out.insert(out.end(), p, p + size);
}
static void align4(std::vector<uint8_t>& out) {
    while ((out.size() & 3U) != 0U) out.push_back(0);
}
static std::string jsonEscape(const std::string& s) {
    std::string out;
    for (unsigned char c : s) {
        if (c == '"' || c == '\\') { out.push_back('\\'); out.push_back(static_cast<char>(c)); }
        else if (c >= 0x20) out.push_back(static_cast<char>(c));
    }
    return out;
}

static std::vector<uint8_t> makeGlb(const TopoDS_Shape& shape, const std::string& modelName) {
    std::vector<float> positions, normals;
    std::vector<uint32_t> indices;
    float minV[3] = { std::numeric_limits<float>::max(), std::numeric_limits<float>::max(), std::numeric_limits<float>::max() };
    float maxV[3] = { std::numeric_limits<float>::lowest(), std::numeric_limits<float>::lowest(), std::numeric_limits<float>::lowest() };

    // The OCCT constructor performs meshing; do not run Perform() twice.
    BRepMesh_IncrementalMesh mesher(shape, 0.15, Standard_False, 0.35, Standard_True);

    for (TopExp_Explorer ex(shape, TopAbs_FACE); ex.More(); ex.Next()) {
        const TopoDS_Face face = TopoDS::Face(ex.Current());
        TopLoc_Location location;
        const Handle(Poly_Triangulation) triangulation = BRep_Tool::Triangulation(face, location);
        if (triangulation.IsNull()) continue;
        const gp_Trsf transform = location.Transformation();

        for (Standard_Integer i = 1; i <= triangulation->NbTriangles(); ++i) {
            Standard_Integer a, b, c;
            triangulation->Triangle(i).Get(a, b, c);
            if (face.Orientation() == TopAbs_REVERSED) std::swap(b, c);

            const gp_Pnt pa = triangulation->Node(a).Transformed(transform);
            const gp_Pnt pb = triangulation->Node(b).Transformed(transform);
            const gp_Pnt pc = triangulation->Node(c).Transformed(transform);
            gp_Vec normal = gp_Vec(pa, pb).Crossed(gp_Vec(pa, pc));
            if (normal.SquareMagnitude() < 1.0e-20) continue;
            normal.Normalize();

            const gp_Pnt points[3] = {pa, pb, pc};
            for (const gp_Pnt& p : points) {
                const float x = static_cast<float>(p.X());
                const float y = static_cast<float>(p.Y());
                const float z = static_cast<float>(p.Z());
                positions.insert(positions.end(), {x, y, z});
                normals.insert(normals.end(), {
                    static_cast<float>(normal.X()),
                    static_cast<float>(normal.Y()),
                    static_cast<float>(normal.Z())
                });
                minV[0] = std::min(minV[0], x); minV[1] = std::min(minV[1], y); minV[2] = std::min(minV[2], z);
                maxV[0] = std::max(maxV[0], x); maxV[1] = std::max(maxV[1], y); maxV[2] = std::max(maxV[2], z);
                indices.push_back(static_cast<uint32_t>(indices.size()));
            }
        }
    }

    if (positions.empty() || indices.empty()) return {};

    // Recenter CAD coordinates before converting to float. This protects
    // mobile GPU precision for parts modeled far from the global origin.
    const float centerX = (minV[0] + maxV[0]) * 0.5f;
    const float centerY = (minV[1] + maxV[1]) * 0.5f;
    const float centerZ = (minV[2] + maxV[2]) * 0.5f;
    for (size_t i = 0; i < positions.size(); i += 3) {
        positions[i] -= centerX;
        positions[i + 1] -= centerY;
        positions[i + 2] -= centerZ;
    }
    minV[0] -= centerX; minV[1] -= centerY; minV[2] -= centerZ;
    maxV[0] -= centerX; maxV[1] -= centerY; maxV[2] -= centerZ;

    std::vector<uint8_t> bin;
    const uint32_t positionOffset = static_cast<uint32_t>(bin.size());
    appendBytes(bin, positions.data(), positions.size() * sizeof(float));
    const uint32_t positionLength = static_cast<uint32_t>(bin.size()) - positionOffset;
    align4(bin);
    const uint32_t normalOffset = static_cast<uint32_t>(bin.size());
    appendBytes(bin, normals.data(), normals.size() * sizeof(float));
    const uint32_t normalLength = static_cast<uint32_t>(bin.size()) - normalOffset;
    align4(bin);
    const uint32_t indexOffset = static_cast<uint32_t>(bin.size());
    appendBytes(bin, indices.data(), indices.size() * sizeof(uint32_t));
    const uint32_t indexLength = static_cast<uint32_t>(bin.size()) - indexOffset;
    align4(bin);

    std::ostringstream js;
    js << std::setprecision(9)
       << "{\"asset\":{\"version\":\"2.0\",\"generator\":\"DG 3D Viewer / Open CASCADE\"},"
       << "\"scene\":0,\"scenes\":[{\"nodes\":[0]}],"
       << "\"nodes\":[{\"name\":\"" << jsonEscape(modelName) << "\",\"mesh\":0}],"
       << "\"meshes\":[{\"primitives\":[{\"attributes\":{\"POSITION\":0,\"NORMAL\":1},\"indices\":2,\"material\":0,\"mode\":4}]}],"
       << "\"materials\":[{\"name\":\"DG CAD neutral\",\"pbrMetallicRoughness\":{\"baseColorFactor\":[0.72,0.76,0.82,1.0],\"metallicFactor\":0.12,\"roughnessFactor\":0.58},\"doubleSided\":true}],"
       << "\"buffers\":[{\"byteLength\":" << bin.size() << "}],"
       << "\"bufferViews\":["
       << "{\"buffer\":0,\"byteOffset\":" << positionOffset << ",\"byteLength\":" << positionLength << ",\"target\":34962},"
       << "{\"buffer\":0,\"byteOffset\":" << normalOffset << ",\"byteLength\":" << normalLength << ",\"target\":34962},"
       << "{\"buffer\":0,\"byteOffset\":" << indexOffset << ",\"byteLength\":" << indexLength << ",\"target\":34963}],"
       << "\"accessors\":["
       << "{\"bufferView\":0,\"componentType\":5126,\"count\":" << positions.size()/3 << ",\"type\":\"VEC3\",\"min\":[" << minV[0] << "," << minV[1] << "," << minV[2] << "],\"max\":[" << maxV[0] << "," << maxV[1] << "," << maxV[2] << "]},"
       << "{\"bufferView\":1,\"componentType\":5126,\"count\":" << normals.size()/3 << ",\"type\":\"VEC3\"},"
       << "{\"bufferView\":2,\"componentType\":5125,\"count\":" << indices.size() << ",\"type\":\"SCALAR\"}]}";
    std::string json = js.str();
    while ((json.size() & 3U) != 0U) json.push_back(' ');

    std::vector<uint8_t> glb;
    const uint64_t total = 12ULL + 8ULL + json.size() + 8ULL + bin.size();
    if (total > std::numeric_limits<uint32_t>::max()) return {};
    appendU32(glb, 0x46546C67U);
    appendU32(glb, 2U);
    appendU32(glb, static_cast<uint32_t>(total));
    appendU32(glb, static_cast<uint32_t>(json.size()));
    appendU32(glb, 0x4E4F534AU);
    appendBytes(glb, json.data(), json.size());
    appendU32(glb, static_cast<uint32_t>(bin.size()));
    appendU32(glb, 0x004E4942U);
    appendBytes(glb, bin.data(), bin.size());
    return glb;
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_dg_viewer_NativeStepConverter_nativeConvertToGlb(
        JNIEnv* env, jclass, jstring pathValue, jstring extensionValue) {
    if (pathValue == nullptr || extensionValue == nullptr) return nullptr;
    const char* pathChars = env->GetStringUTFChars(pathValue, nullptr);
    const char* extChars = env->GetStringUTFChars(extensionValue, nullptr);
    if (pathChars == nullptr || extChars == nullptr) {
        if (pathChars) env->ReleaseStringUTFChars(pathValue, pathChars);
        if (extChars) env->ReleaseStringUTFChars(extensionValue, extChars);
        return nullptr;
    }
    const std::string path(pathChars);
    const std::string ext(extChars);
    env->ReleaseStringUTFChars(pathValue, pathChars);
    env->ReleaseStringUTFChars(extensionValue, extChars);

    try {
        TopoDS_Shape shape;
        if (ext == "step" || ext == "stp") {
            STEPControl_Reader reader;
            if (reader.ReadFile(path.c_str()) != IFSelect_RetDone || reader.TransferRoots() <= 0) {
                LOGE("STEP import failed: %s", path.c_str());
                return nullptr;
            }
            shape = reader.OneShape();
        } else if (ext == "iges" || ext == "igs") {
            IGESControl_Reader reader;
            if (reader.ReadFile(path.c_str()) != IFSelect_RetDone || reader.TransferRoots() <= 0) {
                LOGE("IGES import failed: %s", path.c_str());
                return nullptr;
            }
            shape = reader.OneShape();
        } else {
            LOGE("Unsupported OCCT extension: %s", ext.c_str());
            return nullptr;
        }
        if (shape.IsNull()) {
            LOGE("OCCT returned an empty shape");
            return nullptr;
        }
        const std::vector<uint8_t> glb = makeGlb(shape, path.substr(path.find_last_of('/') == std::string::npos ? 0 : path.find_last_of('/') + 1));
        if (glb.empty() || glb.size() > static_cast<size_t>(std::numeric_limits<jsize>::max())) {
            LOGE("OCCT tessellation or GLB export produced no geometry");
            return nullptr;
        }
        jbyteArray result = env->NewByteArray(static_cast<jsize>(glb.size()));
        if (result == nullptr) return nullptr;
        env->SetByteArrayRegion(result, 0, static_cast<jsize>(glb.size()), reinterpret_cast<const jbyte*>(glb.data()));
        return result;
    } catch (const Standard_Failure& failure) {
        const char* message = failure.GetMessageString();
        LOGE("OCCT exception: %s", message ? message : "unknown");
        return nullptr;
    } catch (...) {
        LOGE("Unknown native OCCT exception");
        return nullptr;
    }
}
