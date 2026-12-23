// The bridge between AmharicVoice.kt and eSpeak NG. Only one thread at a time.
#include <jni.h>
#include <espeak-ng/speak_lib.h>
#include <stdlib.h>
#include <string.h>

static short *samples;
static size_t count, room;

static int collect(short *wav, int number, espeak_EVENT *events) {
    (void) events;
    if (wav == NULL || number <= 0) return 0;
    if (count + number > room) {
        size_t bigger = (count + number) * 2;
        short *moved = realloc(samples, bigger * sizeof(short));
        if (moved == NULL) return 1;
        samples = moved;
        room = bigger;
    }
    memcpy(samples + count, wav, number * sizeof(short));
    count += number;
    return 0;
}

/** Returns the samples per second, or 0 when the voice cannot start. */
JNIEXPORT jint JNICALL
Java_com_elajazz_nightlisten_AmharicVoice_open(JNIEnv *env, jobject self, jstring folder, jint words, jint gap) {
    (void) self;
    const char *path = (*env)->GetStringUTFChars(env, folder, NULL);
    if (path == NULL) return 0;
    int rate = espeak_Initialize(AUDIO_OUTPUT_SYNCHRONOUS, 0, path, espeakINITIALIZE_DONT_EXIT);
    (*env)->ReleaseStringUTFChars(env, folder, path);
    if (rate <= 0 || espeak_SetVoiceByName("am") != EE_OK) return 0;
    espeak_SetSynthCallback(collect);
    espeak_SetParameter(espeakRATE, words, 0);
    espeak_SetParameter(espeakWORDGAP, gap, 0);
    return rate;
}

/** The text is UTF-8 and ends with a zero byte. */
JNIEXPORT jshortArray JNICALL
Java_com_elajazz_nightlisten_AmharicVoice_speak(JNIEnv *env, jobject self, jbyteArray text) {
    (void) self;
    jsize length = (*env)->GetArrayLength(env, text);
    jbyte *bytes = (*env)->GetByteArrayElements(env, text, NULL);
    if (bytes == NULL) return NULL;
    count = 0;
    espeak_ERROR error = espeak_Synth(bytes, length, 0, POS_CHARACTER, 0, espeakCHARS_UTF8 | espeakPHONEMES, NULL, NULL);
    (*env)->ReleaseByteArrayElements(env, text, bytes, JNI_ABORT);
    if (error != EE_OK || count == 0) return NULL;
    jshortArray sound = (*env)->NewShortArray(env, (jsize) count);
    if (sound != NULL) (*env)->SetShortArrayRegion(env, sound, 0, (jsize) count, samples);
    return sound;
}
