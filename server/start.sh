#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
grep -Fxq 'server-ip=127.0.0.1' server.properties
grep -Fxq 'server-port=25567' server.properties
grep -Fq 'enabled: true' <(grep -A1 '^  velocity:' config/paper-global.yml)
test -s ../proxy/forwarding.secret
grep -Fqf ../proxy/forwarding.secret config/paper-global.yml
test -s plugins/DarkCore.jar
test -s plugins/CombatCore-1.0.0.jar
exec "${JAVA21_HOME:+$JAVA21_HOME/bin/}java" -XX:ActiveProcessorCount=4 -Xms1G -Xmx5G -jar paper-1.21.11-133.jar --nogui
