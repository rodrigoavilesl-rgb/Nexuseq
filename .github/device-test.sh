#!/bin/bash
# Instala, corre las pruebas de dispositivo y trae capturas aunque algo falle.
adb install -r app/build/outputs/apk/full/debug/app-full-debug.apk
adb install -r app/build/outputs/apk/androidTest/full/debug/app-full-debug-androidTest.apk
adb shell settings put global hide_error_dialogs 1
adb shell am force-stop com.google.android.apps.nexuslauncher || true
adb shell wm density 460   # 375 dp de ancho, como el teléfono de Rodrigo
adb logcat -c
timeout 360 adb shell am instrument -w cl.nexus.eq.v3.test/androidx.test.runner.AndroidJUnitRunner | tee inst.txt
mkdir -p shots
adb pull /sdcard/Android/data/cl.nexus.eq.v3/files/shots/. shots/ || true
adb logcat -d | grep -iE "nexus|DynamicsProc|AndroidRuntime|AudioFlinger.*error" | tail -400 > shots/logcat.txt || true
cp inst.txt shots/
grep -q "^OK (" inst.txt
