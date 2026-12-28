#!/usr/bin/env bash
#
# install-watch-wifi.sh — Install the PreciousTracker Wear OS APK on a watch
# over ADB WiFi (wireless debugging, Android 11+ pairing flow supported by
# Wear OS 3.5+).
#
# Usage:
#   First time (pairing):
#     ./install-watch-wifi.sh -a ./PreciousTracker-wear-vX.Y.Z.apk --pair
#   Already paired:
#     ./install-watch-wifi.sh -a ./PreciousTracker-wear-vX.Y.Z.apk -i 192.168.1.42 -p 35817
#     ./install-watch-wifi.sh -a ./PreciousTracker-wear-vX.Y.Z.apk -i 192.168.1.42:35817
#
# The watch and the computer must be on the same WiFi network.
# See docs/SIDELOAD_WATCH_WIFI.md for the full guide and troubleshooting.

set -euo pipefail

APK_PATH=""
WATCH_IP=""
PORT=""
DO_PAIR="false"
PAIR_PORT=""
PAIR_CODE=""

usage() {
    grep '^# ' "$0" | cut -c3- | head -20
    exit 1
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        -a|--apk)      APK_PATH="$2"; shift 2 ;;
        -i|--ip)       WATCH_IP="$2"; shift 2 ;;
        -p|--port)     PORT="$2"; shift 2 ;;
        --pair)        DO_PAIR="true"; shift ;;
        --pair-port)   PAIR_PORT="$2"; shift 2 ;;
        --pair-code)   PAIR_CODE="$2"; shift 2 ;;
        -h|--help)     usage ;;
        *)             echo "Unknown argument: $1" >&2; usage ;;
    esac
done

[[ -z "$APK_PATH" ]] && { echo "Error: -a|--apk is required." >&2; usage; }
[[ -f "$APK_PATH" ]] || { echo "Error: APK not found: $APK_PATH" >&2; exit 1; }

find_adb() {
    if command -v adb >/dev/null 2>&1; then command -v adb; return; fi
    for c in "${ANDROID_HOME:-}/platform-tools/adb" \
             "${ANDROID_SDK_ROOT:-}/platform-tools/adb" \
             "$HOME/Android/Sdk/platform-tools/adb" \
             "$HOME/Library/Android/sdk/platform-tools/adb"; do
        [[ -x "$c" ]] && { echo "$c"; return; }
    done
    echo "Error: adb not found. Install Android platform-tools or set ANDROID_HOME." >&2
    exit 1
}

read_required() {
    local prompt="$1" value
    read -r -p "$prompt" value
    [[ -z "${value// /}" ]] && { echo "Error: empty value." >&2; exit 1; }
    echo "${value//[[:space:]]/}"
}

ADB="$(find_adb)"
echo "Using adb: $ADB"

[[ -z "$WATCH_IP" ]] && WATCH_IP="$(read_required 'Watch IP address (e.g. 192.168.1.42 or 192.168.1.42:35817): ')"
if [[ "$WATCH_IP" =~ ^([^:]+):([0-9]+)$ ]]; then
    WATCH_IP="${BASH_REMATCH[1]}"
    [[ -z "$PORT" ]] && PORT="${BASH_REMATCH[2]}"
fi

if [[ "$DO_PAIR" == "true" ]]; then
    [[ -z "$PAIR_PORT" ]] && PAIR_PORT="$(read_required 'Pairing port (shown in the watch pairing dialog): ')"
    [[ -z "$PAIR_CODE" ]] && PAIR_CODE="$(read_required '6-digit pairing code (shown on the watch): ')"

    echo "Pairing with ${WATCH_IP}:${PAIR_PORT} ..."
    "$ADB" pair "${WATCH_IP}:${PAIR_PORT}" "$PAIR_CODE" \
        || { echo "Error: adb pair failed. Check IP, port and code, then retry." >&2; exit 1; }
fi

[[ -z "$PORT" ]] && PORT="$(read_required 'Connection port shown under "Wireless debugging" on the watch: ')"

SERIAL="${WATCH_IP}:${PORT}"
echo "Connecting to $SERIAL ..."
"$ADB" connect "$SERIAL" || { echo "Error: adb connect failed." >&2; exit 1; }

if ! "$ADB" devices | tr -d '\r' | grep -qE "^${SERIAL//./\\.}[[:space:]]+device$"; then
    echo "Error: $SERIAL not listed as 'device' in adb devices." >&2
    echo "Check the watch screen for an authorization prompt, verify the port" >&2
    echo "(it changes after a reboot), and retry." >&2
    exit 1
fi

APK_NAME="$(basename "$APK_PATH")"
echo "Installing $APK_NAME on $SERIAL (replace, data kept) ..."
"$ADB" -s "$SERIAL" install -r "$APK_PATH" || { echo "Error: adb install failed." >&2; exit 1; }

INSTALLED_PKGS="$("$ADB" -s "$SERIAL" shell pm list packages | tr -d '\r' | sed 's/^package://' | grep -E '^com\.diabb\.precioustracker(\.debug)?$' || true)"
if [[ -n "$INSTALLED_PKGS" ]]; then
    EXPECTED_PKG="com.diabb.precioustracker"
    if [[ "$APK_NAME" =~ (debug|staging) ]]; then
        EXPECTED_PKG="com.diabb.precioustracker.debug"
    fi
    if printf '%s\n' "$INSTALLED_PKGS" | grep -qxF "$EXPECTED_PKG"; then
        TARGET_PKGS="$EXPECTED_PKG"
    else
        TARGET_PKGS="$INSTALLED_PKGS"
    fi
    for pkg in $TARGET_PKGS; do
        echo "OK: $pkg"
        if "$ADB" -s "$SERIAL" shell appops set "$pkg" REQUEST_INSTALL_PACKAGES allow >/dev/null 2>&1; then
            echo "OK: enabled REQUEST_INSTALL_PACKAGES for $pkg (offline phone-to-watch updates ready)."
        else
            echo "Note: could not set appops REQUEST_INSTALL_PACKAGES for $pkg (grant it on the watch if prompted)."
        fi
    done
else
    echo "Warning: install returned success but package 'com.diabb.precioustracker' was not listed." >&2
    echo "Check manually: adb -s $SERIAL shell pm list packages" >&2
fi

echo ""
echo "Done. Remember to disable Wireless debugging on the watch when finished"
echo "(Developer options > Wireless debugging > toggle off), especially on untrusted networks."
