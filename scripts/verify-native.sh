#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ndk="${ANDROID_HOME:?Source scripts/setup-android.sh first}/ndk/27.0.12077973"
bin="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
out="$root/.toolchain/native"
mkdir -p "$out"

compiler="$bin/aarch64-linux-android23-clang"
"$compiler" --version
"$compiler" -Wall -Wextra -Werror -fPIC -shared -Wl,--no-undefined \
    "$root/native/arm64_probe.c" -o "$out/libhome_alone_probe.so"
header="$(LC_ALL=C "$bin/llvm-readelf" -h "$out/libhome_alone_probe.so")"
printf '%s\n' "$header"
[[ "$header" =~ Machine:[[:blank:]]+AArch64 ]]
[[ "$header" =~ Type:[[:blank:]]+DYN ]]
