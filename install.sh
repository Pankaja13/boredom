#!/usr/bin/env bash
set -euo pipefail

project_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
device_serial=""
launch=false

usage() {
    cat <<'EOF'
Usage: ./install.sh [SERIAL | --serial SERIAL] [--launch]

Build and install the debug app without clearing its data.
Uses the first ready device reported by ADB by default.
  SERIAL           Select a device by serial (overrides ANDROID_SERIAL).
  --serial SERIAL  Select a device by serial using a named option.
  --launch         Open the app after installation.
  -h, --help       Show this help.
EOF
}

fail() {
    printf 'Error: %s\n' "$*" >&2
    exit 1
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        -s|--serial)
            [[ $# -ge 2 && -n "$2" && "$2" != -* ]] || fail "--serial requires a device serial."
            [[ -z "$device_serial" ]] || fail "Specify only one device serial."
            device_serial="$2"
            shift 2
            ;;
        --launch) launch=true; shift ;;
        -h|--help) usage; exit 0 ;;
        -*) fail "Unknown option: $1. Use --help for usage." ;;
        *)
            [[ -z "$device_serial" ]] || fail "Specify only one device serial."
            device_serial="$1"
            shift
            ;;
    esac
done

# Read SDK configuration as data, never as shell code.
local_sdk=""
if [[ -f "$project_dir/local.properties" ]]; then
    while IFS='=' read -r key value || [[ -n "$key" ]]; do
        if [[ "$key" == "sdk.dir" ]]; then
            local_sdk="${value%$'\r'}"
            local_sdk="${local_sdk//\\ / }"
            break
        fi
    done < "$project_dir/local.properties"
fi

adb_bin="$(command -v adb || true)"
if [[ -z "$adb_bin" ]]; then
    for sdk_dir in "$local_sdk" "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" \
        "$HOME/Library/Android/sdk" "$HOME/Android/Sdk"; do
        if [[ -n "$sdk_dir" && -x "$sdk_dir/platform-tools/adb" ]]; then
            adb_bin="$sdk_dir/platform-tools/adb"
            break
        fi
    done
fi
[[ -n "$adb_bin" ]] || fail "adb not found. Install Android SDK Platform-Tools and set ANDROID_HOME or add adb to PATH."

device_serial="${device_serial:-${ANDROID_SERIAL:-}}"
if [[ -z "$device_serial" ]]; then
    device_list="$("$adb_bin" devices)"
    while IFS=$' \t\r' read -r serial state _; do
        if [[ "$state" == "device" ]]; then
            device_serial="$serial"
            break
        fi
    done <<< "$device_list"
    [[ -n "$device_serial" ]] || fail "No authorized device. Connect a phone, enable USB debugging, and accept its authorization prompt; or start an emulator."
fi

device_state="$("$adb_bin" -s "$device_serial" get-state)"
[[ "${device_state%$'\r'}" == "device" ]] || fail "Device $device_serial is not ready. Check adb devices and the phone's authorization prompt."

cd "$project_dir"
printf 'Building debug app for %s…\n' "$device_serial"
./gradlew :app:assembleDebug
"$adb_bin" -s "$device_serial" install -r -t "$project_dir/app/build/outputs/apk/debug/app-debug.apk"

if [[ "$launch" == true ]]; then
    "$adb_bin" -s "$device_serial" shell am start -W -n com.punk.boredom/.MainActivity
fi
printf 'Installed boredom on %s.\n' "$device_serial"
