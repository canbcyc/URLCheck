#!/bin/bash
# Installs the alpha apk, opens each screen and prints what crashed.
PKG=com.canbcyc.urlcheck.alpha
NS=com.trianguloy.urlchecker
APK=$(ls app/build/outputs/apk/alpha/*.apk | head -1)
echo "APK: $APK"
adb root >/dev/null 2>&1; sleep 2
adb install -r "$APK" || exit 0

report() {
  echo "================ $1 ================"
  sleep 5
  adb logcat -d | grep -E -A30 "FATAL EXCEPTION|ASSERT_ERROR|Process: $PKG|ANR in" | head -120
  echo "--- resumed:"
  adb shell dumpsys activity activities | grep -E "topResumedActivity|mResumedActivity" | head -3
  adb logcat -c
}

adb logcat -c
adb shell am start -W -n "$PKG/$NS.activities.MainActivity"
report "MainActivity"

adb shell am start -W -n "$PKG/$NS.activities.ModulesActivity"
report "ModulesActivity"

adb shell am start -W -n "$PKG/$NS.activities.SettingsActivity"
report "SettingsActivity"

adb shell am start -W -n "$PKG/$NS.activities.ThemeActivity"
report "ThemeActivity"

adb shell am start -W -n "$PKG/$NS.activities.AboutActivity"
report "AboutActivity"

adb shell am start -W -a android.intent.action.VIEW -d "https://www.example.com/folder/file.html?utm_source=x" -n "$PKG/$NS.dialogs.MainDialog"
report "MainDialog (link)"
exit 0
