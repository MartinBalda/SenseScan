#!/usr/bin/env bash
# Tests for ci/screen-list.sh, the SCREENSHOT_SCREENS parsing of ci/screenshots.sh.
# Runs anywhere bash runs, no simulator needed: bash ci/test-screen-list.sh
set -uo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
failures=0

# Takes <expected exit> <expected output> <value or the word UNSET>.
check() {
  local want_status="$1" want="$2" value="$3" got status
  if [ "$value" = UNSET ]; then
    got=$(unset SCREENSHOT_SCREENS; bash "$here/screen-list.sh" 2>/dev/null); status=$?
  else
    got=$(SCREENSHOT_SCREENS="$value" bash "$here/screen-list.sh" 2>/dev/null); status=$?
  fi
  if [ "$status" != "$want_status" ] || [ "$got" != "$want" ]; then
    echo "FAIL [$value]: exit $status, output '$got'; expected exit $want_status, output '$want'"
    failures=$((failures + 1))
  fi
}

all="home scan settings guide first-steps practice practice-end about"
check 0 "$all" UNSET
check 0 "$all" ""
check 0 "practice home" "practice home"
check 0 "practice about" "practice,about"
check 0 "practice practice-end" " practice , practice-end "
check 1 "" "pratice"
check 1 "" "practice *"
check 1 "" $'\t'
check 1 "" $'\n'
check 1 "" $'\t\n '
check 1 "" ","

if [ "$failures" -eq 0 ]; then echo "screen-list: all checks passed"; else exit 1; fi
