#!/bin/bash
set -eu
cd server
log=$1
( for i in {1..210}; do if grep -q 'Done (' "$log"; then break; fi; sleep 1; done
sleep 8
if [ ! -f plugins/LuckPerms/dark-groups-installed ]; then cat ../permissions.txt; fi
sleep 5
echo "lp listgroups"
echo plugins
echo 'darkcheck'
sleep 32
echo 'tps'
echo stop ) | java -XX:ActiveProcessorCount=4 -Xmx4G -jar server.jar nogui >"$log" 2>&1
