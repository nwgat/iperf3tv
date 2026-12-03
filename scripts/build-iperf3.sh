#!/usr/bin/env bash
set -euo pipefail

IPERF3_VERSION="${IPERF3_VERSION:-3.16}"
API="${API:-24}"
NDK_DIR="${NDK_DIR:-${ANDROID_NDK_HOME:-/opt/android-ndk}}"
OUTPUT_DIR="${OUTPUT_DIR:-app/src/main/jniLibs}"

if [ ! -d "${NDK_DIR}" ]; then
    echo "Error: Android NDK directory not found at '${NDK_DIR}'" >&2
    exit 1
fi

mkdir -p "${OUTPUT_DIR}"
OUTPUT_DIR="$(cd "${OUTPUT_DIR}" && pwd)"

TOOLCHAIN="${NDK_DIR}/toolchains/llvm/prebuilt/linux-x86_64"
export AR="${TOOLCHAIN}/bin/llvm-ar"
export RANLIB="${TOOLCHAIN}/bin/llvm-ranlib"
export STRIP="${TOOLCHAIN}/bin/llvm-strip"

WORK_DIR="$(mktemp -d)"
trap 'rm -rf "${WORK_DIR}"' EXIT

echo "=> Cloning esnet/iperf (${IPERF3_VERSION})..."
git clone --depth 1 --branch "${IPERF3_VERSION}" https://github.com/esnet/iperf.git "${WORK_DIR}/iperf"
cd "${WORK_DIR}/iperf"

echo "=> Applying Android Bionic libc patch..."
cat << 'EOF' > src/android_stub.h
#include <pthread.h>
#define pthread_cancel(x) 0
#define pthread_setcancelstate(x, y) 0
#define pthread_setcanceltype(x, y) 0
#define PTHREAD_CANCEL_ENABLE 0
#define PTHREAD_CANCEL_ASYNCHRONOUS 0
EOF

sed -i '1s/^/#include "android_stub.h"\n/' src/iperf_server_api.c
sed -i '1s/^/#include "android_stub.h"\n/' src/iperf_client_api.c

./bootstrap.sh

TARGETS=(
    "aarch64-linux-android:aarch64-linux-android:arm64-v8a"
    "armv7a-linux-androideabi:arm-linux-androideabi:armeabi-v7a"
    "x86_64-linux-android:x86_64-linux-android:x86_64"
    "i686-linux-android:i686-linux-android:x86"
)

for CONFIG in "${TARGETS[@]}"; do
    IFS=: read -r CLANG_TARGET HOST_TARGET ABI_NAME <<< "${CONFIG}"
    echo "=> Building iperf3 for ${ABI_NAME} (${CLANG_TARGET}${API})..."

    make clean || true
    export CC="${TOOLCHAIN}/bin/${CLANG_TARGET}${API}-clang"
    export CXX="${TOOLCHAIN}/bin/${CLANG_TARGET}${API}-clang++"

    ./configure \
        --host="${HOST_TARGET}" \
        CFLAGS="-fPIE -fPIC -O3 -flto" \
        CXXFLAGS="-fPIE -fPIC -O3 -flto" \
        LDFLAGS="-pie -flto" \
        --disable-shared \
        --enable-static

    make -j"$(nproc)"
    "${STRIP}" src/iperf3

    mkdir -p "${OUTPUT_DIR}/${ABI_NAME}"
    cp src/iperf3 "${OUTPUT_DIR}/${ABI_NAME}/libiperf3.so"
done

echo "=> Built iperf3 ${IPERF3_VERSION} binaries in ${OUTPUT_DIR}"
ls -lh "${OUTPUT_DIR}"/*/libiperf3.so
