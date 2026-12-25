#!/usr/bin/env bash
# Prints the private key in the variable named $1 as a PEM file, whatever the line breaks of the
# pasted value: a secret's field may keep Windows line ends or join the lines. Never logs the key.
set -euo pipefail
label="PRIVATE KEY"
body=$(printf '%s' "${!1:-}" | tr -d '\r' | sed -e "s/-----BEGIN $label-----//" -e "s/-----END $label-----//" | tr -d ' \n\t')
[ -n "$body" ] || { echo "The secret $1 is missing." >&2; exit 1; }
case "$body" in *[!A-Za-z0-9+/=]*) echo "The secret $1 is not a \"$label\" in PEM form." >&2; exit 1;; esac
echo "-----BEGIN $label-----"
printf '%s' "$body" | fold -w 64
echo
echo "-----END $label-----"
