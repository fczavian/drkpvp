#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
[[ $EUID == 0 ]] || { echo 'Run with sudo bash install.sh'; exit 1; }
domain=mcp.fizzystudio.xyz
site=/etc/nginx/conf.d/darkmc.conf
hook=/etc/letsencrypt/renewal-hooks/deploy/darkmc-nginx
for f in "$site" "$hook"; do
  if [[ -e $f || -L $f ]]; then echo "Existing $f found. Review before continuing."; exit 1; fi
done
backup=$(mktemp -d /root/darkmc-nginx.XXXXXXXX)
if [[ -d /etc/nginx ]]; then cp -a /etc/nginx "$backup/"; fi
echo "Nginx backup $backup"
apt-get update
apt-get install -y nginx certbot curl
nginx -t
config=$(nginx -T 2>/dev/null)
if grep -Fq "$domain" <<<"$config"; then echo 'Existing domain config detected. Review nginx -T.'; exit 1; fi
grep -Fq '/etc/nginx/conf.d/*.conf' <<<"$config" || { echo 'Missing conf.d include'; exit 1; }
[[ $(curl --noproxy '*' -sS --max-time 6 -o /dev/null -w '%{http_code}' http://127.0.0.1:25583/mcp) == 401 ]] || { echo 'Check the local Wings allocation and worker first.'; exit 1; }
install -d -m 755 /var/www/darkmc-acme/.well-known/acme-challenge
rollback() {
  if [[ -f $site ]]; then mv "$site" "$backup/failed.conf"; fi
  nginx -t && systemctl reload nginx || true
}
trap rollback ERR
sed '/^# HTTPS/,$d' mcp.conf > "$site"
nginx -t
systemctl enable --now nginx
systemctl reload nginx
certbot certonly --webroot -w /var/www/darkmc-acme --cert-name "$domain" -d "$domain" --keep-until-expiring
install -m 644 mcp.conf "$site"
nginx -t
systemctl reload nginx
curl --noproxy '*' --resolve "$domain:443:127.0.0.1" -sS -D - -o /dev/null "https://$domain/mcp" | grep -i '^www-authenticate: Bearer'
trap - ERR
install -d "$(dirname "$hook")"
printf '%s\n' '#!/bin/sh' '/usr/sbin/nginx -t && systemctl reload nginx' > "$hook"
chmod 755 "$hook"
systemctl enable --now certbot.timer
certbot renew --cert-name "$domain" --dry-run
