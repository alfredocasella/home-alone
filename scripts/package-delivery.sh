#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
core="$root/.toolchain/dosbox-pure"
out="$root/.toolchain/delivery"
revision="$(cat "$root/native/dos/core-revision")"
ndk="${ANDROID_HOME:?Source scripts/setup-android.sh first}/ndk/27.0.12077973"
mkdir -p "$out"
apk="$root/app/build/outputs/apk/debug/app-debug.apk"
if unzip -Z1 "$apk" assets/home-alone.zip >/dev/null 2>&1; then
    echo "The personal APK contains game files and cannot be packaged for public delivery." >&2
    exit 1
fi

maven_sources() {
    local relative_path="$1" sha256="$2" file="${1##*/}"
    if [[ ! -f "$out/$file" ]]; then
        curl --fail --silent --show-error --location --retry 3 \
            "https://repo.maven.apache.org/maven2/$relative_path" -o "$out/$file"
    fi
    if ! (cd "$out" && printf '%s  %s\n' "$sha256" "$file" | sha256sum --check); then
        rm -f "$out/$file"
        return 1
    fi
}

maven_sources org/jetbrains/kotlin/kotlin-stdlib/2.1.20/kotlin-stdlib-2.1.20-sources.jar \
    6f0c26b17398e3e4be3b82d9ef1e92d941a755d16faf9703109f208f9aac7480
maven_sources org/jetbrains/annotations/13.0/annotations-13.0-sources.jar \
    42a5e144b8e81d50d6913d1007b695e62e614705268d8cf9f13dbdc478c2c68e
cp "$ndk/NOTICE.toolchain" "$out/android-ndk-NOTICE.toolchain"

git -C "$root" archive --format=tar --prefix=home-alone/ HEAD | gzip -n > "$out/home-alone-source.tar.gz"
git -C "$core" archive --format=tar --prefix=dosbox-pure/ "$revision" | gzip -n > "$out/dosbox-pure-source.tar.gz"
cp "$root/app/build/outputs/apk/debug/app-debug.apk" "$out/"
cp "$root/.toolchain/dos-host-test/dos-diagnostic.zip" "$out/"
cp "$root/docs/THIRD_PARTY.md" "$out/"
(cd "$out" && sha256sum app-debug.apk ./*.tar.gz ./*-sources.jar dos-diagnostic.zip android-ndk-NOTICE.toolchain THIRD_PARTY.md > SHA256SUMS)
