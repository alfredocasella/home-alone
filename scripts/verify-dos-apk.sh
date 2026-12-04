#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
apk="${1:-$root/app/build/outputs/apk/debug/app-debug.apk}"
sdk="${ANDROID_HOME:?Source scripts/setup-android.sh first}"
readelf="$sdk/ndk/27.0.12077973/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-readelf"
tools="$sdk/build-tools/35.0.0"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

mapfile -t libs < <(unzip -Z1 "$apk" | awk '/^lib\/.*\.so$/')
[[ "${#libs[@]}" == 2 ]]
for lib in libretro.so libhome_dos.so; do
    unzip -p "$apk" "lib/arm64-v8a/$lib" > "$tmp/$lib"
    header="$("$readelf" -h "$tmp/$lib")"
    [[ "$header" =~ Machine:[[:blank:]]+AArch64 ]]
    mapfile -t alignments < <("$readelf" -lW "$tmp/$lib" | awk '$1 == "LOAD" { print $NF }')
    [[ "${#alignments[@]}" -gt 0 ]]
    for alignment in "${alignments[@]}"; do
        [[ "$alignment" =~ ^0x[0-9a-fA-F]+$ ]]
        (( alignment >= 16384 && alignment % 16384 == 0 ))
    done
    echo "$lib is AArch64 with 16 KiB-compatible load segments"
    echo "$lib dependencies"
    dependencies="$("$readelf" -d "$tmp/$lib" | sed -n 's/.*Shared library: \[\(.*\)\].*/\1/p')"
    printf '%s\n' "$dependencies"
    while IFS= read -r dependency; do
        case "$dependency" in
            libc.so|libm.so|libdl.so|liblog.so) ;;
            *) echo "Unexpected dependency $dependency" >&2; exit 1 ;;
        esac
    done <<< "$dependencies"
    if [[ "$lib" == libhome_dos.so ]]; then
        [[ "$dependencies" == *libdl.so* ]]
    else
        "$readelf" --dyn-syms -W "$tmp/$lib" > "$tmp/core-symbols"
        grep -Eq '[[:space:]]retro_load_game$' "$tmp/core-symbols"
        grep -Eq '[[:space:]]retro_run$' "$tmp/core-symbols"
    fi
done

unzip -p "$apk" assets/licenses/GPL-3.0.txt | cmp "$root/LICENSE" -
"$tools/zipalign" -c -P 16 4 "$apk"
"$tools/apksigner" verify --verbose "$apk"
