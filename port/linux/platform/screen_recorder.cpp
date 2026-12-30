// Screen recorder: the GL side of the Android recorder.
//
// GameActivity's ScreenRecorder.java configures the hardware encoder and
// drains its output. This file copies the game's back buffer into one of three
// textures shared with an encoder GL context, and draws each captured frame
// into the encoder's input surface on a separate thread. The game's GL thread
// never waits for the encoder: it takes a free slot or drops the frame, and a
// GL fence tells the encoder context when the copy is complete.
//
// The session's GL objects are created and deleted on the game's GL thread.
// A stop that does not finish in time abandons the encoder thread instead of
// blocking the UI.

#if defined(__ANDROID__)

#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GLES2/gl2.h>
#include <android/native_window.h>
#include <SDL_system.h>

#include <pthread.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include <unistd.h>

#ifndef EGL_RECORDABLE_ANDROID
#define EGL_RECORDABLE_ANDROID 0x3142
#endif
#ifndef EGL_SYNC_FENCE_KHR
#define EGL_SYNC_FENCE_KHR 0x30F9
#endif

#define REC_SLOT_COUNT 3
#define REC_DEFAULT_FPS 60
#define REC_CLEANUP_QUEUE_SIZE 96
#define REC_TOGGLE_MESSAGE 0x8005
#define REC_AUDIO_RING_SIZE (256 * 1024)
#define REC_AUDIO_RING_MASK (REC_AUDIO_RING_SIZE - 1)

typedef void *RecorderSync;
typedef RecorderSync (*CreateSyncProc)(EGLDisplay, EGLenum, const EGLint *);
typedef EGLint (*ClientWaitSyncProc)(EGLDisplay, RecorderSync, EGLint, uint64_t);
typedef EGLBoolean (*DestroySyncProc)(EGLDisplay, RecorderSync);
typedef void (*PresentationTimeProc)(EGLDisplay, EGLSurface, int64_t);

#define REC_SLOT_FREE 0
#define REC_SLOT_RENDERING 3
#define REC_SLOT_READY 1
#define REC_SLOT_ENCODING 2

struct RecorderSession {
    ANativeWindow *window;
    int encWidth;
    int encHeight;
    int generation;

    EGLDisplay display;
    EGLContext shareContext;
    EGLContext eglContext;
    EGLSurface eglSurface;
    GLuint program;
    GLuint vbo;
    GLuint textureSlot;
    GLint uniformTexture;

    GLuint slotTexture[REC_SLOT_COUNT];
    GLuint slotFbo[REC_SLOT_COUNT];
    volatile int slotState[REC_SLOT_COUNT];
    unsigned long long slotTimeNs[REC_SLOT_COUNT];
    RecorderSync slotFence[REC_SLOT_COUNT];

    volatile int stop;
    volatile int failed;
    volatile int abandoned;
    volatile int glInitDone;
    char error[256];
    unsigned long long startNs;
    unsigned long long lastCaptureNs;
    unsigned long long captureIntervalNs;
    pthread_t thread;
};

