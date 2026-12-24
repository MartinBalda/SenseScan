#!/usr/bin/env bash
# Prints the screens ci/screenshots.sh captures, separated by single spaces: the names in
# SCREENSHOT_SCREENS (spaces, tabs, newlines or commas between them), or every screen when it is
# unset or empty. Exits 1, printing nothing, on an unknown name or a value with no name in it.
# Each name must be one HomeView's ScreenshotStart opens, or "home".
set -euo pipefail
set -f # a name such as "*" must not expand to file names

all_screens="home scan settings guide first-steps practice practice-end about"
value="${SCREENSHOT_SCREENS:-}"
if [ -z "$value" ]; then
  echo "$all_screens"
  exit 0
fi

screens=()
for screen in ${value//,/ }; do
  case " $all_screens " in
    *" $screen "*) screens+=("$screen") ;;
    *) echo "Unknown screen '$screen' in SCREENSHOT_SCREENS; known: $all_screens" >&2; exit 1 ;;
  esac
done
if [ "${#screens[@]}" -eq 0 ]; then
  echo "SCREENSHOT_SCREENS names no screen; known: $all_screens" >&2
  exit 1
fi
echo "${screens[*]}"
