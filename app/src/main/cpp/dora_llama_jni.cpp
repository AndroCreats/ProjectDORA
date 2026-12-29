#include <jni.h>
#include <android/log.h>
#include <string>
#include <mutex>
#include <atomic>

#define LOG_TAG "DoraLlamaJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

#ifdef DORA_HAS_LLAMA_CPP
#include "llama.h"
static llama_model* g_model = nullptr;
static llama_context* g_ctx = nullptr;
#endif

static std::mutex g_mutex;
static std::atomic<bool> g_stop_requested{false};

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_dora_companion_brain_LlamaCppBridge_nativeIsCompiledWithLlama(JNIEnv*, jobject) {
#ifdef DORA_HAS_LLAMA_CPP
    return JNI_TRUE;
#else
    return JNI_FALSE;
#endif
}

JNIEXPORT jboolean JNICALL
Java_com_dora_companion_brain_LlamaCppBridge_nativeLoadModel(
        JNIEnv* env, jobject, jstring modelPath, jint nCtx, jint nThreads) {
    std::lock_guard<std::mutex> lock(g_mutex);
#ifdef DORA_HAS_LLAMA_CPP
    if (g_ctx) { llama_free(g_ctx); g_ctx = nullptr; }
    if (g_model) { llama_free_model(g_model); g_model = nullptr; }
    const char* path = env->GetStringUTFChars(modelPath, nullptr);
    llama_backend_init();
    llama_model_params mparams = llama_model_default_params();
    mparams.use_mmap = true;
    mparams.use_mlock = false; // Safe on 3 GB RAM devices (Redmi A5)
    g_model = llama_load_model_from_file(path, mparams);
    env->ReleaseStringUTFChars(modelPath, path);
    if (!g_model) {
        LOGE("Failed to load GGUF model");
        return JNI_FALSE;
    }
    llama_context_params cparams = llama_context_default_params();
    cparams.n_ctx = nCtx > 0 ? nCtx : 1024;
    cparams.n_threads = nThreads > 0 ? nThreads : 2;
    cparams.n_threads_batch = cparams.n_threads;
    g_ctx = llama_new_context_with_model(g_model, cparams);
    if (!g_ctx) {
        llama_free_model(g_model);
        g_model = nullptr;
        LOGE("Failed to allocate llama context");
        return JNI_FALSE;
    }
    LOGI("Loaded GGUF model with n_ctx=%d threads=%d", cparams.n_ctx, cparams.n_threads);
    return JNI_TRUE;
#else
    (void) env; (void) modelPath; (void) nCtx; (void) nThreads;
    return JNI_FALSE;
#endif
}

JNIEXPORT jstring JNICALL
Java_com_dora_companion_brain_LlamaCppBridge_nativeGenerate(
        JNIEnv* env, jobject, jstring prompt, jint maxTokens, jfloat temperature) {
    std::lock_guard<std::mutex> lock(g_mutex);
    g_stop_requested.store(false);
#ifdef DORA_HAS_LLAMA_CPP
    if (!g_model || !g_ctx) {
        return env->NewStringUTF("");
    }
    const char* rawPrompt = env->GetStringUTFChars(prompt, nullptr);
    std::string input(rawPrompt);
    env->ReleaseStringUTFChars(prompt, rawPrompt);

    const llama_vocab* vocab = llama_model_get_vocab(g_model);
    std::vector<llama_token> tokens(input.size() + 32);
    int n_tokens = llama_tokenize(vocab, input.c_str(), (int)input.size(),
                                  tokens.data(), (int)tokens.size(), true, false);
    if (n_tokens < 0) return env->NewStringUTF("");
    tokens.resize(n_tokens);

    llama_kv_cache_clear(g_ctx);
    llama_batch batch = llama_batch_get_one(tokens.data(), n_tokens);
    if (llama_decode(g_ctx, batch) != 0) {
        return env->NewStringUTF("");
    }

    auto sparams = llama_sampler_chain_default_params();
    llama_sampler* sampler = llama_sampler_chain_init(sparams);
    llama_sampler_chain_add(sampler, llama_sampler_init_temp(temperature));
    llama_sampler_chain_add(sampler, llama_sampler_init_dist(42));

    std::string result;
    for (int i = 0; i < maxTokens && !g_stop_requested.load(); ++i) {
        llama_token tok = llama_sampler_sample(sampler, g_ctx, -1);
        if (llama_vocab_is_eog(vocab, tok)) break;
        char buf[128];
        int len = llama_token_to_piece(vocab, tok, buf, sizeof(buf), 0, true);
        if (len > 0) result.append(buf, len);
        llama_batch next = llama_batch_get_one(&tok, 1);
        if (llama_decode(g_ctx, next) != 0) break;
    }
    llama_sampler_free(sampler);
    return env->NewStringUTF(result.c_str());
#else
    (void) prompt; (void) maxTokens; (void) temperature;
    return env->NewStringUTF("");
#endif
}

JNIEXPORT void JNICALL
Java_com_dora_companion_brain_LlamaCppBridge_nativeCancel(JNIEnv*, jobject) {
    g_stop_requested.store(true);
}

JNIEXPORT void JNICALL
Java_com_dora_companion_brain_LlamaCppBridge_nativeUnload(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_mutex);
#ifdef DORA_HAS_LLAMA_CPP
    if (g_ctx) { llama_free(g_ctx); g_ctx = nullptr; }
    if (g_model) { llama_free_model(g_model); g_model = nullptr; }
    llama_backend_free();
#endif
}

} // extern "C"