namespace
{
pthread_mutex_t s_lock = PTHREAD_MUTEX_INITIALIZER;
RecorderSession *s_session;
int s_generation;
volatile int s_readyGen;
volatile int s_exitedGen;
char s_pendingError[256];

EGLDisplay s_gameDisplay = EGL_NO_DISPLAY;
EGLContext s_gameContext = EGL_NO_CONTEXT;
volatile int s_gameWidth;
volatile int s_gameHeight;

GLuint s_cleanupTexture[REC_CLEANUP_QUEUE_SIZE];
GLuint s_cleanupFbo[REC_CLEANUP_QUEUE_SIZE];
int s_cleanupCount;

CreateSyncProc s_createSync;
ClientWaitSyncProc s_clientWaitSync;
DestroySyncProc s_destroySync;
PresentationTimeProc s_presentationTime;
volatile int s_procsLoaded;

// Game audio tap state. OpenAL's mixer thread is the only writer; the Java
// recorder worker is the only reader. s_audioRate/s_audioChannels are published
// on every tap call so a recording can find out the format when it starts.
unsigned char s_audioRing[REC_AUDIO_RING_SIZE];
volatile unsigned int s_audioWrite;
volatile unsigned int s_audioRead;
volatile unsigned int s_audioRate;
volatile unsigned int s_audioChannels;
volatile int s_audioRecording;
volatile int s_audioHasFirst;
volatile unsigned long long s_audioStartNs;
volatile unsigned long long s_audioFirstOffsetUs;

unsigned long long NowNs()
{
    struct timespec now;
    clock_gettime(CLOCK_MONOTONIC, &now);
    return (unsigned long long)now.tv_sec * 1000000000ULL + (unsigned long long)now.tv_nsec;
}

int SlotLoad(volatile int *slot)
{
    return __atomic_load_n(slot, __ATOMIC_ACQUIRE);
}

void SlotStore(volatile int *slot, int value)
{
    __atomic_store_n(slot, value, __ATOMIC_RELEASE);
}

bool SlotClaim(volatile int *slot, int from, int to)
{
    int expected = from;
    return __atomic_compare_exchange_n(slot, &expected, to, false, __ATOMIC_ACQ_REL, __ATOMIC_ACQUIRE);
}

void EnsureProcs()
{
    if (__atomic_load_n(&s_procsLoaded, __ATOMIC_ACQUIRE))
        return;
    s_createSync = (CreateSyncProc)eglGetProcAddress("eglCreateSyncKHR");
    s_clientWaitSync = (ClientWaitSyncProc)eglGetProcAddress("eglClientWaitSyncKHR");
    s_destroySync = (DestroySyncProc)eglGetProcAddress("eglDestroySyncKHR");
    s_presentationTime = (PresentationTimeProc)eglGetProcAddress("eglPresentationTimeANDROID");
    __atomic_store_n(&s_procsLoaded, 1, __ATOMIC_RELEASE);
}

bool HaveFence()
{
    return s_createSync != NULL && s_clientWaitSync != NULL && s_destroySync != NULL;
}

void SetPendingErrorLocked(const char *message)
{
    if (message)
        snprintf(s_pendingError, sizeof(s_pendingError), "%s", message);
}

void SetSessionError(RecorderSession *session, const char *message)
{
    if (!session->failed)
        snprintf(session->error, sizeof(session->error), "%s", message);
    __atomic_store_n(&session->failed, 1, __ATOMIC_RELEASE);
}

void QueueCleanupLocked(RecorderSession *session)
{
    for (int i = 0; i < REC_SLOT_COUNT; i++) {
        if (s_cleanupCount >= REC_CLEANUP_QUEUE_SIZE)
            return;
        s_cleanupTexture[s_cleanupCount] = session->slotTexture[i];
        s_cleanupFbo[s_cleanupCount] = session->slotFbo[i];
        s_cleanupCount++;
    }
}

GLuint CompileShader(GLenum type, const char *source)
{
    GLuint shader = glCreateShader(type);
    if (!shader)
        return 0;
    glShaderSource(shader, 1, &source, NULL);
    glCompileShader(shader);
    GLint compiled = 0;
    glGetShaderiv(shader, GL_COMPILE_STATUS, &compiled);
    if (!compiled) {
        glDeleteShader(shader);
        return 0;
    }
    return shader;
}

bool BuildProgram(RecorderSession *session)
{
    static const char *vertexSource =
        "attribute vec2 a_pos;\n"
        "attribute vec2 a_uv;\n"
        "varying vec2 v_uv;\n"
        "void main() {\n"
        "    v_uv = a_uv;\n"
        "    gl_Position = vec4(a_pos, 0.0, 1.0);\n"
        "}\n";
    static const char *fragmentSource =
        "precision mediump float;\n"
        "varying vec2 v_uv;\n"
        "uniform sampler2D u_tex;\n"
        "void main() {\n"
        "    gl_FragColor = texture2D(u_tex, v_uv);\n"
        "}\n";

    GLuint vertex = CompileShader(GL_VERTEX_SHADER, vertexSource);
    if (!vertex)
        return false;
    GLuint fragment = CompileShader(GL_FRAGMENT_SHADER, fragmentSource);
    if (!fragment) {
        glDeleteShader(vertex);
        return false;
    }
    GLuint program = glCreateProgram();
    if (!program) {
        glDeleteShader(vertex);
        glDeleteShader(fragment);
        return false;
    }
    glAttachShader(program, vertex);
    glAttachShader(program, fragment);
    glBindAttribLocation(program, 0, "a_pos");
    glBindAttribLocation(program, 1, "a_uv");
    glLinkProgram(program);
    GLint linked = 0;
    glGetProgramiv(program, GL_LINK_STATUS, &linked);
    glDeleteShader(vertex);
    glDeleteShader(fragment);
    if (!linked) {
        glDeleteProgram(program);
        return false;
    }
    session->program = program;
    session->uniformTexture = glGetUniformLocation(program, "u_tex");

    static const GLfloat vertices[] = {
        -1.0f, -1.0f, 0.0f, 0.0f,
         1.0f, -1.0f, 1.0f, 0.0f,
        -1.0f,  1.0f, 0.0f, 1.0f,
         1.0f,  1.0f, 1.0f, 1.0f,
    };
    glGenBuffers(1, &session->vbo);
    if (!session->vbo) {
        glDeleteProgram(program);
        session->program = 0;
        return false;
    }
    glBindBuffer(GL_ARRAY_BUFFER, session->vbo);
    glBufferData(GL_ARRAY_BUFFER, sizeof(vertices), vertices, GL_STATIC_DRAW);
    return true;
}

bool ChooseRecordableConfig(EGLDisplay display, EGLConfig *config)
{
    const EGLint withAlpha[] = {
        EGL_SURFACE_TYPE, EGL_WINDOW_BIT,
        EGL_RED_SIZE, 8,
        EGL_GREEN_SIZE, 8,
        EGL_BLUE_SIZE, 8,
        EGL_ALPHA_SIZE, 8,
        EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
        EGL_RECORDABLE_ANDROID, 1,
        EGL_NONE
    };
    const EGLint withoutAlpha[] = {
        EGL_SURFACE_TYPE, EGL_WINDOW_BIT,
        EGL_RED_SIZE, 8,
        EGL_GREEN_SIZE, 8,
        EGL_BLUE_SIZE, 8,
        EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
        EGL_RECORDABLE_ANDROID, 1,
        EGL_NONE
    };
    EGLint count = 0;
    if (eglChooseConfig(display, withAlpha, config, 1, &count) && count > 0)
        return true;
    count = 0;
    return eglChooseConfig(display, withoutAlpha, config, 1, &count) && count > 0;
}

bool EncoderSetup(RecorderSession *session)
{
    session->eglContext = EGL_NO_CONTEXT;
    session->eglSurface = EGL_NO_SURFACE;

    EGLConfig config;
    if (session->display == EGL_NO_DISPLAY || session->shareContext == EGL_NO_CONTEXT) {
        SetSessionError(session, "Recording failed: the game is not drawing yet.");
        return false;
    }
    if (!ChooseRecordableConfig(session->display, &config)) {
        SetSessionError(session, "Recording failed: no recordable video surface format.");
        return false;
    }
    const EGLint contextAttribs[] = {EGL_CONTEXT_CLIENT_VERSION, 2, EGL_NONE};
    session->eglContext = eglCreateContext(session->display, config, session->shareContext, contextAttribs);
    if (session->eglContext == EGL_NO_CONTEXT) {
        SetSessionError(session, "Recording failed: cannot create the video GL context.");
        return false;
    }
    session->eglSurface = eglCreateWindowSurface(session->display, config, session->window, NULL);
    if (session->eglSurface == EGL_NO_SURFACE) {
        SetSessionError(session, "Recording failed: cannot create the video GL surface.");
        return false;
    }
    if (!eglMakeCurrent(session->display, session->eglSurface, session->eglSurface, session->eglContext)) {
        SetSessionError(session, "Recording failed: cannot activate the video GL context.");
        return false;
    }
    if (!BuildProgram(session)) {
        SetSessionError(session, "Recording failed: cannot build the video shader.");
        return false;
    }
    return true;
}

void EncoderTeardown(RecorderSession *session)
{
    pthread_mutex_lock(&s_lock);
    for (int i = 0; i < REC_SLOT_COUNT; i++) {
        RecorderSync fence = session->slotFence[i];
        session->slotFence[i] = NULL;
        SlotStore(&session->slotState[i], REC_SLOT_FREE);
        if (fence && session->display != EGL_NO_DISPLAY && s_destroySync)
            s_destroySync(session->display, fence);
    }
    pthread_mutex_unlock(&s_lock);

    if (session->display != EGL_NO_DISPLAY) {
        eglMakeCurrent(session->display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
        if (session->eglSurface != EGL_NO_SURFACE)
            eglDestroySurface(session->display, session->eglSurface);
        if (session->eglContext != EGL_NO_CONTEXT)
            eglDestroyContext(session->display, session->eglContext);
    }
    if (session->window) {
        ANativeWindow_release(session->window);
        session->window = NULL;
    }
}

void DestroyPendingFence(RecorderSession *session, int slot)
{
    RecorderSync fence = session->slotFence[slot];
    session->slotFence[slot] = NULL;
    if (fence && session->display != EGL_NO_DISPLAY && s_destroySync)
        s_destroySync(session->display, fence);
}

void DiscardOlderReadySlots(RecorderSession *session, int keep)
{
    for (int i = 0; i < REC_SLOT_COUNT; i++) {
        if (i == keep)
            continue;
        if (SlotClaim(&session->slotState[i], REC_SLOT_READY, REC_SLOT_FREE))
            DestroyPendingFence(session, i);
    }
}

void EncoderLoop(RecorderSession *session)
{
    bool fences = HaveFence();
    while (!session->stop && !session->failed) {
        int chosen = -1;
        unsigned long long newest = 0;
        for (int i = 0; i < REC_SLOT_COUNT; i++) {
            if (SlotLoad(&session->slotState[i]) != REC_SLOT_READY)
                continue;
            if (chosen < 0 || session->slotTimeNs[i] >= newest) {
                chosen = i;
                newest = session->slotTimeNs[i];
            }
        }
        if (chosen < 0) {
            usleep(1000);
            continue;
        }
        if (!SlotClaim(&session->slotState[chosen], REC_SLOT_READY, REC_SLOT_ENCODING))
            continue;
        DiscardOlderReadySlots(session, chosen);

        if (fences) {
            RecorderSync fence = session->slotFence[chosen];
            session->slotFence[chosen] = NULL;
            if (fence) {
                s_clientWaitSync(session->display, fence, 0, 1000000000ULL);
                s_destroySync(session->display, fence);
            }
        }

        glViewport(0, 0, session->encWidth, session->encHeight);
        glDisable(GL_BLEND);
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_CULL_FACE);
        glDisable(GL_SCISSOR_TEST);
        glColorMask(GL_TRUE, GL_TRUE, GL_TRUE, GL_TRUE);
        glUseProgram(session->program);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, session->slotTexture[chosen]);
        glUniform1i(session->uniformTexture, 0);
        glBindBuffer(GL_ARRAY_BUFFER, session->vbo);
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0, 2, GL_FLOAT, GL_FALSE, 16, (const void *)0);
        glEnableVertexAttribArray(1);
        glVertexAttribPointer(1, 2, GL_FLOAT, GL_FALSE, 16, (const void *)(2 * sizeof(GLfloat)));
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);

        unsigned long long timeNs = session->slotTimeNs[chosen];
        if (timeNs < session->startNs)
            timeNs = session->startNs;
        if (s_presentationTime)
            s_presentationTime(session->display, session->eglSurface, (int64_t)(timeNs - session->startNs));
        if (!eglSwapBuffers(session->display, session->eglSurface) && !session->stop) {
            SetSessionError(session, "Recording failed: the video encoder did not accept frames.");
            SlotStore(&session->slotState[chosen], REC_SLOT_FREE);
            break;
        }
        SlotStore(&session->slotState[chosen], REC_SLOT_FREE);
    }
}

