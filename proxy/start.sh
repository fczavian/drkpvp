#!/bin/bash
set -eu
cd "$(dirname "$0")"
python3 ../release_check.py
test -s forwarding.secret
test -s plugins/veloauth-1.6.5.jar
test -s plugins/veloauth/config.yml
grep -q 'allow-cracked-on-premium-nicks: false' plugins/veloauth/config.yml
grep -q 'check-enabled: true' plugins/veloauth/config.yml
exec "${JAVA25_HOME:?Set JAVA25_HOME to a Java 25 installation}/bin/java" -Xmx512M -jar velocity.jar
