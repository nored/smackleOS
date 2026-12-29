/* SPDX-License-Identifier: MIT */
/* Identify both DRM devices without assuming Linux probe order. Test GPU
 * submission on demand. No modeset, page flip or backlight write here. */
#include "rotate-panel.h"
#include <fcntl.h>
#include <stdbool.h>
#include <time.h>
#include <unistd.h>
#include <xf86drm.h>
#include <xf86drmMode.h>
#include <gbm.h>
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GLES3/gl3.h>

static int driver(int fd, const char *name)
{
    drmVersionPtr v = drmGetVersion(fd);
    if (!v) return 0;
    int match = v->name && !strcmp(v->name, name);
    drmFreeVersion(v);
    return match;
}

static bool panel(int fd)
{
    drmModeRes *res = drmModeGetResources(fd);
    if (!res) return false;
    bool ok = false;
    for (int i = 0; i < res->count_connectors && !ok; i++) {
        drmModeConnector *c = drmModeGetConnector(fd, res->connectors[i]);
        if (!c) continue;
        if (c->connection == DRM_MODE_CONNECTED && c->connector_type == DRM_MODE_CONNECTOR_DSI &&
            c->count_encoders > 0) {
            for (int j = 0; j < c->count_modes; ++j) {
                drmModeModeInfo *m = &c->modes[j];
                if (m->hdisplay == ROTATE_EDGE && m->vdisplay == ROTATE_EDGE &&
                    m->clock == 38400 && m->htotal == 820 && m->vtotal == 777)
                    ok = true;
            }
        }
        drmModeFreeConnector(c);
    }
    drmModeFreeResources(res);
    return ok;
}

static int discover(bool render)
{
    char path[64];
    for (int i = 0; i < 64; i++) {
        snprintf(path, sizeof path, render ? "/dev/dri/renderD%d" : "/dev/dri/card%d",
                 render ? 128+i : i);
        int fd = open(path, O_RDWR | O_CLOEXEC);
        if (fd < 0) continue;
        bool ok = render ? driver(fd,"panfrost") : driver(fd,"sprd") && panel(fd);
        close(fd);
        if (ok) return i;
    }
    return -1;
}

static bool backlight(void)
{
    FILE *f = fopen("/sys/class/backlight/backlight/max_brightness","r");
    if (!f) return false;
    int top;
    bool ok = fscanf(f,"%d",&top) == 1 && top == ROTATE_TOP;
    fclose(f);
    return ok;
}

static bool draw(void)
{
    const char *vs = "#version 300 es\n"
        "void main(){ vec2 p=vec2((gl_VertexID<<1)&2,gl_VertexID&2);"
        " gl_Position=vec4(p*2.0-1.0,0.0,1.0); }";
    const char *fs = "#version 300 es\nprecision highp float; out vec4 color;"
        "void main(){color=gl_FragCoord.x<16.0?vec4(1,0,0,1):vec4(0,1,0,1);}";
    if (!rotate_g52(glGetString(GL_RENDERER))) return false;
    GLuint program = glCreateProgram();
    const GLenum types[] = { GL_VERTEX_SHADER, GL_FRAGMENT_SHADER };
    const char *sources[] = { vs, fs };
    for (int i = 0; i < 2; i++) {
        GLuint shader = glCreateShader(types[i]);
        glShaderSource(shader, 1, &sources[i], NULL);
        glCompileShader(shader);
        glAttachShader(program, shader);
        glDeleteShader(shader);
    }
    glLinkProgram(program);
    GLint linked = 0;
    glGetProgramiv(program, GL_LINK_STATUS, &linked);
    if (!linked) { glDeleteProgram(program); return false; }
    glUseProgram(program);
    glViewport(0,0,32,32);
    glDrawArrays(GL_TRIANGLES, 0, 3);
    GLubyte left[4] = {0}, right[4] = {0};
    glReadPixels(4,4,1,1,GL_RGBA,GL_UNSIGNED_BYTE,left);
    glReadPixels(28,4,1,1,GL_RGBA,GL_UNSIGNED_BYTE,right);
    glDeleteProgram(program);
    return glGetError() == GL_NO_ERROR && left[0] == 255 && !left[1] && !left[2] &&
           right[1] == 255 && !right[0] && !right[2];
}

