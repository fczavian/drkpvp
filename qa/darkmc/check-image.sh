#!/bin/sh
set -eu
config=$(mktemp -d)
trap 'rm -rf "$config"' EXIT
export DOCKER_CONFIG="$config"
unset DOCKER_AUTH_CONFIG
image=ghcr.io/fczavian/darkmc-testing:1.1
docker manifest inspect "$image" > "$config/manifest"
digest=$(docker buildx imagetools inspect "$image" | awk '$1=="Digest:" {print $2;exit}')
[ "$digest" = sha256:4b67e2d63d74ffb290ec9f458919e443b0fa358d11b20494c7f6dd75f0200119 ] || { echo "Unexpected or unavailable digest $digest" >&2; exit 1; }
echo "Anonymous manifest verified $digest"
