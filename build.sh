#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
tools=${BUILD_TOOLS:-${ANDROID_HOME:?}/build-tools/34.0.0}
jar=${ANDROID_JAR:-${ANDROID_HOME:?}/platforms/android-34/android.jar}
dir=$(mktemp -d)
trap 'rm -rf "$dir"' EXIT
mkdir -p "$dir/classes" "$dir/dex" dist
"$tools/aapt2" compile --dir res -o "$dir/res.zip"
"$tools/aapt2" link -I "$jar" --manifest AndroidManifest.xml --java "$dir/gen" "$dir/res.zip" -o "$dir/app.apk"
javac --release 8 -Xlint:-options -cp "$jar" -d "$dir/classes" src/*.java "$(find "$dir/gen" -name R.java)"
jar cf "$dir/app.jar" -C "$dir/classes" .
java -cp "${R8_JAR:-$tools/lib/d8.jar}" com.android.tools.r8.D8 --lib "$jar" --min-api 26 --output "$dir/dex" "$dir/app.jar"
(cd "$dir/dex"; jar uf "$dir/app.apk" classes.dex)
"$tools/zipalign" -f 4 "$dir/app.apk" "$dir/aligned.apk"
out=dist/droid4linux-integration.apk
"$tools/apksigner" sign --ks "${KEYSTORE:?}" --ks-pass env:STORE_PASS --out "$out" "$dir/aligned.apk"
"$tools/apksigner" verify "$out"
(cd dist; sha256sum droid4linux-integration.apk > SHA256SUMS)
