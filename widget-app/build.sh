#!/bin/sh
# GSBOX 앱(위젯 포함) 빌드. Ubuntu 24.04 기준:
#   sudo apt-get install -y aapt apksigner zipalign android-sdk-platform-23 dalvik-exchange
# 서명키: KEYSTORE=키파일경로 KEYSTORE_PASS=비밀번호 (키 별칭 gw). 키가 바뀌면 휴대폰에서 업데이트 설치가 안 됨
set -e
cd "$(dirname "$0")"
: "${KEYSTORE:?KEYSTORE=서명키 경로가 필요합니다}"
: "${KEYSTORE_PASS:?KEYSTORE_PASS=서명키 비밀번호가 필요합니다}"
JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf build; mkdir -p build/gen build/classes
aapt package -f -m -J build/gen -M AndroidManifest.xml -S res -I $JAR
javac -nowarn -encoding utf-8 -source 8 -target 8 -bootclasspath $JAR -d build/classes build/gen/kr/itit/webwidget/R.java src/kr/itit/webwidget/*.java
dalvik-exchange --dex --min-sdk-version=24 --output=build/classes.dex build/classes
aapt package -f -M AndroidManifest.xml -S res -I $JAR -F build/unsigned.apk
(cd build && zip -q unsigned.apk classes.dex)
zipalign -f 4 build/unsigned.apk build/aligned.apk
apksigner sign --ks "$KEYSTORE" --ks-pass "pass:$KEYSTORE_PASS" --ks-key-alias gw --out build/GSBOX.apk build/aligned.apk
apksigner verify build/GSBOX.apk
ls -l build/GSBOX.apk
