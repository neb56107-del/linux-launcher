#include <jni.h>
#include <android/log.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <pthread.h>
#include <unistd.h>
#include <errno.h>
#include <string.h>
#include <stdlib.h>
#include <sys/socket.h>
#include <netinet/in.h>
#include <arpa/inet.h>
#include <atomic>
#include <cstdint>
#define LOG_TAG "NativeLib"
#define ALOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define ALOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#define ALOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
static const int32_t FW = 1280, FH = 720, BPP = 4, FSIZE = FW * FH * BPP, POLL_US = 33333;
static const uint8_t XBP = 4, XBR = 5, XMN = 6, XKP = 2, XKR = 3;
static const int32_t ADOWN = 0, AUP = 1, AMOVE = 2, ACANCEL = 3;
static std::atomic<bool> g_run(false);
static pthread_t g_thread;
static ANativeWindow* g_win = nullptr;
static pthread_mutex_t g_mtx = PTHREAD_MUTEX_INITIALIZER;
static int g_fb_fd = -1, g_in_fd = -1;
static uint8_t* g_buf = nullptr;

static int tcp_connect(const char* h, int p) {
    int fd = socket(AF_INET, SOCK_STREAM, 0);
    if (fd < 0) return -1;
    struct timeval tv = {5, 0};
    setsockopt(fd, SOL_SOCKET, SO_SNDTIMEO, &tv, sizeof(tv));
    setsockopt(fd, SOL_SOCKET, SO_RCVTIMEO, &tv, sizeof(tv));
    struct sockaddr_in a; memset(&a, 0, sizeof(a));
    a.sin_family = AF_INET; a.sin_port = htons(p);
    if (inet_pton(AF_INET, h, &a.sin_addr) <= 0) { close(fd); return -1; }
    if (connect(fd, (struct sockaddr*)&a, sizeof(a)) < 0) { close(fd); return -1; }
    int rb = 4*1024*1024; setsockopt(fd, SOL_SOCKET, SO_RCVBUF, &rb, sizeof(rb));
    return fd;
}

static void* reader(void*) {
    ALOGI("Frame reader started");
    int retry = 0;
    pthread_mutex_lock(&g_mtx);
    if (!g_buf) { g_buf = (uint8_t*)malloc(FSIZE); if (!g_buf) { g_run = false; pthread_mutex_unlock(&g_mtx); return nullptr; } memset(g_buf, 0, FSIZE); }
    while (g_fb_fd < 0 && g_run.load() && retry < 5) {
        g_fb_fd = tcp_connect("127.0.0.1", 6001);
        if (g_fb_fd < 0) { retry++; pthread_mutex_unlock(&g_mtx); usleep(2000000); pthread_mutex_lock(&g_mtx); } else retry = 0;
    }
    ANativeWindow* w = g_win;
    pthread_mutex_unlock(&g_mtx);
    while (g_run.load()) {
        if (g_fb_fd < 0 || !w) { usleep(500000); continue; }
        int tot = 0;
        while (tot < FSIZE && g_run.load()) {
            ssize_t n = recv(g_fb_fd, g_buf + tot, FSIZE - tot, 0);
            if (n < 0) { if (errno == EINTR || errno == EAGAIN) continue; pthread_mutex_lock(&g_mtx); if (g_fb_fd >= 0) { close(g_fb_fd); g_fb_fd = -1; } pthread_mutex_unlock(&g_mtx); int fd = tcp_connect("127.0.0.1", 6001); if (fd >= 0) { pthread_mutex_lock(&g_mtx); g_fb_fd = fd; pthread_mutex_unlock(&g_mtx); } tot = 0; break; }
            if (n == 0) { usleep(1000000); tot = 0; break; }
            tot += (int32_t)n;
        }
        if (tot != FSIZE) continue;
        ANativeWindow_Buffer b;
        if (ANativeWindow_lock(w, &b, nullptr) != 0) { usleep(POLL_US); continue; }
        for (int32_t y = 0; y < FH && y < b.height; y++)
            memcpy((uint8_t*)b.bits + y * b.stride * BPP, g_buf + y * FW * BPP, FW * BPP);
        ANativeWindow_unlockAndPost(w);
        usleep(POLL_US);
    }
    pthread_mutex_lock(&g_mtx);
    if (g_fb_fd >= 0) { close(g_fb_fd); g_fb_fd = -1; }
    if (g_buf) { free(g_buf); g_buf = nullptr; }
    g_win = nullptr;
    pthread_mutex_unlock(&g_mtx);
    return nullptr;
}

