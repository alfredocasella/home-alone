#!/usr/bin/env bash
# Source this file in a Bash shell to install the pinned Linux x64 toolchain and export its paths.
set -euo pipefail

project_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
toolchain="$project_root/.toolchain"
if [[ "$(uname -s)-$(uname -m)" != Linux-x86_64 ]]; then
    echo "The bootstrap script requires Linux x86_64." >&2
    return 1 2>/dev/null || exit 1
fi

export JAVA_HOME="$toolchain/jdk"
export ANDROID_HOME="$toolchain/sdk"
unset ANDROID_SDK_ROOT
export ANDROID_USER_HOME="$toolchain/android-home"
export GRADLE_USER_HOME="$toolchain/gradle"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/cmdline-tools/12.0/bin:$ANDROID_HOME/platform-tools:$PATH"

mkdir -p "$toolchain" "$ANDROID_HOME/cmdline-tools" "$ANDROID_USER_HOME" "$GRADLE_USER_HOME"
(
    scratch="$(mktemp -d "$toolchain/install.XXXXXX")"
    trap 'rm -rf "$scratch"' EXIT

    download() {
        curl --fail --silent --show-error --location --retry 3 "$1" -o "$scratch/$3"
        printf '%s  %s\n' "$2" "$scratch/$3" | sha256sum --check
    }

    if [[ ! -x "$JAVA_HOME/bin/javac" ]]; then
        download https://corretto.aws/downloads/resources/21.0.13.1.2/amazon-corretto-21.0.13.1.2-linux-x64.tar.gz \
            2aaa2a9a43143b20ff0b28c8d0da27407b97dc40b160d9a2f60a26965815e948 jdk.tar.gz
        mkdir "$scratch/jdk"
        tar -xzf "$scratch/jdk.tar.gz" -C "$scratch/jdk" --strip-components=1
        mv "$scratch/jdk" "$JAVA_HOME"
    fi

    if [[ ! -x "$ANDROID_HOME/cmdline-tools/12.0/bin/sdkmanager" ]]; then
        download https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip \
            2d2d50857e4eb553af5a6dc3ad507a17adf43d115264b1afc116f95c92e5e258 tools.zip
        unzip -q "$scratch/tools.zip" -d "$scratch"
        mv "$scratch/cmdline-tools" "$ANDROID_HOME/cmdline-tools/12.0"
    fi

    if [[ -f /etc/ssl/certs/java/cacerts ]]; then
        export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:+$JAVA_TOOL_OPTIONS }-Djavax.net.ssl.trustStore=/etc/ssl/certs/java/cacerts"
    fi
    packages=("platforms;android-35" "build-tools;35.0.0" "platform-tools" "ndk;27.0.12077973")
    if [[ "${ACCEPT_ANDROID_SDK_LICENSES:-}" == 1 ]]; then
        # sdkmanager exits after consuming the required responses, closing the pipe to yes.
        set +o pipefail
        yes 2>/dev/null | sdkmanager --sdk_root="$ANDROID_HOME" --install "${packages[@]}"
    else
        sdkmanager --sdk_root="$ANDROID_HOME" --install "${packages[@]}"
    fi
    test -f "$ANDROID_HOME/platforms/android-35/android.jar"
    test -x "$ANDROID_HOME/build-tools/35.0.0/apksigner"
    test -x "$ANDROID_HOME/platform-tools/adb"
    test -x "$ANDROID_HOME/ndk/27.0.12077973/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android23-clang"
)

# Java/Gradle do not consume the shell's proxy variables directly.
python3 - "$GRADLE_USER_HOME/gradle.properties" <<'PY'
import os
import sys
from pathlib import Path
from urllib.parse import urlsplit

properties = []
for scheme in ("http", "https"):
    address = os.getenv(f"{scheme.upper()}_PROXY") or os.getenv(f"{scheme}_proxy")
    if address:
        proxy = urlsplit(address)
        if proxy.hostname and proxy.port:
            properties.extend([
                f"systemProp.{scheme}.proxyHost={proxy.hostname}",
                f"systemProp.{scheme}.proxyPort={proxy.port}",
            ])
if properties:
    bypass = (os.getenv("NO_PROXY") or os.getenv("no_proxy") or "").split(",")
    domains = [host.strip() for host in bypass if host.strip() and "/" not in host]
    patterns = ["*" + host if host.startswith(".") else host for host in domains]
    properties.append("systemProp.http.nonProxyHosts=" + "|".join(patterns))
    ca_store = Path("/etc/ssl/certs/java/cacerts")
    if ca_store.is_file():
        properties.append(f"systemProp.javax.net.ssl.trustStore={ca_store}")
Path(sys.argv[1]).write_text("\n".join(properties) + "\n")
PY

java -version
