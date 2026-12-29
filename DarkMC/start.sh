#!/bin/bash
set -eu
umask 077
cd /home/container
export HOME=$PWD MC_GAME_DIR=$PWD/game BIND_IP=127.0.0.1
token_error() { echo "DarkMC TUNNEL_TOKEN: $1" >&2; exit 1; }
[[ -v TUNNEL_TOKEN ]] || token_error 'not supplied by Wings. Check the assigned egg and server Startup variables.'
export -n TUNNEL_TOKEN
# Accept whitespace, matching quotes, and copied Cloudflare install commands.
# Never evaluate input or include it in diagnostics.
trim_token() {
 TUNNEL_TOKEN="${TUNNEL_TOKEN#"${TUNNEL_TOKEN%%[![:space:]]*}"}"
 TUNNEL_TOKEN="${TUNNEL_TOKEN%"${TUNNEL_TOKEN##*[![:space:]]}"}"
}
trim_token
[[ -n $TUNNEL_TOKEN ]] || token_error 'empty. Save the value on the worker server Startup page.'
if [[ $TUNNEL_TOKEN =~ (^|[[:space:]])--token(=|[[:space:]]+)(.+)$ ]]; then
 TUNNEL_TOKEN=${BASH_REMATCH[3]}
elif [[ $TUNNEL_TOKEN =~ (^|[[:space:]])cloudflared[[:space:]]+service[[:space:]]+install[[:space:]]+(.+)$ ]]; then
 TUNNEL_TOKEN=${BASH_REMATCH[2]}
fi
trim_token
case "$TUNNEL_TOKEN" in
 \"*\") TUNNEL_TOKEN=${TUNNEL_TOKEN:1:-1} ;;
 \'*\') TUNNEL_TOKEN=${TUNNEL_TOKEN:1:-1} ;;
esac
trim_token
[[ $TUNNEL_TOKEN =~ ^[a-zA-Z0-9_+/=-]+$ ]] || token_error 'unexpected characters. Paste only the tunnel token.'
(( ${#TUNNEL_TOKEN} >= 40 && ${#TUNNEL_TOKEN} <= 4096 )) || token_error 'unexpected length. Copy the complete tunnel token.'
unset BASH_REMATCH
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
tunnel=''
trap 'kill "$api" $viewer $tunnel 2>/dev/null || true' EXIT
trap 'exit 0' TERM INT
TUNNEL_TOKEN="$TUNNEL_TOKEN" cloudflared tunnel --no-autoupdate --metrics 127.0.0.1:0 run &
tunnel=$!
unset TUNNEL_TOKEN
if [[ ${FABRIC_ENABLED:-0} == 1 ]];then
 node /opt/darkmc/viewer.mjs &
 viewer=$!
fi
while kill -0 "$api" 2>/dev/null;do
 if ! kill -0 "$tunnel" 2>/dev/null; then
  echo 'Cloudflare Tunnel exited. Check token and outbound connectivity.'
  exit 1
 fi
 if read -rt 1 line;then
  case "$line" in
   stop) exit 0;;
   rotate) rm -f .private/bearer; echo 'Restart for a new key'; exit 0;;
  esac
 else sleep 1;fi
done
wait "$api"
