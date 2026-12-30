#!/bin/sh
set -eu
config=$(mktemp -d)
trap 'rm -rf "$config"' EXIT
export DOCKER_CONFIG="$config"
unset DOCKER_AUTH_CONFIG
image=ghcr.io/fczavian/darkmc-testing:1.7
docker manifest inspect "$image" > "$config/manifest"
digest=$(docker buildx imagetools inspect "$image" | awk '$1=="Digest:" {print $2;exit}')
[ "$digest" = sha256:bfec469b09e7e3246fd89a6edd29d28a5799df04a33be15f49b14c7fbcd4bdf0 ] || { echo "Unexpected or unavailable digest $digest" >&2; exit 1; }
echo "Anonymous manifest verified $digest"
