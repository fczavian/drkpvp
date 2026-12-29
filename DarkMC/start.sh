#!/bin/bash
set -eu
umask 077
unset TUNNEL_TOKEN
cd /home/container
export HOME=$PWD MC_GAME_DIR=$PWD/game BIND_IP=0.0.0.0
[[ ${MC_HOST:-} =~ ^[a-zA-Z0-9][a-zA-Z0-9.-]*$ ]] || { echo 'Set MC_HOST to Practice DNS or IPv4'; exit 1; }
for p in "${MC_PORT:-}" "${SERVER_PORT:-}";do
 [[ $p =~ ^[1-9][0-9]{0,4}$ ]] && (( p<=65535 )) || exit 1
done
mkdir -p .private game/practice-mcp/screenshots game/mods
chmod 700 .private
if [[ ! -s .private/bearer ]];then
 node -e "require('fs').writeFileSync('.private/bearer',require('crypto').randomBytes(32).toString('hex')+'\n',{mode:0o600})"
fi
chmod 600 .private/bearer
printf '%s:%s\n' "$MC_HOST" "$MC_PORT" >game/practice-mcp/server.txt
cp /opt/darkmc/PracticeCapture.jar game/mods/
node /opt/darkmc/remote.mjs &
api=$!
viewer=''
if [[ ${FABRIC_ENABLED:-0} == 1 ]];then
 node /opt/darkmc/viewer.mjs &
 viewer=$!
fi
trap 'kill "$api" $viewer 2>/dev/null || true' TERM INT EXIT
while kill -0 "$api" 2>/dev/null;do
 if read -rt 1 line;then
  case "$line" in
   stop) exit 0;;
   rotate) rm -f .private/bearer; echo 'Restart for a new key'; exit 0;;
  esac
 else sleep 1;fi
done
wait "$api"
