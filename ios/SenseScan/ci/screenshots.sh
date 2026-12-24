#!/usr/bin/env bash
# Screenshots of the home, camera, settings, guide, first steps, practice (top and end) and About
# screens on two simulators («Escanear el texto del producto» needs a read code, so it is not captured): an iPhone SE (3rd
# generation), the smallest supported phone, and a large iPhone with a Dynamic Island.
# Usage: screenshots.sh <path to SenseScan.app> <output directory>
# SCREENSHOT_SCREENS, when set, captures only the screens it names, separated by spaces or commas
# (for example "practice home"), to spend fewer build minutes when only those screens changed;
# ci/screen-list.sh checks the names (tested by ci/test-screen-list.sh).
set -euo pipefail

app="$1"
out="$2"
bundle="io.github.martinbalda.sensescan"
screens=$(bash "$(dirname "$0")/screen-list.sh")
echo "Screens: $screens"
mkdir -p "$out"

# Prints "<udid>|<name>" for the first available device whose name matches, newest runtime first.
pick() {
  xcrun simctl list devices available -j | python3 -c '
import json, re, sys
patterns = sys.argv[1:]
runtimes = json.load(sys.stdin)["devices"]
def version(key):
    return [int(n) for n in re.findall(r"\d+", key.split(".")[-1])]
ios = sorted((k for k in runtimes if ".iOS-" in k), key=version, reverse=True)
for pattern in patterns:
    for runtime in ios:
        for device in runtimes[runtime]:
            if re.fullmatch(pattern, device["name"]):
                print(device["udid"] + "|" + device["name"])
                sys.exit(0)
sys.exit(1)
' "$@"
}

