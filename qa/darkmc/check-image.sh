#!/bin/sh
set -eu
config=$(mktemp -d)
trap 'rm -rf "$config"' EXIT
export DOCKER_CONFIG="$config"
unset DOCKER_AUTH_CONFIG
image=ghcr.io/fczavian/darkmc-testing:1.6
docker manifest inspect "$image" > "$config/manifest"
digest=$(docker buildx imagetools inspect "$image" | awk '$1=="Digest:" {print $2;exit}')
[ "$digest" = sha256:f624d50e48b5a652fd74184256071d067f91be0dca3963177eafe8fe7b36e645 ] || { echo "Unexpected or unavailable digest $digest" >&2; exit 1; }
echo "Anonymous manifest verified $digest"
