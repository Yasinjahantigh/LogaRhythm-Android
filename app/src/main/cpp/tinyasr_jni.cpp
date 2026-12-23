/*
 * JNI bridge for the tinyasr native library.
 *
 * Wraps the C API from dkaraush/tinyasr @ 525b2b7746dc7d08d89227741956cae111c31232
 * (library/API version 9). The public header is include/tinyasr.h from that commit.
 *
 * The C API shape (version 9) is:
 *
 *   tinyasr_models *tinyasr_load(const uint8_t *asr, size_t asr_len,
 *                                 const uint8_t *vad, size_t vad_len,
 *                                 char *err, size_t err_len);
 *   void           tinyasr_free(tinyasr_models *m);
 *   void           tinyasr_set_threads(tinyasr_models *m, uint32_t threads);
 *   tinyasr_file  *tinyasr_file_new(const tinyasr_models *m, const float *pcm, size_t n,
 *                                   const char *langs, uint32_t beam);
 *   const char    *tinyasr_file_next(tinyasr_file *f);   // JSON array, NULL at the end
 *   float          tinyasr_file_progress(const tinyasr_file *f);  // 0..1, -1 for NULL
 *   void           tinyasr_file_free(tinyasr_file *f);
 *
 * `tinyasr_file_next` returns one JSON array of {"text","start","end"} objects per
 * processed piece, or NULL once the file is exhausted. The JSON is parsed in Kotlin
 * (see AndroidTinyAsrBinding) so the bridge only has to move bytes and strings.
 */

#include <jni.h>
#include <string>
#include <vector>
#include <cstring>
#include <atomic>
#include <chrono>
#include <thread>
#include <android/log.h>

#define LOG_TAG "TinyAsrJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

