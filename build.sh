#!/bin/bash
# Builds and signs the LSPosed module APK. Usage: ./build.sh
set -euo pipefail
cd "$(dirname "$0")"
# Paths are for Termux + proot (Manjaro) on-device builds; override via environment.
J=${JAVA_BIN:-/usr/lib/jvm/java-17-openjdk/bin}          # javac/java/keytool (JDK 17+)
T=${TERMUX_PREFIX:-/data/data/com.termux/files/usr}       # provides zipalign, apksigner.jar
ZIPALIGN=${ZIPALIGN:-$T/bin/zipalign}
AAPT=${AAPT:-$T/bin/aapt}                                 # aapt (v1), only used for resources.arsc
APKSIGNER_JAR=${APKSIGNER_JAR:-$T/share/java/apksigner.jar}
ANDROID_JAR=${ANDROID_JAR:-/root/android-dev/libs/android-30.jar}  # any platform android.jar (API 30 used)
# classes.jar of the io.github.libxposed AARs (Maven Central, 102.0.0)
XPOSED_API_JAR=${XPOSED_API_JAR:-/root/android-dev/libs/libxposed-api.jar}                   # api (compile only)
XPOSED_SERVICE_JAR=${XPOSED_SERVICE_JAR:-/root/android-dev/libs/libxposed-service.jar}       # service (bundled)
XPOSED_INTERFACE_JAR=${XPOSED_INTERFACE_JAR:-/root/android-dev/libs/libxposed-interface.jar} # interface (bundled)
R8=${R8_JAR:-/root/android-dev/r8/r8-8.5.35.jar}                   # com.android.tools:r8 (for D8)
PY=${PYTHON:-/root/android-dev/venv/bin/python}                  # python with `pip install pyaxml lxml`
KEYSTORE=${KEYSTORE:-debug.keystore}                      # generated on first build if missing
KS_PASS=${KS_PASS:-android}
# This fork's package name replaces the upstream one in a copy of the sources at build time. The sources
# keep the upstream name so that upstream syncs do not conflict with (and silently undo) the rename.
UPSTREAM_ID=pro.dotslash.hypernative
APP_ID=top.lucas04.hyperpasskey

rm -rf out && mkdir -p out/cls out/dex out/app
cp -r AndroidManifest.xml META-INF src res out/app/
find out/app -type f \( -name '*.java' -o -name '*.xml' -o -path '*/META-INF/*' \) -exec sed -i.bak "s/${UPSTREAM_ID//./\\.}/$APP_ID/g" {} +
find out/app -name '*.bak' -exec rm -f {} +

$J/javac -encoding UTF-8 --release 8 -nowarn -cp "$ANDROID_JAR:$XPOSED_API_JAR:$XPOSED_SERVICE_JAR:$XPOSED_INTERFACE_JAR" -d out/cls $(find out/app/src -name '*.java')
$J/java -cp "$R8" com.android.tools.r8.D8 --release --min-api 30 \
    --lib "$ANDROID_JAR" --classpath "$XPOSED_API_JAR" --output out/dex \
    $(find out/cls -name '*.class') "$XPOSED_SERVICE_JAR" "$XPOSED_INTERFACE_JAR"

# Resources: aapt only builds resources.arsc (and copies PNGs). Termux aapt cannot resolve
# android: attributes, so every XML (manifest, adaptive icons) is compiled by mkxml.py instead;
# aapt gets attribute-free placeholders to register the XML resource entries.
mkdir -p out/res-stub
cp -r out/app/res/. out/res-stub/
for f in $(cd out/app/res && find . -name '*.xml' -not -path './values*'); do
    tag=$(grep -o '<[a-z][a-z-]*' "out/app/res/$f" | head -1 | tr -d '<')
    echo "<$tag/>" > "out/res-stub/$f"
done
mkdir -p out/stub && echo "<manifest package=\"$APP_ID\"/>" > out/stub/AndroidManifest.xml
"$AAPT" package -f -M out/stub/AndroidManifest.xml -S out/res-stub -I "$ANDROID_JAR" -F out/res.apk

$PY -I mkxml.py out/app/AndroidManifest.xml out/AndroidManifest.bin out/res.apk
mkdir -p out/xml
for f in $(cd out/app/res && find . -name '*.xml' -not -path './values*'); do
    mkdir -p "out/xml/$(dirname "$f")"
    $PY -I mkxml.py "out/app/res/$f" "out/xml/$f" out/res.apk
done

$PY -I - <<'EOF'
import os, zipfile
compiled = {}
for root, _, files in os.walk("out/xml"):
    for name in files:
        path = os.path.join(root, name)
        compiled["res/" + os.path.relpath(path, "out/xml")] = path
with zipfile.ZipFile("out/res.apk") as src, zipfile.ZipFile("out/unsigned.apk", "w") as z:
    for info in src.infolist():
        if info.filename == "AndroidManifest.xml" or info.filename in compiled:
            continue
        # resources.arsc must be stored uncompressed (Android 11+).
        method = zipfile.ZIP_STORED if info.filename == "resources.arsc" or info.filename.endswith(".png") \
            else zipfile.ZIP_DEFLATED
        z.writestr(zipfile.ZipInfo(info.filename), src.read(info.filename), method)
    for name, path in compiled.items():
        z.write(path, name, zipfile.ZIP_DEFLATED)
    z.write("out/AndroidManifest.bin", "AndroidManifest.xml", zipfile.ZIP_DEFLATED)
    z.write("out/dex/classes.dex", "classes.dex", zipfile.ZIP_DEFLATED)
    for name in ("java_init.list", "module.prop", "scope.list"):
        z.write("out/app/META-INF/xposed/" + name, "META-INF/xposed/" + name, compress_type=zipfile.ZIP_DEFLATED)
missing = set(compiled) - set(zipfile.ZipFile("out/res.apk").namelist())
if missing:
    raise SystemExit("aapt did not register: %s" % sorted(missing))
EOF
"$ZIPALIGN" -f 4 out/unsigned.apk out/aligned.apk

[ -f "$KEYSTORE" ] || $J/keytool -genkeypair -keystore "$KEYSTORE" -storepass "$KS_PASS" -keypass "$KS_PASS" \
    -alias key -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=hypernative" >/dev/null 2>&1
$J/java -jar "$APKSIGNER_JAR" sign --ks "$KEYSTORE" --ks-pass "pass:$KS_PASS" \
    --out out/hypernative.apk out/aligned.apk
echo "built: $(pwd)/out/hypernative.apk"
