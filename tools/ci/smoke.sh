#!/usr/bin/env bash
# Starts an emulator, installs an app the way a person would, uses it and takes pictures.
#   smoke.sh phone|watch app.apk
set -uo pipefail
kind="$1"; apk="$2"; out="shots/$kind"; mkdir -p "$out"
sdk="$ANDROID_HOME"; bin="$sdk/cmdline-tools/latest/bin"; export PATH="$bin:$sdk/platform-tools:$sdk/emulator:$PATH"
if [ "$kind" = watch ]; then image="system-images;android-34;android-wear;x86_64"; device=wearos_large_round
else image="system-images;android-35;google_apis;x86_64"; device=pixel_5; fi
# The two tools disagree about where emulators live unless told.
export ANDROID_AVD_HOME="$HOME/.android/avd"; mkdir -p "$ANDROID_AVD_HOME"

fail() { echo "FAILED: $1"; echo "On the screen: $(words)"; adb exec-out screencap -p > "$out/failed.png"; adb logcat -d > "$out/log.txt"; grep -E 'grindquest|AndroidRuntime' "$out/log.txt" | tail -60; exit 1; }
shot() { adb exec-out screencap -p > "$out/$1.png"; echo "$1: $(words)"; }
# Android only describes the screen after a second in which nothing moved, so it can take a few tries.
screen() {
  adb shell rm -f /sdcard/ui.xml
  for _ in 1 2 3; do adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml 2>/dev/null | grep '<hierarchy' && return 0; done
}
words() { screen | grep -oE '(text|content-desc)="[^"]+"' | cut -d'"' -f2 | paste -sd'|'; }
# Not a pipe: grep leaving early would make the whole line count as failed.
has() { grep -qE "$1" <<< "$(screen)"; }
# Taps the middle of the first thing whose text or description matches, or of the last with "tail".
tap() {
  local box; box="$(screen | tr '>' '\n' | grep -E "(text|content-desc)=\"$1" | ${2:-head} -1 | grep -oE 'bounds="[^"]*"' | grep -oE '[0-9]+' | tr '\n' ' ')"
  [ -n "$box" ] || fail "nothing on screen says $1"
  set -- $box; adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2)); sleep 2
}
see() { for _ in 1 2 3 4 5 6 7 8; do has "$1" && return 0; sleep 2; done; fail "the screen never showed $1"; }
gone() { for _ in 1 2 3 4; do has "$1" || return 0; sleep 2; done; fail "the screen kept showing $1"; }
# Scrolls down until it shows. Not for the watch, where a swipe goes to the next page.
reach() { for _ in 1 2 3 4 5 6; do has "(text|content-desc)=\"$1" && return 0; adb shell input swipe 540 1500 540 900 300; sleep 1; done; fail "nothing further down says $1"; }
open() { adb shell am start -W -n "app.grindquest/app.grindquest.$kind.MainActivity" > /dev/null; sleep 5; }
# While a rest counts down Android can't describe the screen, so its button is pressed by place.
skip() {
  local at=(298 360); [ "$kind" = phone ] && at=(920 400)
  adb shell input tap "${at[@]}"; sleep 1
  see 'Set done'; gone 'rest left|then '
}
# Goes to the watch face or home screen in the middle of a rest and lets the time pass.
rest_alarm() {
  adb shell input keyevent KEYCODE_HOME; sleep 2
  for _ in $(seq 10); do
    adb shell date "@$(($(adb shell date +%s | tr -d '\r') + 25))" > /dev/null; sleep 3
    grep -q 'Rest is over' <<< "$(adb shell dumpsys notification --noredact)" && { echo "The rest alarm came."; return 0; }
  done
  fail "nothing told that the rest was over"
}

