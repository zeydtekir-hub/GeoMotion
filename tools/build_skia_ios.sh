#!/bin/sh
set -eu
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SDK="${1:-}"
case "$SDK" in
    iphonesimulator) SIMULATOR=true ;;
    iphoneos) SIMULATOR=false ;;
    *) echo "usage: tools/build_skia_ios.sh <iphonesimulator|iphoneos>" >&2; exit 2 ;;
esac
[ "$(uname -s)" = Darwin ] || { echo "build_skia_ios.sh: needs macOS with Xcode" >&2; exit 1; }
SKIA="$ROOT/third_party/skia"
OUT="out/ios-$SDK"
COMMIT="$(sed -n 's/^COMMIT=//p' "$ROOT/tools/build_skia.sh")"
if [ ! -d "$SKIA/.git" ]; then
    git init -q "$SKIA"
    git -C "$SKIA" fetch -q --depth 1 https://skia.googlesource.com/skia "$COMMIT"
    git -C "$SKIA" checkout -q --force FETCH_HEAD
fi
cd "$SKIA"
if [ "$(git rev-parse HEAD)" != "$COMMIT" ]; then
    echo "build_skia_ios.sh: third_party/skia is at $(git rev-parse HEAD), this project is pinned to $COMMIT" >&2
    exit 1
fi

python3 "$ROOT/tools/skia_sync.py" "$SKIA"

for p in "$ROOT"/tools/skia-patches/*.patch "$ROOT"/tools/skia-patches/ios/*.patch; do
    if git apply --check "$p" 2>/dev/null; then
        git apply "$p"
    elif ! git apply --reverse --check "$p" 2>/dev/null; then
        echo "build_skia_ios.sh: cannot apply patch $(basename "$p")" >&2
        exit 1
    fi
done

GN_LOG="$(mktemp)"
"$ROOT/tools/build_gn.sh" > "$GN_LOG" || { cat "$GN_LOG" >&2; exit 1; }
GN="$(tail -n 1 "$GN_LOG")"
rm -f "$GN_LOG"
mkdir -p "$OUT"
{
    cat "$ROOT/tools/skia-args-ios.gn"
    echo "ios_use_simulator = $SIMULATOR"
    echo "extra_cflags = [ \"-ffile-prefix-map=../..=skia\", \"-ffile-prefix-map=$SKIA=skia\" ]"
    echo "extra_asmflags = [ \"-ffile-prefix-map=../..=skia\", \"-ffile-prefix-map=$SKIA=skia\" ]"
} > "$OUT/args.gn"
"$GN" gen "$OUT"
ninja -C "$OUT" libskia.a libskshaper.a libskparagraph.a libskunicode_icu.a libskunicode_core.a pathops libskcms.a \
    libharfbuzz.a libicu.a libpng.a libjpeg.a libwebp.a libwuffs.a libzlib.a libexpat.a libfreetype2.a
rm -f "$OUT/libpathops.a"
xcrun libtool -static -o "$OUT/libpathops.a" "$OUT"/obj/src/pathops/*.o
echo "$SKIA/$OUT"
