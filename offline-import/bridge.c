#include <stdint.h>
#include <jni.h>

extern int32_t infer_sheet(const uint8_t *data, uintptr_t size, int32_t *out, uintptr_t words);

// One bounded call per worksheet. No JNI references or element pointers escape.
#if defined(_WIN32)
__declspec(dllexport)
#endif
JNIEXPORT jint JNICALL
Java_com_jaysay_coursetable_data_parser_OfflineGrid_infer(
        JNIEnv *env, jobject self, jbyteArray bytes, jintArray output) {
    (void) self;
    if (!bytes || !output) return -1;
    jsize n = (*env)->GetArrayLength(env, bytes);
    jsize words = (*env)->GetArrayLength(env, output);
    if (n <= 0 || n > 1048576 || words <= 0 || words > 8192 * 12) return -1;
    jbyte *input = (*env)->GetByteArrayElements(env, bytes, NULL);
    if (!input) return -1;
    jint *result = (*env)->GetIntArrayElements(env, output, NULL);
    jint used = -1;
    if (result) {
        used = infer_sheet((const uint8_t *)input, n, result, words);
        (*env)->ReleaseIntArrayElements(env, output, result, used < 0 ? JNI_ABORT : 0);
    }
    (*env)->ReleaseByteArrayElements(env, bytes, input, JNI_ABORT);
    return used;
}
