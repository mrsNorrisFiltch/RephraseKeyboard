#!/bin/sh
# Needs (Debian/Ubuntu): aapt apksigner zipalign dalvik-exchange android-sdk-platform-23 default-jdk zip
set -e
cd "$(dirname "$0")"
JAR=${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}
rm -rf build && mkdir -p build/classes
javac -nowarn -source 8 -target 8 -bootclasspath "$JAR" -d build/classes src/com/rephrase/keyboard/*.java
dalvik-exchange --dex --output=build/classes.dex build/classes
aapt package -f -0 arsc -M AndroidManifest.xml -S res -I "$JAR" -F build/unsigned.apk
(cd build && zip -q unsigned.apk classes.dex)
zipalign -f 4 build/unsigned.apk build/aligned.apk
[ -f release.keystore ] || keytool -genkeypair -keystore release.keystore -storepass android -keypass android \
  -alias key -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Rephrase Keyboard"
apksigner sign --ks release.keystore --ks-pass pass:android --out build/RephraseKeyboard.apk build/aligned.apk
apksigner verify build/RephraseKeyboard.apk
