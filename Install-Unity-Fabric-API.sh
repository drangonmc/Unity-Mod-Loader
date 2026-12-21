#!/bin/sh
set -eu
set -f
root=$(CDPATH='' cd -P -- "$(dirname -- "$0")" && pwd)
exec python3 "$root/tools/unity.py" fabric-api "$@"