# Newer Xcode images ship no SE device by default (run 45708025315 fell back to an iPhone 17e,
# a 6.1-inch screen), so create one from its device type on the newest runtime that accepts it.
create_se() {
  local type runtime udid
  type=$(xcrun simctl list devicetypes -j | python3 -c '
import json, sys
for t in json.load(sys.stdin)["devicetypes"]:
    if t["name"] == "iPhone SE (3rd generation)":
        print(t["identifier"]); break
') || return 1
  [ -n "$type" ] || return 1
  for runtime in $(xcrun simctl list runtimes available -j | python3 -c '
import json, sys
ios = [r for r in json.load(sys.stdin)["runtimes"] if r.get("platform") == "iOS" and r.get("isAvailable")]
for r in sorted(ios, key=lambda r: [int(n) for n in r["version"].split(".")], reverse=True):
    print(r["identifier"])
'); do
    if udid=$(xcrun simctl create "iPhone SE (3rd generation)" "$type" "$runtime" 2>/dev/null); then
      echo "$udid|iPhone SE (3rd generation), $runtime"
      return 0
    fi
  done
  return 1
}

se=$(pick 'iPhone SE \(3rd generation\)' 'iPhone SE.*') || se=$(create_se) \
  || se=$(pick 'iPhone 1[0-9]e' 'iPhone [0-9]+') \
  || { echo "No small iPhone simulator available" >&2; exit 1; }
# Pro Max models from the iPhone 14 on have a Dynamic Island; then any Pro, then any iPhone.
promax=$(pick 'iPhone (1[4-9]|[2-9][0-9]) Pro Max' 'iPhone (1[4-9]|[2-9][0-9]) Pro' 'iPhone [0-9]+ Plus' 'iPhone [0-9]+') \
  || { echo "No large iPhone simulator available" >&2; exit 1; }
echo "Small simulator: ${se#*|}"
echo "Large simulator: ${promax#*|}"

# Takes <udid> <file> <language> <locale> [screen]: launches the app in that language, on the home
# screen or on the screen a debug build opens for -SenseScanScreen (scan, settings, guide,
# first-steps, practice, practice-end, about), and captures it.
# The home screen passes "home", so a debug build skips the first-launch «Primeros pasos».
# The app writes tmp/screenshot-ready in its data container (ScreenshotReady.fileName in
# HomeView.swift) once its screen has opened; the capture waits for it, up to ready_timeout
# seconds, instead of a fixed 6 s that left 4 of 35 captures blank on cold launches. After two marks in a row fail to come, the app is not
# writing them (for example a build without the debug screenshot path), so the remaining
# captures on that simulator wait the old fixed 6 s instead of the full timeout each; the next
# simulator polls again.
ready_timeout=60
fixed_wait=6
misses_in_a_row=0
unmarked=()
shoot() {
  local udid="$1" file="$2" language="$3" locale="$4" screen="${5:-}"
  local extra=(-SenseScanScreen "${screen:-home}")
  local container ready="" waited=0
  container=$(xcrun simctl get_app_container "$udid" "$bundle" data 2>/dev/null) || container=""
  if [ -n "$container" ] && [ -d "$container" ]; then
    ready="$container/tmp/screenshot-ready"
  else
    echo "No data container for $bundle; $file waits a fixed ${fixed_wait} s" >&2
  fi
  xcrun simctl terminate "$udid" "$bundle" >/dev/null 2>&1 || true
  if [ -n "$ready" ]; then rm -f "$ready"; fi
  xcrun simctl launch "$udid" "$bundle" -AppleLanguages "($language)" -AppleLocale "$locale" ${extra[@]+"${extra[@]}"}
  if [ -n "$ready" ] && [ "$misses_in_a_row" -lt 2 ]; then
    until [ -e "$ready" ] || [ "$waited" -ge "$ready_timeout" ]; do
      sleep 1
      waited=$((waited + 1))
    done
    if [ -e "$ready" ]; then
      echo "Ready after ${waited} s"
      misses_in_a_row=0
    else
      echo "No ready mark after ${ready_timeout} s; capturing $file anyway" >&2
      misses_in_a_row=$((misses_in_a_row + 1))
      unmarked+=("$file")
      if [ "$misses_in_a_row" -ge 2 ]; then
        echo "Two ready marks missed in a row: the rest of this simulator's captures wait a fixed ${fixed_wait} s" >&2
      fi
    fi
  else
    sleep "$fixed_wait"
    unmarked+=("$file")
  fi
  sleep 1
  xcrun simctl io "$udid" screenshot "$out/$file"
  echo "Saved $file"
}

# Takes <udid> <prefix> <also dark>: boots the simulator, installs the app and takes its screenshots.
capture() {
  local udid="$1" prefix="$2" dark="$3"
  misses_in_a_row=0
  xcrun simctl bootstatus "$udid" -b
  xcrun simctl ui "$udid" appearance light
  # A fixed, clean status bar so screenshots compare across runs; not essential.
  xcrun simctl status_bar "$udid" override --time 9:41 --batteryState charged --batteryLevel 100 || true
  xcrun simctl install "$udid" "$app"
  # The simulator has no camera; granting access first keeps the permission alert off the scan
  # screen, which then shows its «no camera» notice under the title. Older simctl versions do not
  # know the camera service: say so, and the scan screenshots then show the alert instead.
  xcrun simctl privacy "$udid" grant camera "$bundle"     || echo "Could not grant the camera; the scan screenshots may show the permission alert" >&2
  local screen
  for screen in $screens; do
    local arg=""
    [ "$screen" != home ] && arg="$screen"
    shoot "$udid" "$prefix-es-$screen.png" es es_AR "$arg"
    shoot "$udid" "$prefix-en-$screen.png" en en_US "$arg"
    if [ "$dark" = yes ]; then
      xcrun simctl ui "$udid" appearance dark
      shoot "$udid" "$prefix-es-$screen-dark.png" es es_AR "$arg"
      xcrun simctl ui "$udid" appearance light
    fi
  done
  xcrun simctl shutdown "$udid" || true
}

capture "${se%%|*}" se yes
capture "${promax%%|*}" promax no
ls -l "$out"
# Captures taken without the app's ready mark may be blank: name them so the run shows it.
if [ "${#unmarked[@]}" -gt 0 ]; then
  echo "WARNING: ${#unmarked[@]} captures were taken without a ready mark and may be blank: ${unmarked[*]}" >&2
fi
