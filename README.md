# iPerf3 TV
[![Build iPerf3 TV APK](https://github.com/nwgat/iperf3tv/actions/workflows/build.yml/badge.svg)](https://github.com/nwgat/iperf3tv/actions/workflows/build.yml)

An Android TV (and Android) client for [iPerf3](https://github.com/esnet/iperf), bundling statically compiled `iperf3` binaries for `arm64-v8a`, `armeabi-v7a`, `x86_64`, and `x86`.

## Features

- Leanback / D-pad friendly UI for Android TV
- Download (`-R`) and Upload test modes
- Toggle between 10s, 60s, 120s, and unlimited (`-t 0`) duration
- Dark and White theme toggle (persisted across restarts)
- Save test output log via system save dialog (with local fallback on devices without a document picker)
- Custom extra iPerf3 CLI arguments (e.g. `-P 4`)
- Live bandwidth progress and network transport indicator (Wi-Fi / Ethernet)

## GitHub Actions CI/CD

The workflow in [`.github/workflows/build.yml`](.github/workflows/build.yml):

1. Cross-compiles `iperf3` from source using [`scripts/build-iperf3.sh`](scripts/build-iperf3.sh) and Android NDK `r26d` (cached across runs).
2. Builds the minified release APK with Gradle 8.5 and uploads it as a workflow artifact (`iperf3tv-apk`).
3. Automatically creates a GitHub Release with the APK attached whenever a tag matching `v*` (e.g. `v1.0.0`) is pushed.

### Optional Release Signing

By default, the release APK is signed with the Android debug key so CI builds work out of the box. To sign with your own release keystore, add these repository secrets in GitHub:

- `KEYSTORE_BASE64`: Base64-encoded `.jks`/`.keystore` file (`base64 -w0 release.keystore`)
- `KEYSTORE_PASSWORD`: Keystore password
- `KEY_ALIAS`: Key alias
- `KEY_PASSWORD`: Key password

## Building Locally (Docker)

Requirements: Docker with BuildKit and Docker Compose.

```bash
./build.sh
```

The resulting APK is written to `./iperf3tv-release.apk`.

You can override the `iperf3` or NDK version if desired:

```bash
IPERF3_VERSION=3.16 NDK_VERSION=r26d ./build.sh
```

## Project Structure

```text
.
├── .github/workflows/build.yml   # GitHub Actions build & release workflow
├── app/                          # Android application module
├── docker/
│   ├── Dockerfile.iperf3         # Cross-compiles iperf3 for Android ABIs
│   └── Dockerfile.android        # Builds the release APK
├── scripts/
│   └── build-iperf3.sh           # Shared iperf3 NDK build script
├── build.sh                      # Local Docker build entrypoint
├── docker-compose.yaml           # Local Docker Compose APK build
├── build.gradle.kts
├── settings.gradle.kts
└── gradle.properties
```
