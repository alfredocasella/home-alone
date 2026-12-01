#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
core="$root/.toolchain/dosbox-pure"
out="$root/.toolchain/delivery"
revision="$(cat "$root/native/dos/core-revision")"
mkdir -p "$out"

git -C "$root" archive --format=tar --prefix=home-alone/ HEAD | gzip -n > "$out/home-alone-source.tar.gz"
git -C "$core" archive --format=tar --prefix=dosbox-pure/ "$revision" | gzip -n > "$out/dosbox-pure-source.tar.gz"
cp "$root/app/build/outputs/apk/debug/app-debug.apk" "$out/"
cp "$root/.toolchain/dos-host-test/dos-diagnostic.zip" "$out/"
cp "$root/docs/THIRD_PARTY.md" "$out/"
(cd "$out" && sha256sum app-debug.apk ./*.tar.gz dos-diagnostic.zip > SHA256SUMS)