extern "C" {
typedef struct tinyasr_models tinyasr_models;
typedef struct tinyasr_file tinyasr_file;

tinyasr_models *tinyasr_load(const uint8_t *asr, size_t asr_len,
                             const uint8_t *vad, size_t vad_len,
                             char *err, size_t err_len);
void tinyasr_free(tinyasr_models *m);
void tinyasr_set_threads(tinyasr_models *m, uint32_t threads);

tinyasr_file *tinyasr_file_new(const tinyasr_models *m, const float *pcm, size_t n,
                               const char *langs, uint32_t beam);
const char *tinyasr_file_next(tinyasr_file *f);
float tinyasr_file_progress(const tinyasr_file *f);
void tinyasr_file_free(tinyasr_file *f);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_yasinjahantigh_logarhythm_data_audio_AndroidTinyAsrBinding_nativeTranscribe(
    JNIEnv *env,
    jobject /* this */,
    jbyteArray asrModel,
    jbyteArray vadModel,
    jfloatArray pcmArray,
    jstring langs,
    jint beam,
    jint threads,
    jobject progressSink
) {
    const jsize asrLen = env->GetArrayLength(asrModel);
    const jsize vadLen = env->GetArrayLength(vadModel);
    const jsize pcmLen = env->GetArrayLength(pcmArray);

    std::vector<uint8_t> asrBytes(static_cast<size_t>(asrLen));
    std::vector<uint8_t> vadBytes(static_cast<size_t>(vadLen));
    std::vector<float> pcmBytes(static_cast<size_t>(pcmLen));

    env->GetByteArrayRegion(asrModel, 0, asrLen, reinterpret_cast<jbyte *>(asrBytes.data()));
    env->GetByteArrayRegion(vadModel, 0, vadLen, reinterpret_cast<jbyte *>(vadBytes.data()));
    env->GetFloatArrayRegion(pcmArray, 0, pcmLen, pcmBytes.data());

    const char *langsChars = langs ? env->GetStringUTFChars(langs, nullptr) : nullptr;
    const std::string langsStr = langsChars ? langsChars : "";

    char err[512];
    err[0] = '\0';
    tinyasr_models *models = tinyasr_load(
        asrBytes.data(), asrBytes.size(),
        vadBytes.data(), vadBytes.size(),
        err, sizeof(err));

    if (langsChars) {
        env->ReleaseStringUTFChars(langs, langsChars);
    }

    if (!models) {
        LOGE("tinyasr_load failed: %s", err[0] ? err : "unknown error");
        // Return the error text so the Kotlin side can surface it instead of a silent failure.
        return env->NewStringUTF(err[0] ? err : "tinyasr_load failed");
    }

    if (threads > 0) {
        tinyasr_set_threads(models, static_cast<uint32_t>(threads));
    }

    tinyasr_file *file = tinyasr_file_new(
        models, pcmBytes.data(), pcmBytes.size(), langsStr.c_str(),
        static_cast<uint32_t>(beam));

    if (!file) {
        LOGE("tinyasr_file_new returned NULL");
        tinyasr_free(models);
        return env->NewStringUTF("tinyasr_file_new failed");
    }

    // The C API only exposes polling for progress, so a helper thread reports it back to
    // Kotlin while the (blocking) engine loop runs. Without this the UI bar would sit at 0
    // until the whole song finished.
    JavaVM *vm = nullptr;
    env->GetJavaVM(&vm);
    jclass sinkClass = progressSink ? env->GetObjectClass(progressSink) : nullptr;
    jmethodID sinkMethod = nullptr;
    if (sinkClass) {
        sinkMethod = env->GetMethodID(sinkClass, "onProgress", "(F)V");
        if (env->ExceptionCheck()) {
            // Progress reporting is optional; a missing/renamed callback must never abort
            // transcription or propagate a pending JNI exception back to Kotlin.
            env->ExceptionClear();
            LOGE("ProgressSink.onProgress(F)V not found; continuing without progress updates");
            sinkMethod = nullptr;
        }
        env->DeleteLocalRef(sinkClass);
    }
    jobject sink = progressSink ? env->NewGlobalRef(progressSink) : nullptr;
    std::atomic<bool> finished{false};
    std::thread poller;
    if (sink && sinkMethod && vm) {
        poller = std::thread([vm, sink, sinkMethod, file, &finished]() {
            JNIEnv *threadEnv = nullptr;
            bool attached = false;
            if (vm->GetEnv(reinterpret_cast<void **>(&threadEnv), JNI_VERSION_1_6) != JNI_OK) {
                if (vm->AttachCurrentThreadAsDaemon(&threadEnv, nullptr) != JNI_OK) {
                    return;
                }
                attached = true;
            }
            float last = -1.0f;
            while (!finished.load(std::memory_order_relaxed)) {
                float progress = tinyasr_file_progress(file);
                if (progress >= 0.0f && progress <= 1.0f && progress != last) {
                    threadEnv->CallVoidMethod(sink, sinkMethod, static_cast<jfloat>(progress));
                    if (threadEnv->ExceptionCheck()) {
                        threadEnv->ExceptionClear();
                    }
                    last = progress;
                }
                std::this_thread::sleep_for(std::chrono::milliseconds(200));
            }
            if (attached) {
                vm->DetachCurrentThread();
            }
        });
    }

    // Collect every piece's JSON array into one JSON array of objects.
    std::string combined = "[";
    bool first = true;
    while (true) {
        const char *piece = tinyasr_file_next(file);
        if (!piece) {
            break;
        }
        // The piece is a JSON array like [{"text":"...","start":0.0,"end":1.0}].
        std::string array(piece);
        size_t open = array.find('[');
        size_t close = array.rfind(']');
        if (open == std::string::npos || close == std::string::npos || close <= open) {
            continue;
        }
        std::string body = array.substr(open + 1, close - open - 1);
        if (body.empty()) {
            continue;
        }
        if (!first) {
            combined += ",";
        }
        combined += body;
        first = false;
    }
    combined += "]";

    finished.store(true, std::memory_order_relaxed);
    if (poller.joinable()) {
        poller.join();
    }
    if (sink) {
        env->DeleteGlobalRef(sink);
    }

    tinyasr_file_free(file);
    tinyasr_free(models);

    return env->NewStringUTF(combined.c_str());
}
