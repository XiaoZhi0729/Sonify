#include "beatnet_native.h"

#include <jni.h>
#include <new>

extern "C" JNIEXPORT jfloatArray JNICALL
Java_yos_music_player_code_utils_player_automix_BeatNetNative_predict(
    JNIEnv* env, jclass, jfloatArray input) {
  if (input == nullptr || env->GetArrayLength(input) !=
                              beatnet::kFrames * beatnet::kFeatures) {
    return nullptr;
  }
  jfloat* features = env->GetFloatArrayElements(input, nullptr);
  if (features == nullptr) return nullptr;
  jfloatArray result = env->NewFloatArray(beatnet::kFrames * beatnet::kOutputs);
  if (result != nullptr) {
    jfloat* output = env->GetFloatArrayElements(result, nullptr);
    if (output != nullptr) {
      try {
        beatnet::Predict(features, output);
      } catch (const std::bad_alloc&) {
        env->ReleaseFloatArrayElements(result, output, JNI_ABORT);
        env->ReleaseFloatArrayElements(input, features, JNI_ABORT);
        return nullptr;
      }
      env->ReleaseFloatArrayElements(result, output, 0);
    }
  }
  env->ReleaseFloatArrayElements(input, features, JNI_ABORT);
  return result;
}