void FinalizeSession(RecorderSession *session)
{
    pthread_mutex_lock(&s_lock);
    if (s_session == session) {
        s_session = NULL;
        __atomic_store_n(&s_audioRecording, 0, __ATOMIC_RELEASE);
        if (__atomic_load_n(&session->failed, __ATOMIC_ACQUIRE) && !session->abandoned)
            SetPendingErrorLocked(session->error[0] ? session->error : "Recording failed.");
        s_exitedGen = session->generation;
    }
    if (session->glInitDone)
        QueueCleanupLocked(session);
    pthread_mutex_unlock(&s_lock);
    free(session);
}

void *EncoderThreadMain(void *arg)
{
    RecorderSession *session = (RecorderSession *)arg;
    bool ready = EncoderSetup(session);
    if (ready) {
        pthread_mutex_lock(&s_lock);
        if (s_session == session && !session->abandoned)
            s_readyGen = session->generation;
        pthread_mutex_unlock(&s_lock);
        EncoderLoop(session);
    } else {
        __atomic_store_n(&session->failed, 1, __ATOMIC_RELEASE);
    }
    EncoderTeardown(session);
    FinalizeSession(session);
    return NULL;
}

bool InitSlots(RecorderSession *session)
{
    GLint savedFbo = 0;
    GLint savedViewport[4] = {0, 0, 0, 0};
    GLint savedActive = GL_TEXTURE0;
    GLint savedTexture = 0;
    glGetIntegerv(GL_FRAMEBUFFER_BINDING, &savedFbo);
    glGetIntegerv(GL_VIEWPORT, savedViewport);
    glGetIntegerv(GL_ACTIVE_TEXTURE, &savedActive);
    glActiveTexture(GL_TEXTURE0);
    glGetIntegerv(GL_TEXTURE_BINDING_2D, &savedTexture);

    session->glInitDone = 1;
    bool ok = true;
    for (int i = 0; i < REC_SLOT_COUNT && ok; i++) {
        glGenTextures(1, &session->slotTexture[i]);
        glBindTexture(GL_TEXTURE_2D, session->slotTexture[i]);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, session->encWidth, session->encHeight, 0, GL_RGBA,
                     GL_UNSIGNED_BYTE, NULL);
        glGenFramebuffers(1, &session->slotFbo[i]);
        glBindFramebuffer(GL_FRAMEBUFFER, session->slotFbo[i]);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D,
                               session->slotTexture[i], 0);
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE)
            ok = false;
    }

    glBindFramebuffer(GL_FRAMEBUFFER, savedFbo);
    glViewport(savedViewport[0], savedViewport[1], savedViewport[2], savedViewport[3]);
    glBindTexture(GL_TEXTURE_2D, savedTexture);
    glActiveTexture(savedActive);
    if (!ok)
        SetSessionError(session, "Recording failed: no offscreen capture texture.");
    return ok;
}

} // namespace

