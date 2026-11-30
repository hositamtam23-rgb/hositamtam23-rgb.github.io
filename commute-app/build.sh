#!/usr/bin/env bash
# Builds commute.apk without Gradle, using Ubuntu packages:
#   apt-get install aapt apksigner zipalign dalvik-exchange android-sdk-platform-23
set -euo pipefail
cd "$(dirname "$0")"
JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf build && mkdir -p build/gen build/classes

# app icon
python3 - <<'PY'
from PIL import Image, ImageDraw
im = Image.new("RGBA", (192, 192), (0, 0, 0, 0))
d = ImageDraw.Draw(im)
d.ellipse((8, 8, 184, 184), fill=(47, 93, 80))
d.ellipse((52, 48, 120, 116), fill=(255, 196, 61))
d.rounded_rectangle((70, 96, 150, 140), 22, fill=(255, 255, 255))
im.save("res/drawable/icon.png")
PY

aapt package -f -M AndroidManifest.xml -S res -I "$JAR" -J build/gen -F build/res.apk
javac -source 8 -target 8 -bootclasspath "$JAR" -encoding UTF-8 -Xlint:-options \
  -d build/classes $(find build/gen -name R.java) src/kr/commute/*.java
# off-device self-checks of the pure logic (needs android.jar for the classes that import android.*)
java -cp build/classes:"$JAR" kr.commute.Outfit
java -cp build/classes:"$JAR" kr.commute.AlarmReceiver
java -cp build/classes:"$JAR" kr.commute.Briefing
java -cp build/classes:"$JAR" kr.commute.Speech >/dev/null

dalvik-exchange --dex --min-sdk-version=23 --output=build/classes.dex build/classes
cp build/res.apk build/unsigned.apk
(cd build && zip -q unsigned.apk classes.dex)
zipalign -f -p 4 build/unsigned.apk build/aligned.apk

[ -f debug.keystore ] || keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
  -alias commute -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Commute" >/dev/null 2>&1
apksigner sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android \
  --out commute.apk build/aligned.apk
apksigner verify --print-certs commute.apk | head -1
echo "built: $(pwd)/commute.apk"
