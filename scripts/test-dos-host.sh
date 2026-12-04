#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
core="$root/.toolchain/dosbox-pure"
out="$root/.toolchain/dos-host-test"
mkdir -p "$out/save"

# Use a separate source worktree so host compilation leaves the Android checkout pristine.
source_dir="$out/source-$(sha256sum "$root/scripts/test-dos-host.sh" | cut -d' ' -f1)"
if [[ ! -d "$source_dir" ]]; then
    git -C "$core" worktree add --quiet --detach "$source_dir" "$(cat "$root/native/dos/core-revision")"
fi
test "$(git -C "$source_dir" rev-parse HEAD)" = "$(cat "$root/native/dos/core-revision")"
make -C "$source_dir" -j "${DOS_BUILD_JOBS:-4}" MAKE_CPUFLAGS='-DDISABLE_DYNAREC=1 -fno-gnu-unique'

as --32 "$root/native/dos/diagnostic.S" -o "$out/diagnostic.o"
objcopy -O binary --only-section=.text "$out/diagnostic.o" "$out/DIAG.COM"
printf '@ECHO OFF\r\nDIAG.COM\r\nEXIT\r\n' > "$out/DOSBOX.BAT"
rm -f "$out/diagnostic.zip" "$out/dos-diagnostic.zip"
(cd "$out" && zip -q diagnostic.zip DIAG.COM DOSBOX.BAT && zip -q dos-diagnostic.zip DIAG.COM)
g++ -std=c++17 -O2 -Wall -Wextra -Werror -I"$core/libretro-common/include" \
    "$root/native/dos/host_test.cpp" -ldl -o "$out/host-test"
timeout 60s "$out/host-test" "$out/diagnostic.zip" "$out/save" "$source_dir/dosbox_pure_libretro.so"

# Verify that a nested startup runs with its own directory as the working directory.
mkdir -p "$out/HOME"
cp "$out/DIAG.COM" "$out/HOME/"
printf '@ECHO OFF\r\nIF EXIST MARKER.TXT DIAG.COM\r\n' > "$out/HOME/START.BAT"
touch "$out/HOME/MARKER.TXT"
printf '@ECHO OFF\r\nCD \\HOME\r\nCALL START.BAT\r\nEXIT\r\n' > "$out/DOSBOX.BAT"
rm -f "$out/nested-diagnostic.zip"
(cd "$out" && zip -q nested-diagnostic.zip DOSBOX.BAT HOME/START.BAT HOME/MARKER.TXT HOME/DIAG.COM)
timeout 60s "$out/host-test" "$out/nested-diagnostic.zip" "$out/save" "$source_dir/dosbox_pure_libretro.so"
