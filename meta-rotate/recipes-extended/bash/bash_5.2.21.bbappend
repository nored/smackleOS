# OE's shared Arm site file calls sigsetjmp missing. Bash then leaves "wait"
# with the caught signal still blocked, so a trap runs once and never again.
CACHED_CONFIGUREVARS:append:class-target = " bash_cv_func_sigsetjmp=present"

do_configure:append:class-target() {
    grep -Eq '^#define HAVE_POSIX_SIGSETJMP 1' ${B}/config.h ||
        bbfatal "Bash would lose signals after the first trap in wait"
}
