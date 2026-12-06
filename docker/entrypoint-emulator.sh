#!/usr/bin/env bash
set -euo pipefail

echo "[pickle-emulator] Checking /dev/kvm virtualization support..."
if [ ! -e /dev/kvm ]; then
    echo "ERROR: /dev/kvm is not mounted in the container. Ensure Docker runs with --device /dev/kvm." >&2
    exit 1
fi

# Ensure AVD exists even if /root/.android/avd volume was reset
if [ ! -f "/root/.android/avd/${AVD_NAME}.ini" ]; then
    echo "[pickle-emulator] Creating AVD '${AVD_NAME}'..."
    echo "no" | avdmanager create avd \
        --force \
        --name "${AVD_NAME}" \
        --package "${SYSTEM_IMAGE}" \
        --abi "google_apis/x86_64" \
        --device "pixel_6"
    cat >> "/root/.android/avd/${AVD_NAME}.avd/config.ini" <<'EOF'
hw.keyboard=yes
hw.gsmModem=yes
hw.ramSize=4096
disk.dataPartition.size=4096M
showDeviceFrame=no
EOF
fi

# Clean stale X11 and AVD lock files left behind by container stop/restart
rm -f /tmp/.X0-lock /tmp/.X11-unix/X0
rm -rf "/root/.android/avd/${AVD_NAME}.avd/"*.lock

if [ "${HEADLESS:-false}" != "true" ]; then
    echo "[pickle-emulator] Starting virtual X11 display (${DISPLAY}) + Openbox + noVNC on :6080..."
    Xvfb "${DISPLAY}" -screen 0 720x1560x24 -ac +extension GLX +render -noreset &
    sleep 1
    openbox &
    x11vnc -display "${DISPLAY}" -forever -shared -nopw -quiet -listen 127.0.0.1 -rfbport 5900 &
    websockify --web=/usr/share/novnc/ 6080 127.0.0.1:5900 &
fi

# Emulator binds console (5556) and adb (5557) on 127.0.0.1; expose them on 0.0.0.0:5554 and 0.0.0.0:5555
echo "[pickle-emulator] Forwarding 0.0.0.0:5554 -> 127.0.0.1:5556 (console) and 0.0.0.0:5555 -> 127.0.0.1:5557 (adb)..."
socat TCP-LISTEN:5554,bind=0.0.0.0,reuseaddr,fork TCP:127.0.0.1:5556 &
socat TCP-LISTEN:5555,bind=0.0.0.0,reuseaddr,fork TCP:127.0.0.1:5557 &

adb start-server

EMU_WINDOW_ARGS=()
if [ "${HEADLESS:-false}" = "true" ]; then
    EMU_WINDOW_ARGS+=("-no-window")
fi

echo "[pickle-emulator] Booting AVD '${AVD_NAME}' (RAM=${EMULATOR_MEMORY}MB, Cores=${EMULATOR_CORES})..."
emulator "@${AVD_NAME}" \
    -ports 5556,5557 \
    -memory "${EMULATOR_MEMORY}" \
    -cores "${EMULATOR_CORES}" \
    -gpu swiftshader_indirect \
    -no-boot-anim \
    -no-audio \
    -no-snapshot-save \
    -no-metrics \
    -skip-adb-auth \
    "${EMU_WINDOW_ARGS[@]}" &

EMU_PID=$!

echo "[pickle-emulator] Waiting for Android system boot completion..."
until [ "$(adb -s emulator-5556 shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && \
      [ "$(adb -s emulator-5556 shell getprop sys.user.0.ce_available 2>/dev/null | tr -d '\r')" = "true" ]; do
    if ! kill -0 "${EMU_PID}" 2>/dev/null; then
        echo "ERROR: Emulator process exited unexpectedly during boot." >&2
        exit 1
    fi
    sleep 2
done

# Dismiss keyguard & disable animations for reliable UI / E2E testing
adb -s emulator-5556 shell wm dismiss-keyguard || true
adb -s emulator-5556 shell input keyevent 82 || true
adb -s emulator-5556 shell settings put global window_animation_scale 0.0 || true
adb -s emulator-5556 shell settings put global transition_animation_scale 0.0 || true
adb -s emulator-5556 shell settings put global animator_duration_scale 0.0 || true

echo "=================================================================="
echo "[pickle-emulator] READY!"
echo "  - ADB endpoint      : localhost:5555 (inside container: emulator-5556)"
echo "  - Emulator console  : localhost:5554 (GSM call / SMS simulation)"
if [ "${HEADLESS:-false}" != "true" ]; then
echo "  - Browser Web UI    : http://localhost:6080/vnc.html?autoconnect=true"
fi
echo "=================================================================="

wait "${EMU_PID}"