// Called on the game's GL thread at each swap. Keeps the current EGL context
// and back buffer's size for the next recording, and deletes GL objects from
// finished sessions.
extern "C" void PortRecorderNoteFrame(int width, int height)
{
    EnsureProcs();
    s_gameWidth = width;
    s_gameHeight = height;
    EGLDisplay display = eglGetCurrentDisplay();
    EGLContext context = eglGetCurrentContext();
    if (display != s_gameDisplay || context != s_gameContext) {
        pthread_mutex_lock(&s_lock);
        s_gameDisplay = display;
        s_gameContext = context;
        pthread_mutex_unlock(&s_lock);
    }

    pthread_mutex_lock(&s_lock);
    GLuint textures[REC_CLEANUP_QUEUE_SIZE];
    GLuint fbos[REC_CLEANUP_QUEUE_SIZE];
    int count = s_cleanupCount;
    for (int i = 0; i < count; i++) {
        textures[i] = s_cleanupTexture[i];
        fbos[i] = s_cleanupFbo[i];
    }
    s_cleanupCount = 0;
    pthread_mutex_unlock(&s_lock);
    for (int i = 0; i < count; i++) {
        if (textures[i])
            glDeleteTextures(1, &textures[i]);
        if (fbos[i])
            glDeleteFramebuffers(1, &fbos[i]);
    }
}

