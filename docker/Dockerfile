# syntax=docker/dockerfile:1
# ==============================================================================
# Multi-stage Docker environment for pickle-callback:
#   1. sdk-base : JDK 21 + Android SDK (API 35) for Gradle build & unit tests
#   2. emulator : KVM-accelerated Android Emulator (x86_64) + ADB + GSM console
#                 + noVNC web viewer (http://localhost:6080/vnc.html)
# ==============================================================================

FROM eclipse-temurin:21-jdk-jammy AS sdk-base

ENV DEBIAN_FRONTEND=noninteractive \
    ANDROID_SDK_ROOT=/opt/android-sdk \
    ANDROID_HOME=/opt/android-sdk \
    CMDLINE_TOOLS_VERSION=11076708

ENV PATH="${PATH}:${ANDROID_SDK_ROOT}/cmdline-tools/latest/bin:${ANDROID_SDK_ROOT}/platform-tools:${ANDROID_SDK_ROOT}/emulator"

RUN apt-get update && apt-get install -y --no-install-recommends \
        ca-certificates \
        curl \
        unzip \
        git \
        procps \
    && rm -rf /var/lib/apt/lists/*

# Install official Google Android Command-line Tools & API 35 SDK
RUN mkdir -p "${ANDROID_SDK_ROOT}/cmdline-tools" \
    && curl -fsSL "https://dl.google.com/android/repository/commandlinetools-linux-${CMDLINE_TOOLS_VERSION}_latest.zip" -o /tmp/cmdline-tools.zip \
    && unzip -q /tmp/cmdline-tools.zip -d "${ANDROID_SDK_ROOT}/cmdline-tools" \
    && mv "${ANDROID_SDK_ROOT}/cmdline-tools/cmdline-tools" "${ANDROID_SDK_ROOT}/cmdline-tools/latest" \
    && rm -f /tmp/cmdline-tools.zip \
    && yes | sdkmanager --licenses > /dev/null \
    && sdkmanager --install \
        "platform-tools" \
        "platforms;android-35" \
        "build-tools;35.0.0"

WORKDIR /workspace

# ==============================================================================
# Stage 2: Android Emulator with KVM + Telephony/SMS + noVNC Web Display
# ==============================================================================
FROM sdk-base AS emulator

ARG EMULATOR_API_LEVEL=35
ARG SYSTEM_IMAGE="system-images;android-${EMULATOR_API_LEVEL};google_apis;x86_64"
ENV AVD_NAME=pickle_api35 \
    SYSTEM_IMAGE="${SYSTEM_IMAGE}" \
    DISPLAY=:0 \
    SCREEN_WIDTH=1080 \
    SCREEN_HEIGHT=2340 \
    EMULATOR_MEMORY=4096 \
    EMULATOR_CORES=4 \
    HEADLESS=false

RUN apt-get update && apt-get install -y --no-install-recommends \
        qemu-kvm \
        libvirt-daemon-system \
        bridge-utils \
        socat \
        netcat-openbsd \
        iproute2 \
        xvfb \
        openbox \
        x11vnc \
        novnc \
        websockify \
        libpulse0 \
        libnss3 \
        libxcomposite1 \
        libxcursor1 \
        libxi6 \
        libxtst6 \
        libasound2 \
        libglib2.0-0 \
        libxcb1 \
        libx11-6 \
        libx11-xcb1 \
        libxcb-cursor0 \
        libxrender1 \
        libxkbcommon0 \
        libxkbcommon-x11-0 \
        libgbm1 \
        libdrm2 \
        libatk-bridge2.0-0 \
        libgtk-3-0 \
        libglu1-mesa \
        mesa-vulkan-drivers \
        fonts-noto-cjk \
    && rm -rf /var/lib/apt/lists/*

# Install Android Emulator & Google APIs x86_64 system image (supports Phone/GSM/SMS)
RUN yes | sdkmanager --licenses > /dev/null \
    && sdkmanager --install \
        "emulator" \
        "${SYSTEM_IMAGE}" \
    && echo "no" | avdmanager create avd \
        --force \
        --name "${AVD_NAME}" \
        --package "${SYSTEM_IMAGE}" \
        --abi "google_apis/x86_64" \
        --device "pixel_6"

# Configure AVD hardware profile (keyboard input, GSM modem, sufficient internal storage)
RUN cat >> "/root/.android/avd/${AVD_NAME}.avd/config.ini" <<'EOF'
hw.keyboard=yes
hw.gsmModem=yes
hw.ramSize=4096
disk.dataPartition.size=4096M
showDeviceFrame=no
EOF

# Fixed console auth token so `adb emu gsm ...` authenticates automatically
RUN printf 'pickle' > /root/.emulator_console_auth_token && chmod 600 /root/.emulator_console_auth_token

COPY docker/entrypoint-emulator.sh /usr/local/bin/entrypoint-emulator.sh
RUN sed -i 's/\r$//' /usr/local/bin/entrypoint-emulator.sh \
    && chmod +x /usr/local/bin/entrypoint-emulator.sh

# 5554: Emulator Console (gsm call / sms)
# 5555: ADB TCP connection (adb connect localhost:5555)
# 6080: noVNC Web UI (http://localhost:6080/vnc.html?autoconnect=true)
EXPOSE 5554 5555 6080

ENTRYPOINT ["/usr/local/bin/entrypoint-emulator.sh"]
