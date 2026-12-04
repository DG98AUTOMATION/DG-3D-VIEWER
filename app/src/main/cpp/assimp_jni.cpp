#include <jni.h>
#include <android/log.h>
#include <assimp/Importer.hpp>
#include <assimp/Exporter.hpp>
#include <assimp/scene.h>
#include <assimp/postprocess.h>
#include <string>
#include <vector>
#include <limits>

#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "DGAssimp", __VA_ARGS__)

extern "C"
JNIEXPORT jbyteArray JNICALL
Java_com_dg_viewer_NativeModelConverter_nativeConvertToGlb(
        JNIEnv* env, jclass, jbyteArray inputBytes, jstring extensionValue) {
    if (inputBytes == nullptr || extensionValue == nullptr) return nullptr;

    const jsize inputLength = env->GetArrayLength(inputBytes);
    if (inputLength <= 0) return nullptr;
    const char* extensionChars = env->GetStringUTFChars(extensionValue, nullptr);
    if (extensionChars == nullptr) return nullptr;
    const std::string extension(extensionChars);
    env->ReleaseStringUTFChars(extensionValue, extensionChars);

    std::vector<unsigned char> input(static_cast<size_t>(inputLength));
    env->GetByteArrayRegion(inputBytes, 0, inputLength,
                            reinterpret_cast<jbyte*>(input.data()));
    if (env->ExceptionCheck()) return nullptr;

    Assimp::Importer importer;
    const unsigned int flags = aiProcess_Triangulate |
                               aiProcess_JoinIdenticalVertices |
                               aiProcess_GenSmoothNormals |
                               aiProcess_ImproveCacheLocality |
                               aiProcess_SortByPType |
                               aiProcess_ValidateDataStructure;
    const aiScene* scene = importer.ReadFileFromMemory(
            input.data(), input.size(), flags, extension.c_str());
    if (scene == nullptr) {
        LOGE("Import failed for .%s: %s", extension.c_str(), importer.GetErrorString());
        return nullptr;
    }

    Assimp::Exporter exporter;
    const aiExportDataBlob* blob = exporter.ExportToBlob(scene, "glb2", 0);
    if (blob == nullptr || blob->data == nullptr || blob->size == 0) {
        LOGE("GLB export failed for .%s: %s", extension.c_str(), exporter.GetErrorString());
        return nullptr;
    }
    if (blob->size > static_cast<size_t>(std::numeric_limits<jsize>::max())) {
        LOGE("Exported GLB is too large");
        return nullptr;
    }

    jbyteArray result = env->NewByteArray(static_cast<jsize>(blob->size));
    if (result == nullptr) return nullptr;
    env->SetByteArrayRegion(result, 0, static_cast<jsize>(blob->size),
                            reinterpret_cast<const jbyte*>(blob->data));
    return result;
}