// Called on the game's GL thread. Returns true with the lock still held when
// the caller must draw into *fbo and then call PortRecorderEndCapture.
extern "C" int PortRecorderBeginCapture(int *slotIndex, GLuint *fbo, GLuint *texture, int *width, int *height)
{
    if (pthread_mutex_trylock(&s_lock) != 0)
        return 0;
    RecorderSession *session = s_session;
    if (!session || session->stop || __atomic_load_n(&session->failed, __ATOMIC_ACQUIRE)) {
        pthread_mutex_unlock(&s_lock);
        return 0;
    }
    unsigned long long now = NowNs();
    if (session->lastCaptureNs && now - session->lastCaptureNs < session->captureIntervalNs) {
        pthread_mutex_unlock(&s_lock);
        return 0;
    }
    if (!session->glInitDone && !InitSlots(session)) {
        pthread_mutex_unlock(&s_lock);
        return 0;
    }
    int slot = -1;
    for (int i = 0; i < REC_SLOT_COUNT; i++) {
        if (SlotClaim(&session->slotState[i], REC_SLOT_FREE, REC_SLOT_RENDERING)) {
            slot = i;
            break;
        }
    }
    if (slot < 0) {
        pthread_mutex_unlock(&s_lock);
        return 0;
    }
    session->lastCaptureNs = now;
    *slotIndex = slot;
    *fbo = session->slotFbo[slot];
    *texture = session->slotTexture[slot];
    *width = session->encWidth;
    *height = session->encHeight;
    return 1;
}

