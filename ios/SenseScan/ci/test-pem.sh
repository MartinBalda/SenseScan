#!/usr/bin/env bash
# Checks pem.sh with a throwaway key made here: every way of pasting it gives back the same key.
set -euo pipefail
cd "$(dirname "$0")"
key=$(openssl genpkey -algorithm EC -pkeyopt ec_paramgen_curve:P-256 2>/dev/null | tr -d '\r')
expected=$(printf '%s\n' "$key" | openssl pkey -pubout | tr -d '\r')
check() {
  local got
  got=$(PASTED="$2" bash pem.sh PASTED | openssl pkey -pubout | tr -d '\r')
  [ "$got" = "$expected" ] || { echo "FAIL: $1"; exit 1; }
}
refuse() {
  local message
  if message=$(PASTED="$2" bash pem.sh PASTED 2>&1); then echo "FAIL: accepted $1"; exit 1; fi
  case "$message" in *PASTED*) ;; *) echo "FAIL: $1 does not name the secret"; exit 1;; esac
}
check "as it is" "$key"
check "Windows line ends" "$(printf '%s' "$key" | sed $'s/$/\r/')"
check "joined lines" "$(printf '%s' "$key" | tr '\n' ' ')"
check "without its first and last lines" "$(printf '%s' "$key" | grep -v -- -----)"
refuse "an empty value" ""
refuse "another kind of key" "$(printf '%s' "$key" | sed 's/PRIVATE KEY/RSA PRIVATE KEY/')"
echo "pem.sh: all checks passed"