static void x11_send(int fd, uint8_t op, uint8_t det, int16_t x, int16_t y) {
    if (fd < 0) return;
    uint8_t p[32]; memset(p, 0, 32);
    p[0]=op; p[1]=det; p[20]=(x&0xFF); p[21]=((x>>8)&0xFF);
    p[22]=(y&0xFF); p[23]=((y>>8)&0xFF); p[24]=p[20]; p[25]=p[21]; p[26]=p[22]; p[27]=p[23]; p[30]=1;
    send(fd, p, 32, MSG_NOSIGNAL);
}

extern "C" {
JNIEXPORT void JNICALL Java_com_custom_linuxlauncher_X11SurfaceView_startFrameReader(JNIEnv* env, jobject, jobject surface, jstring host, jint port) {
    ANativeWindow* w = ANativeWindow_fromSurface(env, surface);
    if (!w) { env->ReleaseStringUTFChars(host, env->GetStringUTFChars(host, nullptr)); return; }
    ANativeWindow_setBuffersGeometry(w, FW, FH, WINDOW_FORMAT_RGBA_8888);
    pthread_mutex_lock(&g_mtx); g_win = w; g_run.store(true); pthread_mutex_unlock(&g_mtx);
    env->ReleaseStringUTFChars(host, env->GetStringUTFChars(host, nullptr));
    pthread_create(&g_thread, nullptr, reader, nullptr);
}
JNIEXPORT void JNICALL Java_com_custom_linuxlauncher_X11SurfaceView_stopFrameReader(JNIEnv*, jobject) {
    g_run.store(false);
    struct timespec ts; clock_gettime(CLOCK_REALTIME, &ts); ts.tv_sec += 3;
    pthread_timedjoin_np(g_thread, nullptr, &ts);
    pthread_mutex_lock(&g_mtx);
    if (g_fb_fd >= 0) { close(g_fb_fd); g_fb_fd = -1; }
    if (g_in_fd >= 0) { close(g_in_fd); g_in_fd = -1; }
    if (g_win) { ANativeWindow_release(g_win); g_win = nullptr; }
    if (g_buf) { free(g_buf); g_buf = nullptr; }
    pthread_mutex_unlock(&g_mtx);
}
JNIEXPORT void JNICALL Java_com_custom_linuxlauncher_X11SurfaceView_sendNativeMotionEvent(JNIEnv*, jobject, jint action, jfloat x, jfloat y) {
    pthread_mutex_lock(&g_mtx); if (g_in_fd < 0) g_in_fd = tcp_connect("127.0.0.1", 6001); int fd = g_in_fd; pthread_mutex_unlock(&g_mtx);
    if (fd < 0) return;
    int16_t cx = (int16_t)x, cy = (int16_t)y;
    if (cx < 0) cx = 0; if (cx >= FW) cx = FW - 1; if (cy < 0) cy = 0; if (cy >= FH) cy = FH - 1;
    if (action == ADOWN) x11_send(fd, XBP, 1, cx, cy);
    else if (action == AUP) x11_send(fd, XBR, 1, cx, cy);
    else if (action == AMOVE) x11_send(fd, XMN, 0, cx, cy);
    else if (action == ACANCEL) x11_send(fd, XBR, 1, cx, cy);
    else x11_send(fd, XMN, 0, cx, cy);
}
JNIEXPORT void JNICALL Java_com_custom_linuxlauncher_X11SurfaceView_sendNativeKeyEvent(JNIEnv*, jobject, jint kc, jboolean press) {
    pthread_mutex_lock(&g_mtx); if (g_in_fd < 0) g_in_fd = tcp_connect("127.0.0.1", 6001); int fd = g_in_fd; pthread_mutex_unlock(&g_mtx);
    if (fd < 0) return;
    uint8_t k = 0;
    if (kc==29) k=38; else if (kc==30) k=56; else if (kc==32) k=40; else if (kc==33) k=26;
    else if (kc==34) k=41; else if (kc==36) k=43; else if (kc==37) k=31; else if (kc==38) k=44;
    else if (kc==39) k=45; else if (kc==40) k=46; else if (kc==42) k=57; else if (kc==43) k=32;
    else if (kc==44) k=33; else if (kc==45) k=24; else if (kc==46) k=27; else if (kc==47) k=39;
    else if (kc==48) k=28; else if (kc==50) k=55; else if (kc==51) k=25; else if (kc==52) k=53;
    else if (kc==53) k=29; else if (kc==54) k=52; else if (kc==7) k=10; else if (kc==8) k=11;
    else if (kc==9) k=12; else if (kc==10) k=13; else if (kc==11) k=14; else if (kc==12) k=15;
    else if (kc==13) k=16; else if (kc==14) k=17; else if (kc==15) k=18; else if (kc==16) k=19;
    else if (kc==62) k=36; else if (kc==66) k=65; else if (kc==67) k=22; else if (kc==112) k=9;
    if (k) x11_send(fd, press ? XKP : XKR, k, 0, 0);
}
}