static bool probe(int index)
{
    char path[64];
    snprintf(path, sizeof path, "/dev/dri/card%d", index);
    int fd = open(path, O_RDWR | O_CLOEXEC);
    if (fd < 0) return false;
    bool ok = false;
    struct gbm_device *dev = gbm_create_device(fd);
    struct gbm_surface *surface = NULL;
    EGLDisplay display = EGL_NO_DISPLAY;
    EGLContext ctx = EGL_NO_CONTEXT;
    EGLSurface win = EGL_NO_SURFACE;
    if (!dev) goto done;
    display = eglGetPlatformDisplay(EGL_PLATFORM_GBM_KHR,dev,NULL);
    if (display == EGL_NO_DISPLAY || !eglInitialize(display,NULL,NULL) ||
        !eglBindAPI(EGL_OPENGL_ES_API)) goto done;
    EGLConfig configs[64], config = NULL;
    EGLint n = 0, attributes[] = {EGL_SURFACE_TYPE,EGL_WINDOW_BIT,
        EGL_RENDERABLE_TYPE,EGL_OPENGL_ES3_BIT,EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,
        EGL_BLUE_SIZE,8,EGL_ALPHA_SIZE,8,EGL_NONE};
    if (!eglChooseConfig(display,attributes,configs,64,&n)) goto done;
    for (int i = 0; i < n; i++) {
        EGLint visual;
        if (eglGetConfigAttrib(display,configs[i],EGL_NATIVE_VISUAL_ID,&visual) &&
            visual == GBM_FORMAT_ARGB8888) { config = configs[i]; break; }
    }
    if (!config) goto done;
    surface = gbm_surface_create(dev,ROTATE_EDGE,ROTATE_EDGE,GBM_FORMAT_ARGB8888,
                                 GBM_BO_USE_SCANOUT | GBM_BO_USE_RENDERING);
    if (!surface) goto done;
    EGLint version[] = {EGL_CONTEXT_MAJOR_VERSION,3,EGL_NONE};
    ctx = eglCreateContext(display,config,EGL_NO_CONTEXT,version);
    win = eglCreateWindowSurface(display,config,(EGLNativeWindowType)surface,NULL);
    if (ctx == EGL_NO_CONTEXT || win == EGL_NO_SURFACE ||
        !eglMakeCurrent(display,win,win,ctx) || !draw() || !eglSwapBuffers(display,win)) goto done;
    struct gbm_bo *bo = gbm_surface_lock_front_buffer(surface);
    if (bo) {
        ok = gbm_bo_get_width(bo) == ROTATE_EDGE && gbm_bo_get_height(bo) == ROTATE_EDGE &&
             gbm_bo_get_format(bo) == GBM_FORMAT_ARGB8888 && gbm_bo_get_handle(bo).u32 != 0;
        gbm_surface_release_buffer(surface,bo);
    }
done:
    if (display != EGL_NO_DISPLAY) {
        eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
        if (win != EGL_NO_SURFACE) eglDestroySurface(display,win);
        if (ctx != EGL_NO_CONTEXT) eglDestroyContext(display,ctx);
        eglTerminate(display);
    }
    if (surface) gbm_surface_destroy(surface);
    if (dev) gbm_device_destroy(dev);
    close(fd);
    return ok;
}

int main(int argc, char **argv)
{
    if (argc != 2) return 2;
    bool wait = !strcmp(argv[1],"--wait");
    if (!wait && strcmp(argv[1],"--probe")) return 2;
    for (int attempt = 0; attempt < (wait ? 100 : 1); ++attempt) {
        int index = discover(false);
        if (index >= 0 && discover(true) >= 0 && backlight()) {
            if (wait) { printf("%d\n",index); return 0; }
            if (!probe(index)) {
                fprintf(stderr,"Panfrost GLES3 or GBM check failed\n");
                return 1;
            }
            puts("SPRD 720x720 DSI, Mali-G52 Panfrost shader readback and GBM buffer verified");
            return 0;
        }
        if (wait) usleep(50000);
    }
    fprintf(stderr,"Missing SPRD panel, Panfrost render node or PWM range\n");
    return 1;
}
