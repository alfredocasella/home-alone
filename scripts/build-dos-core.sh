#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
revision="$(cat "$root/native/dos/core-revision")"
source_dir="$root/.toolchain/dosbox-pure"
out="$root/app/build/generated/dos-jni"
ndk="${ANDROID_HOME:?Source scripts/setup-android.sh first}/ndk/27.0.12077973"
build_recipe="$(sha256sum "$root/scripts/build-dos-core.sh" | cut -d' ' -f1)"

if [[ ! -d "$source_dir/.git" ]]; then
    mkdir -p "$source_dir"
    git -C "$source_dir" init -q
fi
if ! git -C "$source_dir" cat-file -e "$revision^{commit}" 2>/dev/null; then
    git -C "$source_dir" fetch --depth 1 https://codeberg.org/schelling/dosbox-pure.git "$revision"
fi
git -C "$source_dir" checkout --quiet --detach "$revision"
test -z "$(git -C "$source_dir" status --porcelain --untracked-files=all)"

"$ndk/ndk-build" -C "$source_dir" -j "${DOS_BUILD_JOBS:-4}" \
    APP_BUILD_SCRIPT="$source_dir/jni/Android.mk" APP_ABI=arm64-v8a APP_PLATFORM=android-23 APP_CPPFLAGS=-DDISABLE_DYNAREC=1 \
    NDK_OUT="$root/.toolchain/dos-objects-$revision-$build_recipe" NDK_LIBS_OUT="$out"

compiler="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android23-clang++"
"$compiler" -std=c++17 -O2 -Wall -Wextra -Werror -fPIC -shared -static-libstdc++ \
    -Wl,--no-undefined,-z,max-page-size=16384 \
    -I"$source_dir/libretro-common/include" "$root/native/dos/frontend.cpp" \
    -ldl -o "$out/arm64-v8a/libhome_dos.so"
