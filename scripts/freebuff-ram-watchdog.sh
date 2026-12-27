#!/usr/bin/env bash
# RAM watchdog for this workstation (run detached, outside the project build).
#
# Policy:
# 1. Check MemAvailable every INTERVAL seconds.
# 2. When available RAM is below AVAIL_LOW_MB, stop Gradle daemons first
#    (they are the usual 2-3 GB consumer) and check again after 8 seconds.
#    Nothing is stopped while a Gradle build client is running (the wrapper
#    main class is in the process list), so a build is not cut in half.
# 3. When available RAM is STILL below AVAIL_STOP_MB and Freebuff uses at least
#    FREEBUFF_MIN_MB, restart Freebuff (main process, helpers and bun
#    orchestrator) with the same display/DBus environment. A cooldown prevents
#    restart loops.
#
# Usage: freebuff-ram-watchdog.sh [--dry-run]
# Log:   /tmp/freebuff-ram-watchdog.log (override with RAM_WATCHDOG_LOG)
set -u

DRY_RUN=0
if [ "${1:-}" = "--dry-run" ]; then DRY_RUN=1; fi

LOG="${RAM_WATCHDOG_LOG:-/tmp/freebuff-ram-watchdog.log}"
INTERVAL="${RAM_WATCHDOG_INTERVAL:-15}"
AVAIL_LOW_MB="${RAM_WATCHDOG_AVAIL_LOW_MB:-600}"
AVAIL_STOP_MB="${RAM_WATCHDOG_AVAIL_STOP_MB:-350}"
FREEBUFF_MIN_MB="${RAM_WATCHDOG_FREEBUFF_MIN_MB:-600}"
COOLDOWN_SECONDS="${RAM_WATCHDOG_COOLDOWN_SECONDS:-600}"
APP_DIR="${FREEBUFF_DIR:-/opt/Freebuff}"
JAVA_HOME="${JAVA_HOME:-$HOME/tools/multiflix-tv/jdk}"
GRADLE_PROJECT="${GRADLE_PROJECT:-$HOME/multiflix-tv}"
PIDFILE="${RAM_WATCHDOG_PIDFILE:-/tmp/freebuff-ram-watchdog.pid}"

# Environment captured at start so a relaunched Freebuff gets the graphical session.
SAVED_DISPLAY="${DISPLAY:-:0}"
SAVED_WAYLAND="${WAYLAND_DISPLAY:-wayland-0}"
SAVED_XDG_RUNTIME="${XDG_RUNTIME_DIR:-/run/user/$(id -u)}"
SAVED_DBUS="${DBUS_SESSION_BUS_ADDRESS:-unix:path=/run/user/$(id -u)/bus}"
SAVED_XAUTHORITY="${XAUTHORITY:-$HOME/.Xauthority}"
LAST_RESTART=0

log() {
    printf '%s %s\n' "$(date '+%F %T')" "$*" >> "$LOG"
}

mem_avail_mb() {
    awk '/^MemAvailable:/ {printf "%d", $2/1024}' /proc/meminfo
}

freebuff_rss_mb() {
    ps -eo rss,args | awk -v app="$APP_DIR" 'index($0, app "/freebuff") || index($0, app "/resources/bun") { if ($0 !~ /awk/) s += $1 } END { printf "%d", s/1024 }'
}

gradle_rss_mb() {
    ps -eo rss,args | awk '/GradleDaemon/ && $0 !~ /awk/ { s += $1 } END { printf "%d", s/1024 }'
}

gradle_build_running() {
    # The wrapper client process exists only while a build is actually running.
    pgrep -f 'org\.gradle\.wrapper\.GradleWrapperMain' >/dev/null 2>&1
}

stop_gradle() {
    [ -x "$GRADLE_PROJECT/gradlew" ] || return 0
    log "available RAM low; stopping Gradle daemon(s) (RSS ${1} MB)"
    if [ "$DRY_RUN" = 1 ]; then
        echo "[dry-run] would run: (cd $GRADLE_PROJECT && JAVA_HOME=$JAVA_HOME ./gradlew --stop)"
        return 0
    fi
    (cd "$GRADLE_PROJECT" && JAVA_HOME="$JAVA_HOME" PATH="$JAVA_HOME/bin:$PATH" ./gradlew --stop >/dev/null 2>&1) || true
}