// Called on the game's GL thread after drawing into the slot. The capture
// fence is created first and then glFlush submits the commands so the encoder
// context can wait on it. Releasing the lock lets a stop finish.
extern "C" void PortRecorderEndCapture(int slotIndex, int submitted)
{
    RecorderSession *session = s_session;
    if (!session) {
        pthread_mutex_unlock(&s_lock);
        return;
    }
    if (submitted) {
        RecorderSync fence = NULL;
        if (HaveFence()) {
            EGLDisplay display = eglGetCurrentDisplay();
            if (display != EGL_NO_DISPLAY) {
                static const EGLint attribs[] = {EGL_NONE};
                fence = s_createSync(display, EGL_SYNC_FENCE_KHR, attribs);
            }
        }
        glFlush();
        if (!fence)
            glFinish();
        session->slotFence[slotIndex] = fence;
        session->slotTimeNs[slotIndex] = NowNs();
        SlotStore(&session->slotState[slotIndex], REC_SLOT_READY);
    } else {
        SlotStore(&session->slotState[slotIndex], REC_SLOT_FREE);
    }
    pthread_mutex_unlock(&s_lock);
}

// Called from F9 in osw_linux.cpp's key handler. The recorder itself lives on
// the Java side, so this only posts the toggle to GameActivity.
extern "C" void PortRecorderRequestToggle(void)
{
    SDL_AndroidSendMessage(REC_TOGGLE_MESSAGE, 1);
}

// Called on OpenAL Soft's mixer thread (patched alc/backends/opensl.cpp) with
// the final mixed output: 16-bit signed PCM, 1 or 2 channels. Copies what fits
// into the ring without locking or allocating; the recorder worker drains it.
extern "C" void PortRecorderAudioTap(const void *data, unsigned frames, unsigned sampleRate,
                                     unsigned channels)
{
    if (!data || !frames || sampleRate == 0 || (channels != 1 && channels != 2))
        return;
    if (__atomic_load_n(&s_audioRate, __ATOMIC_RELAXED) != sampleRate)
        __atomic_store_n(&s_audioRate, sampleRate, __ATOMIC_RELAXED);
    if (__atomic_load_n(&s_audioChannels, __ATOMIC_RELAXED) != channels)
        __atomic_store_n(&s_audioChannels, channels, __ATOMIC_RELAXED);
    if (!__atomic_load_n(&s_audioRecording, __ATOMIC_ACQUIRE))
        return;

    unsigned int frameBytes = channels * 2u;
    unsigned int bytes = frames * frameBytes;
    unsigned int write = __atomic_load_n(&s_audioWrite, __ATOMIC_RELAXED);
    unsigned int read = __atomic_load_n(&s_audioRead, __ATOMIC_ACQUIRE);
    unsigned int used = write - read;
    if (used >= REC_AUDIO_RING_SIZE)
        return;
    unsigned int freeBytes = REC_AUDIO_RING_SIZE - used;
    if (bytes > freeBytes)
        bytes = (freeBytes / frameBytes) * frameBytes;
    if (!bytes)
        return;

    if (!__atomic_load_n(&s_audioHasFirst, __ATOMIC_ACQUIRE)) {
        unsigned long long now = NowNs();
        unsigned long long start = __atomic_load_n(&s_audioStartNs, __ATOMIC_ACQUIRE);
        unsigned long long offsetUs = now > start ? (now - start) / 1000ULL : 0ULL;
        __atomic_store_n(&s_audioFirstOffsetUs, offsetUs, __ATOMIC_RELEASE);
        __atomic_store_n(&s_audioHasFirst, 1, __ATOMIC_RELEASE);
    }

    const unsigned char *src = (const unsigned char *)data;
    unsigned int pos = write & REC_AUDIO_RING_MASK;
    unsigned int first = REC_AUDIO_RING_SIZE - pos;
    if (first > bytes)
        first = bytes;
    memcpy(s_audioRing + pos, src, first);
    if (bytes > first)
        memcpy(s_audioRing, src + first, bytes - first);
    __atomic_store_n(&s_audioWrite, write + bytes, __ATOMIC_RELEASE);
}

