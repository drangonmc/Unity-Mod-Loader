#!/bin/sh
set -eu
set -f
root=$(CDPATH='' cd -P -- "$(dirname -- "$0")" && pwd)
version=0.7.1-Beta
loader="$root/unity-loader-$version.jar"
if [ ! -f "$loader" ]; then
    loader="$root/versions/$version/unity-loader-$version.jar"
fi
argument_base=$PWD
mkdir -p "$root/standalone-instance" "$root/plugins"
cd "$root/standalone-instance"
exec java "-Dmc.unity.argumentBase=$argument_base" "-Dmc.unity.pluginsDir=$root/plugins" ${UNITY_JVM_OPTS:--Xms256m -Xmx2g} -jar "$loader" --runtime-dir "$root/cache/$version" nogui "$@"
