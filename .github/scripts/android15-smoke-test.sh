#!/usr/bin/env bash
set -euo pipefail

pkg="com.cinemora.app.standalone090"
repo_root="$(pwd)"
apk="$repo_root/app/build/outputs/apk/debug/CINEMORA_0.9.13_Expanded_Libraries_Android.apk"

echo "SMOKE_WORKDIR=$repo_root"
echo "SMOKE_STAGE=wait_for_device"
ls -lh "$apk"
test -s "$apk"
adb start-server >/dev/null 2>&1 || true
adb wait-for-device

echo "SMOKE_STAGE=wait_for_package_manager"
pm_ready=0
attempt=1
while [ "$attempt" -le 90 ]; do
  if adb shell cmd package list packages >/dev/null 2>&1; then
    pm_ready=1
    break
  fi
  echo "Waiting for Android package manager ($attempt/90)..."
  sleep 2
  attempt=$((attempt + 1))
done
if [ "$pm_ready" -ne 1 ]; then
  echo "Android package manager did not become responsive."
  adb logcat -d -t 8000 || true
  exit 1
fi

echo "SMOKE_STAGE=install_apk"
adb install -r "$apk"
echo "SMOKE_STAGE=verify_installed_package"
adb shell pm path "$pkg"
adb logcat -c >/dev/null 2>&1 || true

echo "SMOKE_STAGE=first_launch"
adb shell am force-stop "$pkg" || true
adb shell monkey -p "$pkg" -c android.intent.category.LAUNCHER 1
first_ready=0
attempt=1
while [ "$attempt" -le 60 ]; do
  if adb shell pidof "$pkg" 2>/dev/null | grep -Eq '[0-9]'; then
    first_ready=1
    break
  fi
  crash="$(adb logcat -d -t 3000 -s AndroidRuntime:E | grep -F "$pkg" || true)"
  if [ -n "$crash" ]; then
    echo "$crash"
    adb logcat -d -t 8000 || true
    exit 1
  fi
  sleep 2
  attempt=$((attempt + 1))
done
if [ "$first_ready" -ne 1 ]; then
  echo "CINEMORA first launch did not start."
  adb shell dumpsys package "$pkg" || true
  adb logcat -d -t 8000 || true
  exit 1
fi
sleep 5
adb shell dumpsys activity activities | grep -F "$pkg" >/dev/null
if adb logcat -d -t 8000 -s AndroidRuntime:E | grep -F "$pkg"; then
  adb logcat -d -t 8000 || true
  exit 1
fi
echo "SMOKE_STAGE=first_launch_passed"

echo "SMOKE_STAGE=force_stop_for_cold_relaunch"
adb shell am force-stop "$pkg"
stopped=0
attempt=1
while [ "$attempt" -le 20 ]; do
  running_pid="$(adb shell pidof "$pkg" 2>/dev/null | tr -d '\r' || true)"
  if [ -z "$running_pid" ]; then
    stopped=1
    break
  fi
  echo "Waiting for the app process to stop ($attempt/20): $running_pid"
  sleep 1
  attempt=$((attempt + 1))
done
if [ "$stopped" -ne 1 ]; then
  echo "CINEMORA process remained alive after force-stop."
  adb shell dumpsys activity activities || true
  adb logcat -d -t 8000 || true
  exit 1
fi

echo "SMOKE_STAGE=cold_relaunch"
adb shell monkey -p "$pkg" -c android.intent.category.LAUNCHER 1
cold_ready=0
attempt=1
while [ "$attempt" -le 60 ]; do
  if adb shell pidof "$pkg" 2>/dev/null | grep -Eq '[0-9]'; then
    cold_ready=1
    break
  fi
  crash="$(adb logcat -d -t 3000 -s AndroidRuntime:E | grep -F "$pkg" || true)"
  if [ -n "$crash" ]; then
    echo "$crash"
    adb logcat -d -t 8000 || true
    exit 1
  fi
  sleep 2
  attempt=$((attempt + 1))
done
if [ "$cold_ready" -ne 1 ]; then
  echo "CINEMORA cold relaunch did not start."
  adb shell dumpsys package "$pkg" || true
  adb logcat -d -t 8000 || true
  exit 1
fi
sleep 5
adb shell dumpsys activity activities | grep -F "$pkg" >/dev/null
if adb logcat -d -t 8000 -s AndroidRuntime:E | grep -F "$pkg"; then
  adb logcat -d -t 8000 || true
  exit 1
fi

echo "SMOKE_STAGE=cold_relaunch_passed"
echo "CINEMORA first-launch and cold-relaunch smoke tests passed."
