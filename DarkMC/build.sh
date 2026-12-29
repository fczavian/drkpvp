#!/bin/sh
set -eu
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
curl -fsSL https://maven.fabricmc.net/net/fabricmc/fabric-loader/0.18.4/fabric-loader-0.18.4.jar -o "$tmp/loader.jar"
javac --release 21 -proc:none -cp "$tmp/loader.jar" -d "$tmp" fabric/Capture.java
jar cf PracticeCapture.jar -C "$tmp" qa -C fabric fabric.mod.json
