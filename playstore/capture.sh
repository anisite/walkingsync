#!/bin/bash
# usage: capture.sh <fr|en>
ADB="$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"; S=192.168.1.235:5555; export MSYS_NO_PATHCONV=1
L=$1; D=captures/$L; mkdir -p $D
"$ADB" -s $S shell cmd locale set-app-locales com.kadenzo --locales $L
"$ADB" -s $S shell am force-stop com.kadenzo; sleep 1
"$ADB" -s $S shell am start -n com.kadenzo/.MainActivity >/dev/null; sleep 4
"$ADB" -s $S shell dumpsys window | grep mCurrentFocus
"$ADB" -s $S exec-out screencap -p > $D/home.png
"$ADB" -s $S shell input tap 504 806; sleep 2
"$ADB" -s $S shell input tap 502 2085; sleep 5
"$ADB" -s $S shell dumpsys window | grep mCurrentFocus
"$ADB" -s $S exec-out screencap -p > $D/ride.png
OLD=$("$ADB" -s $S shell settings get system accelerometer_rotation | tr -d '\r')
"$ADB" -s $S shell settings put system accelerometer_rotation 0; "$ADB" -s $S shell settings put system user_rotation 1; sleep 3
"$ADB" -s $S exec-out screencap -p > $D/paysage.png
"$ADB" -s $S shell settings put system user_rotation 0; "$ADB" -s $S shell settings put system accelerometer_rotation ${OLD:-1}; sleep 2
echo "attente securite FC..."
sleep 88
"$ADB" -s $S shell dumpsys window | grep mCurrentFocus
"$ADB" -s $S exec-out screencap -p > $D/securite.png
"$ADB" -s $S shell input tap 502 2077; sleep 2
echo fini
