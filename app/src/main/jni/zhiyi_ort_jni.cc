#include <jni.h>
#include <android/log.h>
#include <onnxruntime_c_api.h>
#include "onnx_env.h"
#include <cstdint>
#include <cstring>
#include <memory>
#include <string>
#include <vector>

#define LOG_TAG "ZhiyiOrtJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

struct ZhiyiSessionHolder {
    const OrtApi* api = nullptr;
    OrtSession* session = nullptr;
    OrtAllocator* allocator = nullptr;
};

static bool CheckStatus(const OrtApi* api, OrtStatus* status, const char* where) {
    if (!status) return true;
    const char* msg = api->GetErrorMessage(status);
    LOGE("%s failed: %s", where, msg ? msg : "unknown");
    api->ReleaseStatus(status);
    return false;
}

}  // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_kingzcheung_xime_zhiyi_ZhiyiOrtSession_nativeCreate(
        JNIEnv* env, jobject /*thiz*/, jstring jModelPath, jint threads) {
    const OrtApi* api = OnnxGetApi();
    OrtEnv* ort_env = OnnxGetSharedEnv();
    if (!api || !ort_env || !jModelPath) {
        LOGE("nativeCreate: missing api/env/path");
        return 0;
    }

    const char* path_cstr = env->GetStringUTFChars(jModelPath, nullptr);
    if (!path_cstr) return 0;
    std::string model_path(path_cstr);
    env->ReleaseStringUTFChars(jModelPath, path_cstr);

    OrtSessionOptions* opts = nullptr;
    if (!CheckStatus(api, api->CreateSessionOptions(&opts), "CreateSessionOptions")) {
        return 0;
    }
    CheckStatus(api, api->SetIntraOpNumThreads(opts, threads), "SetIntraOpNumThreads");
    CheckStatus(api, api->SetInterOpNumThreads(opts, 1), "SetInterOpNumThreads");
    CheckStatus(api, api->SetSessionGraphOptimizationLevel(opts, ORT_ENABLE_BASIC), "SetOptLevel");
    CheckStatus(api, api->SetSessionLogSeverityLevel(opts, ORT_LOGGING_LEVEL_ERROR), "SetLogLevel");
    OnnxDisableSpinning(opts);
    CheckStatus(api, api->AddSessionConfigEntry(opts, "session.disable_prepacking", "1"), "DisablePrepacking");

    OrtSession* session = nullptr;
    OrtStatus* st = api->CreateSession(ort_env, model_path.c_str(), opts, &session);
    api->ReleaseSessionOptions(opts);
    if (!CheckStatus(api, st, "CreateSession") || !session) {
        return 0;
    }

    OrtAllocator* allocator = nullptr;
    if (!CheckStatus(api, api->GetAllocatorWithDefaultOptions(&allocator), "GetAllocator")) {
        api->ReleaseSession(session);
        return 0;
    }

    size_t n_in = 0, n_over = 0, n_out = 0;
    api->SessionGetInputCount(session, &n_in);
    api->SessionGetOverridableInitializerCount(session, &n_over);
    api->SessionGetOutputCount(session, &n_out);
    LOGI("Created Zhiyi session: inputs=%zu overridable=%zu outputs=%zu", n_in, n_over, n_out);

    auto* holder = new ZhiyiSessionHolder{api, session, allocator};
    return reinterpret_cast<jlong>(holder);
}

extern "C" JNIEXPORT void JNICALL
Java_com_kingzcheung_xime_zhiyi_ZhiyiOrtSession_nativeRelease(
        JNIEnv* /*env*/, jobject /*thiz*/, jlong handle) {
    auto* holder = reinterpret_cast<ZhiyiSessionHolder*>(handle);
    if (!holder) return;
    if (holder->session && holder->api) {
        holder->api->ReleaseSession(holder->session);
    }
    delete holder;
}