// Format of the game audio as {sampleRate << 32 | channels}, or 0 when the
// game has no audio output (sound off or OpenAL's null backend).
extern "C" unsigned long long PortRecorderAudioFormat(void)
{
    unsigned int rate = __atomic_load_n(&s_audioRate, __ATOMIC_RELAXED);
    unsigned int channels = __atomic_load_n(&s_audioChannels, __ATOMIC_RELAXED);
    if (!rate || (channels != 1 && channels != 2))
        return 0ULL;
    return ((unsigned long long)rate << 32) | channels;
}

// Time of the first captured audio chunk since the recording started, in
// microseconds. Aligns audio timestamps with the video's clock.
extern "C" unsigned long long PortRecorderAudioStartOffsetUs(void)
{
    if (!__atomic_load_n(&s_audioHasFirst, __ATOMIC_ACQUIRE))
        return 0ULL;
    return __atomic_load_n(&s_audioFirstOffsetUs, __ATOMIC_ACQUIRE);
}

extern "C" int PortRecorderAudioRead(unsigned char *buffer, int size)
{
    if (!buffer || size <= 0)
        return 0;
    unsigned int read = __atomic_load_n(&s_audioRead, __ATOMIC_RELAXED);
    unsigned int write = __atomic_load_n(&s_audioWrite, __ATOMIC_ACQUIRE);
    unsigned int used = write - read;
    if (!used)
        return 0;
    unsigned int channels = __atomic_load_n(&s_audioChannels, __ATOMIC_RELAXED);
    if (channels != 1 && channels != 2)
        return 0;
    unsigned int frameBytes = channels * 2u;
    unsigned int bytes = (unsigned int)size;
    if (bytes > used)
        bytes = used;
    bytes = (bytes / frameBytes) * frameBytes;
    if (!bytes)
        return 0;
    unsigned int pos = read & REC_AUDIO_RING_MASK;
    unsigned int first = REC_AUDIO_RING_SIZE - pos;
    if (first > bytes)
        first = bytes;
    memcpy(buffer, s_audioRing + pos, first);
    if (bytes > first)
        memcpy(buffer + first, s_audioRing, bytes - first);
    __atomic_store_n(&s_audioRead, read + bytes, __ATOMIC_RELEASE);
    return (int)bytes;
}

extern "C" long long PortRecorderSourceSize(void)
{
    int width = s_gameWidth;
    int height = s_gameHeight;
    return ((long long)width << 32) | (unsigned int)height;
}

