#include <jni.h>
#include <string>

extern "C" JNIEXPORT jstring JNICALL
Java_com_adie_adiestarterapp_MainActivity_nativeBanner(JNIEnv* env, jobject) {
    std::string msg = "NDK C++17 Active for GuitarSongBook";
    return env->NewStringUTF(msg.c_str());
}