sdkmanager --install emulator "$image" < /dev/null > sdk.log 2>&1 || { tail -20 sdk.log; exit 1; }
echo no | avdmanager create avd -n test -k "$image" -d "$device" --force > /dev/null || exit 1
emulator -avd test -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect > emulator.log 2>&1 &
emulator=$!
sleep 5; kill -0 $emulator 2>/dev/null || { tail -30 emulator.log; exit 1; }
timeout 300 adb wait-for-device || { tail -30 emulator.log; exit 1; }
for _ in $(seq 150); do [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break; sleep 2; done
adb root > /dev/null; sleep 4; adb wait-for-device
adb shell svc power stayon true
adb shell input keyevent 82
[ "$kind" = watch ] && sleep 40 # A watch goes on starting for a while after it says it has, and then opens its watch face.
# The tests count on an afternoon. Another date doesn't last, because the emulator puts its own back every now and then,
# in the middle of a workout too. So the day is the real one, in a time zone where it is between two and three.
ahead=$((14 - 10#$(date -u +%H))); [ $ahead -ge 0 ] && zone="Etc/GMT-$ahead" || zone="Etc/GMT+$((-ahead))"
adb shell settings put global auto_time_zone 0; adb shell cmd alarm set-timezone "$zone" > /dev/null; sleep 2
[ "$(adb shell date +%H | tr -d '\r')" = "$(TZ="$zone" date +%H)" ] || fail "the time zone didn't change to $zone"
echo "It is $(adb shell date | tr -d '\r') there."
adb logcat -c

adb install "$apk" || fail "the app didn't install"
adb shell am start -W -n "app.grindquest/app.grindquest.$kind.MainActivity" || fail "the app didn't start"
sleep 8

if [ "$kind" = phone ]; then
  shot 1-first-start
  has 'permission_allow_button' && tap 'Allow"'
  see "$(adb shell date +%A | tr -d '\r')"
  shot 2-home
  adb shell cmd statusbar expand-notifications; sleep 2; shot 3-reminder
  see 'Time for 250 ml'
  tap "Drank it"
  adb shell cmd statusbar collapse; sleep 2
  see '0\.25'
  tap '\+250 ml'
  see '0\.5'
  tap "Settings"; shot 4-settings
  tap "Trail"; tap "Sleep"; shot 5-sleep
  adb shell input keyevent KEYCODE_BACK; sleep 1
  # Closed and started again, everything must still be there.
  adb shell am force-stop app.grindquest
  open
  see '0\.5'
  shot 6-after-restart

  # A whole workout.
  tap 'Workout"' tail
  see 'Routines'
  shot 7-workout
  tap 'Start"'
  see 'Set done'
  tap 'More kg'
  see '"22\.5'
  shot 8-first-set
  tap 'Set done'
  shot 9-rest
  rest_alarm
  adb shell cmd statusbar expand-notifications; sleep 2; shot 10-rest-over
  tap 'Rest is over'
  see 'Set done'
  shot 11-second-set
  # The same workout in the other two looks.
  for look in Scoreboard 'Day line' Trail; do
    tap 'Settings"' tail; reach "$look\""; tap "$look\""; tap 'Workout"' tail
    see 'Set done|Finish set|start rest'
    [ "$look" = Trail ] || shot "12-$(tr -d ' ' <<< "$look")"
  done
  adb shell am force-stop app.grindquest; open
  tap 'Workout"' tail
  for set in $(seq 2 12); do
    reach 'Set done'; tap 'Set done'
    [ "$set" = 12 ] || skip
  done
  reach 'Finish workout'; shot 13-all-done
  tap 'Finish workout'
  see '1 of 3 this week'
  adb shell am force-stop app.grindquest; open
  tap 'Workout"' tail
  see '1 of 3 this week'
  shot 14-after-workout
  reach '.*12 sets'
else
  shot 1-water
  see '\+250 ml'
  tap '\+250 ml'
  see '0\.25'
  shot 2-one-glass
  adb shell pm grant app.grindquest android.permission.POST_NOTIFICATIONS

  # A whole workout.
  adb shell input swipe 200 330 200 80 200; sleep 2; shot 3-workout
  tap 'Example: Full body A'
  see 'Set done'
  tap 'More kg'
  see '"22\.5'
  shot 4-first-set
  tap 'Set done'
  shot 5-rest
  rest_alarm
  shot 6-rest-over
  # It opens on the workout, also after the app was gone.
  adb shell am force-stop app.grindquest; open
  see 'Set done'
  shot 7-second-set
  for set in $(seq 2 12); do tap 'Set done'; [ "$set" = 12 ] || skip; done
  see 'Finish workout'; shot 8-all-done
  tap 'Finish workout'
  see '1 of 3 this week'
  shot 9-after-workout

  adb shell input swipe 200 330 200 80 200; sleep 2; shot 10-more
  adb shell am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation add-tile \
    --ecn component app.grindquest/app.grindquest.watch.WaterTile; sleep 4
  adb shell am broadcast -a com.google.android.wearable.app.DEBUG_SYSUI --es operation show-tile --ei index 0; sleep 5
  shot 11-tile
fi
if adb logcat -d | grep -A25 'FATAL EXCEPTION'; then fail "the app crashed"; fi
adb install -r "$apk" > /dev/null || fail "the same version didn't install over itself"
echo "The $kind app works in the emulator."
adb emu kill > /dev/null
exit 0