restart_freebuff() {
    local available="$1"
    local freebuff_mb="$2"
    log "restarting Freebuff: available=${available}MB freebuff=${freebuff_mb}MB"
    if [ "$DRY_RUN" = 1 ]; then
        echo "[dry-run] would restart Freebuff (RSS ${freebuff_mb} MB)"
        return 0
    fi
    pkill -f "$APP_DIR/freebuff" 2>/dev/null || true
    pkill -f "$APP_DIR/resources/bun" 2>/dev/null || true
    # Wait for the old process tree to exit.
    for _ in 1 2 3 4 5 6 7 8 9 10; do
        if ! pgrep -f "$APP_DIR/freebuff" >/dev/null 2>&1 && ! pgrep -f "$APP_DIR/resources/bun" >/dev/null 2>&1; then
            break
        fi
        sleep 1
    done
    pkill -9 -f "$APP_DIR/freebuff" 2>/dev/null || true
    pkill -9 -f "$APP_DIR/resources/bun" 2>/dev/null || true
    sleep 2
    if [ -x "$APP_DIR/freebuff" ]; then
        setsid env \
            HOME="$HOME" USER="${USER:-$(id -un)}" \
            DISPLAY="$SAVED_DISPLAY" WAYLAND_DISPLAY="$SAVED_WAYLAND" \
            XDG_RUNTIME_DIR="$SAVED_XDG_RUNTIME" \
            DBUS_SESSION_BUS_ADDRESS="$SAVED_DBUS" \
            XAUTHORITY="$SAVED_XAUTHORITY" \
            nohup "$APP_DIR/freebuff" >/tmp/freebuff-restart.log 2>&1 < /dev/null &
        disown 2>/dev/null || true
        log "Freebuff relaunched (log: /tmp/freebuff-restart.log)"
    else
        log "Freebuff binary not found at $APP_DIR/freebuff; restart skipped"
    fi
}

if [ "$DRY_RUN" = 0 ]; then
    # Single instance.
    if [ -f "$PIDFILE" ] && kill -0 "$(cat "$PIDFILE" 2>/dev/null)" 2>/dev/null; then
        echo "watchdog already running (pid $(cat "$PIDFILE"))"
        exit 0
    fi
    echo $$ > "$PIDFILE"
    trap 'rm -f "$PIDFILE"' EXIT
fi

log "watchdog started (pid $$, dry_run=$DRY_RUN, interval=${INTERVAL}s, low=${AVAIL_LOW_MB}MB, stop=${AVAIL_STOP_MB}MB, freebuff_min=${FREEBUFF_MIN_MB}MB)"
if [ "$DRY_RUN" = 1 ]; then
    echo "available=$(mem_avail_mb)MB freebuff=$(freebuff_rss_mb)MB gradle=$(gradle_rss_mb)MB"
fi

while true; do
    available="$(mem_avail_mb)"
    if [ "$available" -lt "$AVAIL_STOP_MB" ] && [ "$DRY_RUN" = 1 ]; then
        freebuff_mb="$(freebuff_rss_mb)"
        stop_gradle "$(gradle_rss_mb)"
        restart_freebuff "$available" "$freebuff_mb"
        break
    fi
    if [ "$available" -lt "$AVAIL_LOW_MB" ]; then
        if gradle_build_running; then
            log "available RAM ${available}MB < ${AVAIL_LOW_MB}MB but a Gradle build is running; deferring"
        else
            log "available RAM ${available}MB < ${AVAIL_LOW_MB}MB"
            stop_gradle "$(gradle_rss_mb)"
            sleep 8
            available="$(mem_avail_mb)"
            freebuff_mb="$(freebuff_rss_mb)"
            now="$(date +%s)"
            if [ "$available" -lt "$AVAIL_STOP_MB" ] && [ "$freebuff_mb" -ge "$FREEBUFF_MIN_MB" ] \
                && [ $((now - LAST_RESTART)) -ge "$COOLDOWN_SECONDS" ]; then
                restart_freebuff "$available" "$freebuff_mb"
                LAST_RESTART="$now"
                sleep 60
            elif [ "$available" -lt "$AVAIL_STOP_MB" ]; then
                log "still low (${available}MB) but Freebuff RSS ${freebuff_mb}MB < ${FREEBUFF_MIN_MB}MB; not restarting"
            fi
        fi
    fi
    sleep "$INTERVAL"
done
