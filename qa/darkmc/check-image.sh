#!/bin/sh
set -eu
config=$(mktemp -d)
trap 'rm -rf "$config"' EXIT
export DOCKER_CONFIG="$config"
unset DOCKER_AUTH_CONFIG
image=ghcr.io/fczavian/darkmc-testing:1.5
docker manifest inspect "$image" > "$config/manifest"
digest=$(docker buildx imagetools inspect "$image" | awk '$1=="Digest:" {print $2;exit}')
[ "$digest" = sha256:a23173a3a2f271a2f3a4c7355ad844d32e3d2834ba5a251aba80ce85ba7a2cfd ] || { echo "Unexpected or unavailable digest $digest" >&2; exit 1; }
echo "Anonymous manifest verified $digest"
