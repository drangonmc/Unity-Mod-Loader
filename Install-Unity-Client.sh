#!/bin/sh
set -eu
set -f
root=$(CDPATH='' cd -P -- "$(dirname -- "$0")" && pwd)
version=0.7.2-Beta
loader="$root/unity-loader-$version.jar"
if [ ! -f "$loader" ]; then
    loader="$root/versions/$version/unity-loader-$version.jar"
fi
if [ "$#" -gt 0 ]; then
    launcher=$1
elif [ "$(uname -s)" = Darwin ]; then
    launcher="$HOME/Library/Application Support/minecraft"
else
    launcher="$HOME/.minecraft"
fi
exec java ${UNITY_JVM_OPTS:-} -jar "$loader" --install-client "$launcher"
