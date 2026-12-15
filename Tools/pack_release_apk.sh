#!/usr/bin/env bash
# Recompress only DEFLATED entries. Stored assets and resources remain mmap-able.
set -euo pipefail
apk=$1
tools="$ANDROID_HOME/build-tools/36.0.0"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
"$tools/zipalign" -P 16 -z 4 "$apk" "$work/aligned.apk"
"$tools/apksigner" sign --ks "$RELEASE_STORE_FILE" --ks-key-alias "$RELEASE_KEY_ALIAS" \
    --ks-pass env:RELEASE_STORE_PASSWORD --key-pass env:RELEASE_KEY_PASSWORD \
    --v1-signing-enabled false --v2-signing-enabled true --v3-signing-enabled false --v4-signing-enabled false --out "$work/signed.apk" "$work/aligned.apk"
"$tools/zipalign" -c -P 16 4 "$work/signed.apk"
python3 - "$apk" "$work/signed.apk" <<'PY'
import os
import sys
import zipfile

original, packed = sys.argv[1:]
with zipfile.ZipFile(original) as before, zipfile.ZipFile(packed) as after:
    if before.namelist() != after.namelist():
        raise SystemExit("APK entry list changed")
    for entry in before.infolist():
        other = after.getinfo(entry.filename)
        if entry.compress_type != other.compress_type or before.read(entry) != after.read(other):
            raise SystemExit(f"APK contents changed: {entry.filename}")
print("APK bytes saved:", os.path.getsize(original) - os.path.getsize(packed))
PY
if (( $(stat -c %s "$work/signed.apk") < $(stat -c %s "$apk") )); then
    mv "$work/signed.apk" "$apk"
fi