extern "C" JNIEXPORT jobjectArray JNICALL
Java_com_kingzcheung_xime_zhiyi_ZhiyiOrtSession_nativeGetOutputNames(
        JNIEnv* env, jobject /*thiz*/, jlong handle) {
    jclass str_cls = env->FindClass("java/lang/String");
    auto* holder = reinterpret_cast<ZhiyiSessionHolder*>(handle);
    if (!holder || !holder->session || !holder->api || !holder->allocator) {
        return env->NewObjectArray(0, str_cls, nullptr);
    }
    size_t n_out = 0;
    if (!CheckStatus(holder->api, holder->api->SessionGetOutputCount(holder->session, &n_out), "SessionGetOutputCount")) {
        return env->NewObjectArray(0, str_cls, nullptr);
    }
    jobjectArray arr = env->NewObjectArray(static_cast<jsize>(n_out), str_cls, nullptr);
    for (size_t i = 0; i < n_out; ++i) {
        char* name = nullptr;
        if (CheckStatus(holder->api, holder->api->SessionGetOutputName(holder->session, i, holder->allocator, &name), "SessionGetOutputName") && name) {
            jstring jname = env->NewStringUTF(name);
            env->SetObjectArrayElement(arr, static_cast<jsize>(i), jname);
            env->DeleteLocalRef(jname);
            holder->allocator->Free(holder->allocator, name);
        }
    }
    return arr;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_kingzcheung_xime_zhiyi_ZhiyiOrtSession_nativeRun(
        JNIEnv* env,
        jobject /*thiz*/,
        jlong handle,
        jobjectArray jInNames,
        jintArray jInTypes,
        jobjectArray jInShapes,
        jobjectArray jInFloats,
        jobjectArray jInLongs,
        jobjectArray jInBools,
        jobjectArray jOutNames,
        jintArray jOutTypes,
        jobjectArray jOutShapes,
        jobjectArray jOutFloats,
        jobjectArray jOutBools) {
    auto* holder = reinterpret_cast<ZhiyiSessionHolder*>(handle);
    if (!holder || !holder->session || !holder->api) return JNI_FALSE;
    const OrtApi* api = holder->api;

    jsize n_in = env->GetArrayLength(jInNames);
    jsize n_out = env->GetArrayLength(jOutNames);
    if (n_in <= 0 || n_out <= 0) return JNI_FALSE;

    OrtMemoryInfo* mem_info = nullptr;
    if (!CheckStatus(api, api->CreateCpuMemoryInfo(OrtArenaAllocator, OrtMemTypeDefault, &mem_info), "CreateCpuMemoryInfo")) {
        return JNI_FALSE;
    }

    jint* in_types = env->GetIntArrayElements(jInTypes, nullptr);
    std::vector<std::string> in_name_strs(n_in);
    std::vector<const char*> in_name_ptrs(n_in);
    std::vector<std::vector<float>> float_bufs(n_in);
    std::vector<std::vector<int64_t>> long_bufs(n_in);
    std::vector<std::vector<uint8_t>> bool_bufs(n_in);
    std::vector<OrtValue*> in_values(n_in, nullptr);
    static uint8_t kEmptyDummy = 0;

    bool ok = true;
    for (jsize i = 0; i < n_in && ok; ++i) {
        auto jname = static_cast<jstring>(env->GetObjectArrayElement(jInNames, i));
        const char* cname = env->GetStringUTFChars(jname, nullptr);
        in_name_strs[i] = cname ? cname : "";
        in_name_ptrs[i] = in_name_strs[i].c_str();
        if (cname) env->ReleaseStringUTFChars(jname, cname);
        env->DeleteLocalRef(jname);

        auto jshape = static_cast<jlongArray>(env->GetObjectArrayElement(jInShapes, i));
        jsize ndims = env->GetArrayLength(jshape);
        std::vector<int64_t> dims(ndims);
        if (ndims > 0) {
            jlong* sptr = env->GetLongArrayElements(jshape, nullptr);
            for (jsize d = 0; d < ndims; ++d) dims[d] = static_cast<int64_t>(sptr[d]);
            env->ReleaseLongArrayElements(jshape, sptr, JNI_ABORT);
        }
        env->DeleteLocalRef(jshape);

        int t = in_types[i];
        OrtValue* val = nullptr;
        if (t == 0) {  // float32
            auto jarr = static_cast<jfloatArray>(env->GetObjectArrayElement(jInFloats, i));
            jsize len = jarr ? env->GetArrayLength(jarr) : 0;
            float_bufs[i].resize(len);
            if (len > 0) env->GetFloatArrayRegion(jarr, 0, len, float_bufs[i].data());
            if (jarr) env->DeleteLocalRef(jarr);
            void* ptr = len > 0 ? static_cast<void*>(float_bufs[i].data()) : static_cast<void*>(&kEmptyDummy);
            ok = CheckStatus(api, api->CreateTensorWithDataAsOrtValue(
                mem_info, ptr, static_cast<size_t>(len) * sizeof(float),
                dims.data(), dims.size(), ONNX_TENSOR_ELEMENT_DATA_TYPE_FLOAT, &val), "CreateFloatTensor");
        } else if (t == 1) {  // int64
            auto jarr = static_cast<jlongArray>(env->GetObjectArrayElement(jInLongs, i));
            jsize len = jarr ? env->GetArrayLength(jarr) : 0;
            long_bufs[i].resize(len);
            if (len > 0) {
                jlong* p = env->GetLongArrayElements(jarr, nullptr);
                for (jsize k = 0; k < len; ++k) long_bufs[i][k] = static_cast<int64_t>(p[k]);
                env->ReleaseLongArrayElements(jarr, p, JNI_ABORT);
            }
            if (jarr) env->DeleteLocalRef(jarr);
            void* ptr = len > 0 ? static_cast<void*>(long_bufs[i].data()) : static_cast<void*>(&kEmptyDummy);
            ok = CheckStatus(api, api->CreateTensorWithDataAsOrtValue(
                mem_info, ptr, static_cast<size_t>(len) * sizeof(int64_t),
                dims.data(), dims.size(), ONNX_TENSOR_ELEMENT_DATA_TYPE_INT64, &val), "CreateInt64Tensor");
        } else {  // bool
            auto jarr = static_cast<jbooleanArray>(env->GetObjectArrayElement(jInBools, i));
            jsize len = jarr ? env->GetArrayLength(jarr) : 0;
            bool_bufs[i].resize(len);
            if (len > 0) {
                jboolean* p = env->GetBooleanArrayElements(jarr, nullptr);
                for (jsize k = 0; k < len; ++k) bool_bufs[i][k] = p[k] ? 1 : 0;
                env->ReleaseBooleanArrayElements(jarr, p, JNI_ABORT);
            }
            if (jarr) env->DeleteLocalRef(jarr);
            void* ptr = len > 0 ? static_cast<void*>(bool_bufs[i].data()) : static_cast<void*>(&kEmptyDummy);
            ok = CheckStatus(api, api->CreateTensorWithDataAsOrtValue(
                mem_info, ptr, static_cast<size_t>(len) * sizeof(uint8_t),
                dims.data(), dims.size(), ONNX_TENSOR_ELEMENT_DATA_TYPE_BOOL, &val), "CreateBoolTensor");
        }
        in_values[i] = val;
    }
    env->ReleaseIntArrayElements(jInTypes, in_types, JNI_ABORT);
    api->ReleaseMemoryInfo(mem_info);

    std::vector<std::string> out_name_strs(n_out);
    std::vector<const char*> out_name_ptrs(n_out);
    for (jsize i = 0; i < n_out; ++i) {
        auto jname = static_cast<jstring>(env->GetObjectArrayElement(jOutNames, i));
        const char* cname = env->GetStringUTFChars(jname, nullptr);
        out_name_strs[i] = cname ? cname : "";
        out_name_ptrs[i] = out_name_strs[i].c_str();
        if (cname) env->ReleaseStringUTFChars(jname, cname);
        env->DeleteLocalRef(jname);
    }

    std::vector<OrtValue*> out_values(n_out, nullptr);
    if (ok) {
        ok = CheckStatus(api, api->Run(
            holder->session, nullptr,
            in_name_ptrs.data(), in_values.data(), static_cast<size_t>(n_in),
            out_name_ptrs.data(), static_cast<size_t>(n_out), out_values.data()), "OrtRun");
    }

    if (ok) {
        std::vector<jint> out_types(n_out, -1);
        for (jsize i = 0; i < n_out && ok; ++i) {
            OrtValue* ov = out_values[i];
            if (!ov) { ok = false; break; }
            OrtTensorTypeAndShapeInfo* info = nullptr;
            if (!CheckStatus(api, api->GetTensorTypeAndShape(ov, &info), "GetTensorTypeAndShape") || !info) {
                ok = false; break;
            }
            size_t ndims = 0;
            api->GetDimensionsCount(info, &ndims);
            std::vector<int64_t> dims(ndims);
            if (ndims > 0) api->GetDimensions(info, dims.data(), ndims);
            ONNXTensorElementDataType elem_type = ONNX_TENSOR_ELEMENT_DATA_TYPE_UNDEFINED;
            api->GetTensorElementType(info, &elem_type);
            size_t elem_count = 0;
            api->GetTensorShapeElementCount(info, &elem_count);
            api->ReleaseTensorTypeAndShapeInfo(info);

            jlongArray jshape = env->NewLongArray(static_cast<jsize>(ndims));
            if (ndims > 0) {
                std::vector<jlong> jdims(ndims);
                for (size_t d = 0; d < ndims; ++d) jdims[d] = static_cast<jlong>(dims[d]);
                env->SetLongArrayRegion(jshape, 0, static_cast<jsize>(ndims), jdims.data());
            }
            env->SetObjectArrayElement(jOutShapes, i, jshape);
            env->DeleteLocalRef(jshape);

            if (elem_type == ONNX_TENSOR_ELEMENT_DATA_TYPE_FLOAT) {
                out_types[i] = 0;
                float* fptr = nullptr;
                if (elem_count > 0) {
                    CheckStatus(api, api->GetTensorMutableData(ov, reinterpret_cast<void**>(&fptr)), "GetFloatData");
                }
                jfloatArray jarr = env->NewFloatArray(static_cast<jsize>(elem_count));
                if (elem_count > 0 && fptr) {
                    env->SetFloatArrayRegion(jarr, 0, static_cast<jsize>(elem_count), fptr);
                }
                env->SetObjectArrayElement(jOutFloats, i, jarr);
                env->DeleteLocalRef(jarr);
            } else if (elem_type == ONNX_TENSOR_ELEMENT_DATA_TYPE_BOOL) {
                out_types[i] = 2;
                uint8_t* bptr = nullptr;
                if (elem_count > 0) {
                    CheckStatus(api, api->GetTensorMutableData(ov, reinterpret_cast<void**>(&bptr)), "GetBoolData");
                }
                jbooleanArray jarr = env->NewBooleanArray(static_cast<jsize>(elem_count));
                if (elem_count > 0 && bptr) {
                    std::vector<jboolean> jbools(elem_count);
                    for (size_t k = 0; k < elem_count; ++k) jbools[k] = bptr[k] ? JNI_TRUE : JNI_FALSE;
                    env->SetBooleanArrayRegion(jarr, 0, static_cast<jsize>(elem_count), jbools.data());
                }
                env->SetObjectArrayElement(jOutBools, i, jarr);
                env->DeleteLocalRef(jarr);
            } else {
                LOGE("Unsupported output tensor type %d at index %d", static_cast<int>(elem_type), i);
                ok = false;
            }
        }
        if (ok) {
            env->SetIntArrayRegion(jOutTypes, 0, n_out, out_types.data());
        }
    }

    for (OrtValue* v : in_values) if (v) api->ReleaseValue(v);
    for (OrtValue* v : out_values) if (v) api->ReleaseValue(v);
    return ok ? JNI_TRUE : JNI_FALSE;
}
