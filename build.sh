#!/usr/bin/env bash
set -euo pipefail

export DOCKER_BUILDKIT=1

IPERF3_VERSION="${IPERF3_VERSION:-3.16}"
NDK_VERSION="${NDK_VERSION:-r26d}"

echo "========================================================="
echo " PHASE 1: Compiling iperf3 (${IPERF3_VERSION}) via Docker"
echo "========================================================="

docker build \
    --build-arg IPERF3_VERSION="${IPERF3_VERSION}" \
    --build-arg NDK_VERSION="${NDK_VERSION}" \
    -t iperf3-compiler \
    -f docker/Dockerfile.iperf3 \
    .

echo "=> Extracting compiled binaries into app/src/main/jniLibs..."
mkdir -p app/src/main/jniLibs
docker run --rm \
    -v "$(pwd)/app/src/main/jniLibs:/host_output" \
    iperf3-compiler \
    sh -c "cp -r /output/* /host_output/"

echo "========================================================="
echo " PHASE 2: Compiling Minified Release APK"
echo "========================================================="

docker compose up --build

echo "========================================================="
echo " SUCCESS! APK written to ./iperf3tv-release.apk"
echo "========================================================="
