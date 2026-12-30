#!/bin/sh
set -eu
config=$(mktemp -d)
trap 'rm -rf "$config"' EXIT
export DOCKER_CONFIG="$config"
unset DOCKER_AUTH_CONFIG
image=ghcr.io/fczavian/darkmc-testing:1.7
docker manifest inspect "$image" > "$config/manifest"
digest=$(docker buildx imagetools inspect "$image" | awk '$1=="Digest:" {print $2;exit}')
[ "$digest" = sha256:e6fe839b7f0930127edc561fe7cb01361012e7f9510c6ec219f95d77aa167151 ] || { echo "Unexpected or unavailable digest $digest" >&2; exit 1; }
echo "Anonymous manifest verified $digest"
