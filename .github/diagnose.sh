#!/bin/bash
# Installs the alpha apk, opens each screen and prints what crashed.
PKG=com.canbcyc.urlcheck.alpha
NS=com.trianguloy.urlchecker
APK=$(ls app/build/outputs/apk/alpha/*.apk | head -1)
echo "APK: $APK"
adb root >/dev/null 2>&1; sleep 2
adb install -r "$APK" || 
adb shell am start -W -n "$PKG/$NS.activities.BackupActivity"
report "BackupActivity"

# functional check: an imported list must show the instance button only for its site
adb shell am force-stop "$PKG"
adb shell "mkdir -p /data/data/$PKG/files/instances && printf 'nitter.net\n+https://web.archive.org/web/\n' > /data/data/$PKG/files/instances/x.com.txt && chmod -R 777 /data/data/$PKG/files"
check_ui() {
  adb shell am start -W -a android.intent.action.VIEW -d "$1" -n "$PKG/$NS.dialogs.MainDialog" >/dev/null
  sleep 6
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml | tr '>' '>\n' | grep -o 'text="[^"]*"' | head -40
}
echo "=========== UI x.com (instance button expected: nitter.net) ==========="
check_ui "https://x.com/user/status/1"
adb shell am force-stop "$PKG"
echo "=========== UI example.com (no instance button expected) ==========="
check_ui "https://www.example.com/a"
echo "=========== UI on an instance (expect: nitter.net (1/2) and arrows) ==========="
adb shell am force-stop "$PKG"
check_ui "https://nitter.net/user/status/1" | grep -E "nitter|archive|◀|▶|Open in"
echo "=========== UI on append instance (expect: web.archive.org (2/2)) ==========="
adb shell am force-stop "$PKG"
check_ui "https://web.archive.org/web/https://x.com/a" | grep -E "nitter|archive|◀|▶|Open in"
echo "=========== Shortcut with empty clipboard (expect the empty link window, no crash) ==========="
adb shell am force-stop "$PKG"
adb shell am start -W -n "$PKG/$NS.activities.ShortcutsActivity" >/dev/null
sleep 6
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
adb shell cat /sdcard/ui.xml | tr '>' '>\n' | grep -o 'text="[^"]*"' | head -12
adb shell dumpsys activity activities | grep -E "topResumedActivity" | head -2
adb logcat -d | grep -E -A20 "FATAL EXCEPTION" | head -40
exit 0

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

adb shell am start -W -n "$PKG/$NS.activities.BackupActivity"
report "BackupActivity"

# functional check: an imported list must show the instance button only for its site
adb shell am force-stop "$PKG"
adb shell "mkdir -p /data/data/$PKG/files/instances && printf 'nitter.net\n+https://web.archive.org/web/\n' > /data/data/$PKG/files/instances/x.com.txt && chmod -R 777 /data/data/$PKG/files"
check_ui() {
  adb shell am start -W -a android.intent.action.VIEW -d "$1" -n "$PKG/$NS.dialogs.MainDialog" >/dev/null
  sleep 6
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml | tr '>' '>\n' | grep -o 'text="[^"]*"' | head -40
}
echo "=========== UI x.com (instance button expected: nitter.net) ==========="
check_ui "https://x.com/user/status/1"
adb shell am force-stop "$PKG"
echo "=========== UI example.com (no instance button expected) ==========="
check_ui "https://www.example.com/a"
echo "=========== UI on an instance (expect: nitter.net (1/2) and arrows) ==========="
adb shell am force-stop "$PKG"
check_ui "https://nitter.net/user/status/1" | grep -E "nitter|archive|◀|▶|Open in"
echo "=========== UI on append instance (expect: web.archive.org (2/2)) ==========="
adb shell am force-stop "$PKG"
check_ui "https://web.archive.org/web/https://x.com/a" | grep -E "nitter|archive|◀|▶|Open in"
echo "=========== Shortcut with empty clipboard (expect the empty link window, no crash) ==========="
adb shell am force-stop "$PKG"
adb shell am start -W -n "$PKG/$NS.activities.ShortcutsActivity" >/dev/null
sleep 6
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
adb shell cat /sdcard/ui.xml | tr '>' '>\n' | grep -o 'text="[^"]*"' | head -12
adb shell dumpsys activity activities | grep -E "topResumedActivity" | head -2
adb logcat -d | grep -E -A20 "FATAL EXCEPTION" | head -40
exit 0
