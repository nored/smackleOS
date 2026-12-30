# SPDX-License-Identifier: GPL-3.0-only
# Sourced by launch.sh in the private mount namespace. Only Bash owns
# the foreground UI child and knows the port's current process group.
ROTATE_UI=
ROTATE_STOP=
ROTATE_FAILED=
ROTATE_PORT_STUCK=
ROTATE_RUN=/run/rotate-session

rotate_port_gone() {
    local i=0 file stat state parent group rest
    while kill -0 -- "-$1" 2>/dev/null; do
        if [ "$i" -ge 20 ]; then
            # Zombies wait for init but no longer own a DRM or input fd.
            for file in /proc/[0-9]*/stat; do
                IFS= read -r stat 2>/dev/null < "$file" || continue
                read -r state parent group rest <<< "${stat##*) }"
                if [ "$group" = "$1" ] && [ "$state" != Z ] && [ "$state" != X ]; then
                    return 1
                fi
            done
            return 0
        fi
        sleep 0.1
        i=$((i + 1))
    done
    return 0
}

rotate_signal() {
    [ -z "$ROTATE_STOP" ] || return 0
    ROTATE_STOP=1
    if [ -n "$ROTATE_UI" ]; then
        # The launcher sends STOP and waits for Diatom's save and EXIT.
        kill -TERM "$ROTATE_UI" 2>/dev/null || :
    elif [ -n "$PORT_PID" ]; then
        PORT_WOKE=1
        port_end
    fi
}

rotate_launcher() {
    local rc
    [ -z "$ROTATE_STOP" ] || return 0
    ./smackleos.elf >> "$LOG" 2>&1 &
    ROTATE_UI=$!
    # smacklehome must distinguish this process from the kernel log follower.
    printf '%s\n' "$ROTATE_UI" > "$ROTATE_RUN.ui.new" && mv -f "$ROTATE_RUN.ui.new" "$ROTATE_RUN.ui"
    # TERM can arrive between the fork and the assignment above.
    if [ -n "$ROTATE_STOP" ]; then kill -TERM "$ROTATE_UI" 2>/dev/null || :; fi
    wait "$ROTATE_UI"
    rc=$?
    if [ -n "$ROTATE_STOP" ] && [ "$rc" -gt 128 ]; then
        # A trapped signal interrupts Bash wait before the child is done.
        wait "$ROTATE_UI" 2>/dev/null
        rc=$?
    fi
    ROTATE_UI=
    rm -f "$ROTATE_RUN.ui"
    if [ -n "$ROTATE_STOP" ] && [ "$rc" -ne 0 ]; then ROTATE_FAILED=1; fi
    return "$rc"
}

rotate_finish() {
    local pid i=0
    # The resident may have been replaced by the launcher. Use the same
    # identity check as run_port, even when the original UI has crashed.
    if diatom_running && read -r pid < /tmp/diatom.pid; then
        case "$pid" in
            ''|*[!0-9]*|0|1) ROTATE_FAILED=1 ;;
            *)
                kill -TERM "$pid" 2>/dev/null || :
                while diatom_running && [ "$i" -lt 100 ]; do
                    sleep 0.05
                    i=$((i + 1))
                done
                if diatom_running; then ROTATE_FAILED=1; fi
                ;;
        esac
    fi
    # A missing PID file cannot certify a drain. The kernel drops this
    # lock on process exit even if the resident died during startup.
    if [ -e /run/rotate-resident.lock ] && ! flock -w 1 9 9>>/run/rotate-resident.lock; then
        ROTATE_FAILED=1
    fi
    rm -f /run/smackleos-heartbeat
    # The session is quiet. SysV still owns unmount and final power state.
    # A drain acknowledgement is not proof of a successful save.
    if [ -e "$ROTATE_RUN.save-error" ]; then ROTATE_FAILED=1; fi
    if [ -n "$ROTATE_FAILED" ]; then
        echo "rotate: incomplete session shutdown" >&2
        echo "$$" > "$ROTATE_RUN.failed"
    else
        echo "$$" > "$ROTATE_RUN.drained"
    fi
    if [ -n "$ROTATE_STOP" ] || [ -e "$ROTATE_RUN.stop" ]; then
        [ -z "$ROTATE_FAILED" ] && exit 0
        exit 1
    fi
    # /tmp belongs to the session. Export only a clean launcher poweroff
    # request for the final charger check in the shared SysV namespace.
    if [ -z "$ROTATE_FAILED" ] && [ -f /tmp/smackleos_poweroff ] &&
       [ ! -e /tmp/smackleos_reboot ] && [ ! -e /tmp/smackleos_stay_off ]; then
        printf '%s\n' "$$" > "$ROTATE_RUN.poweroff"
    fi
}

trap rotate_signal TERM
echo "$$" > "$ROTATE_RUN.ready"
[ ! -e "$ROTATE_RUN.stop" ] || rotate_signal