// Takes ownership of nativeWindow. Returns 0 when the encoder thread is ready,
// else -1 with the reason in PortRecorderTakeError. fps is the capture rate,
// clamped to the 1..60 range.
extern "C" int PortRecorderStart(ANativeWindow *nativeWindow, int width, int height, int fps)
{
    EnsureProcs();
    if (fps < 1)
        fps = REC_DEFAULT_FPS;
    if (fps > REC_DEFAULT_FPS)
        fps = REC_DEFAULT_FPS;
    if (!nativeWindow || width <= 0 || height <= 0) {
        if (nativeWindow)
            ANativeWindow_release(nativeWindow);
        pthread_mutex_lock(&s_lock);
        SetPendingErrorLocked("Recording failed: invalid video surface.");
        pthread_mutex_unlock(&s_lock);
        return -1;
    }

    RecorderSession *session = (RecorderSession *)calloc(1, sizeof(RecorderSession));
    if (!session) {
        ANativeWindow_release(nativeWindow);
        pthread_mutex_lock(&s_lock);
        SetPendingErrorLocked("Recording failed: out of memory.");
        pthread_mutex_unlock(&s_lock);
        return -1;
    }

    pthread_mutex_lock(&s_lock);
    if (s_session || s_gameDisplay == EGL_NO_DISPLAY || s_gameContext == EGL_NO_CONTEXT) {
        SetPendingErrorLocked(s_session ? "Recording is already active."
                                        : "Recording failed: the game is not drawing yet.");
        pthread_mutex_unlock(&s_lock);
        free(session);
        ANativeWindow_release(nativeWindow);
        return -1;
    }
    int generation = ++s_generation;
    session->window = nativeWindow;
    session->encWidth = width;
    session->encHeight = height;
    session->display = s_gameDisplay;
    session->shareContext = s_gameContext;
    session->generation = generation;
    session->startNs = NowNs();
    session->captureIntervalNs = 1000000000ULL / (unsigned long long)fps;
    __atomic_store_n(&s_audioRecording, 0, __ATOMIC_RELEASE);
    __atomic_store_n(&s_audioRead, 0, __ATOMIC_RELAXED);
    __atomic_store_n(&s_audioWrite, 0, __ATOMIC_RELAXED);
    __atomic_store_n(&s_audioHasFirst, 0, __ATOMIC_RELAXED);
    __atomic_store_n(&s_audioFirstOffsetUs, 0ULL, __ATOMIC_RELAXED);
    __atomic_store_n(&s_audioStartNs, session->startNs, __ATOMIC_RELEASE);
    s_session = session;
    __atomic_store_n(&s_audioRecording, 1, __ATOMIC_RELEASE);
    pthread_mutex_unlock(&s_lock);

    pthread_t thread;
    pthread_attr_t attr;
    pthread_attr_init(&attr);
    pthread_attr_setdetachstate(&attr, PTHREAD_CREATE_DETACHED);
    int created = pthread_create(&thread, &attr, EncoderThreadMain, session);
    pthread_attr_destroy(&attr);
    if (created != 0) {
        pthread_mutex_lock(&s_lock);
        if (s_session == session)
            s_session = NULL;
        __atomic_store_n(&s_audioRecording, 0, __ATOMIC_RELEASE);
        s_exitedGen = generation;
        SetPendingErrorLocked("Recording failed: cannot start the encoder thread.");
        pthread_mutex_unlock(&s_lock);
        ANativeWindow_release(nativeWindow);
        free(session);
        return -1;
    }

    // The detach thread owns the session from here; only use the local generation.
    for (int i = 0; i < 300; i++) {
        int ready, exited;
        pthread_mutex_lock(&s_lock);
        ready = s_readyGen == generation;
        exited = s_exitedGen == generation;
        pthread_mutex_unlock(&s_lock);
        if (ready)
            return 0;
        if (exited)
            return -1;
        usleep(10000);
    }

    pthread_mutex_lock(&s_lock);
    if (s_session) {
        s_session->abandoned = 1;
        s_session->stop = 1;
        s_session = NULL;
    }
    __atomic_store_n(&s_audioRecording, 0, __ATOMIC_RELEASE);
    SetPendingErrorLocked("Recording failed: video setup timed out.");
    pthread_mutex_unlock(&s_lock);
    return -1;
}

extern "C" void PortRecorderRequestStop(void)
{
    pthread_mutex_lock(&s_lock);
    if (s_session)
        __atomic_store_n(&s_session->stop, 1, __ATOMIC_RELEASE);
    pthread_mutex_unlock(&s_lock);
}

extern "C" int PortRecorderIsActive(void)
{
    pthread_mutex_lock(&s_lock);
    int active = s_session != NULL;
    pthread_mutex_unlock(&s_lock);
    return active;
}

extern "C" int PortRecorderTakeError(char *buffer, int size)
{
    if (!buffer || size <= 0)
        return 0;
    pthread_mutex_lock(&s_lock);
    int had = s_pendingError[0] != 0;
    if (had) {
        snprintf(buffer, (size_t)size, "%s", s_pendingError);
        s_pendingError[0] = 0;
    } else {
        buffer[0] = 0;
    }
    pthread_mutex_unlock(&s_lock);
    return had;
}

// Stops waiting for a stuck encoder thread; the app continues without it.
extern "C" void PortRecorderAbandon(void)
{
    pthread_mutex_lock(&s_lock);
    if (s_session) {
        s_session->abandoned = 1;
        __atomic_store_n(&s_session->stop, 1, __ATOMIC_RELEASE);
        s_session = NULL;
    }
    __atomic_store_n(&s_audioRecording, 0, __ATOMIC_RELEASE);
    pthread_mutex_unlock(&s_lock);
}

// Called when the game's main function returns.
extern "C" void PortRecorderShutdown(void)
{
    PortRecorderRequestStop();
    for (int i = 0; i < 200; i++) {
        if (!PortRecorderIsActive())
            return;
        usleep(10000);
    }
    if (PortRecorderIsActive())
        PortRecorderAbandon();
}

#endif
