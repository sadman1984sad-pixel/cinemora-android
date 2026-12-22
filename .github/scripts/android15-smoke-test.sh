#!/usr/bin/env bash
set -euo pipefail

pkg="com.cinemora.app.standalone090"
repo_root="$(pwd)"
apk="$repo_root/app/build/outputs/apk/debug/CINEMORA_0.9.7_Neon_Purple_Android.apk"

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
  crash="$(adb logcat -d -t 3000 -s AndroidRuntime:E | grep -E 'FATAL EXCEPTION.*com\\.cinemora|Process:[ ]com\\.cinemora' || true)"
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
if adb logcat -d -t 8000 -s AndroidRuntime:E | grep -E 'FATAL EXCEPTION.*com\\.cinemora|Process:[ ]com\\.cinemora'; then
  adb logcat -d -t 8000 || true
  exit 1
fi
echo "SMOKE_STAGE=first_launch_passed"

echo "SMOKE_STAGE=force_stop_for_cold_relaunch"
adb shell am force-stop "$pkg"
sleep 2
stopped=0
attempt=1
while [ "$attempt" -le 15 ]; do
  stopped_state="$(adb shell dumpsys package "$pkg" | grep -E 'User 0:.*stopped=true' || true)"
  if [ -n "$stopped_state" ]; then
    stopped=1
    break
  fi
  sleep 1
  attempt=$((attempt + 1))
done
if [ "$stopped" -ne 1 ]; then
  echo "Package did not enter force-stopped state."
  adb shell dumpsys package "$pkg" || true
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
  crash="$(adb logcat -d -t 3000 -s AndroidRuntime:E | grep -E 'FATAL EXCEPTION.*com\\.cinemora|Process:[ ]com\\.cinemora' || true)"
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
if adb logcat -d -t 8000 -s AndroidRuntime:E | grep -E 'FATAL EXCEPTION.*com\\.cinemora|Process:[ ]com\\.cinemora'; then
  adb logcat -d -t 8000 || true
  exit 1
fi

echo "SMOKE_STAGE=cold_relaunch_passed"
echo "CINEMORA first-launch and cold-relaunch smoke tests passed."
