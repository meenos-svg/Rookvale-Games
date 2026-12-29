#!/bin/bash
# Prepares an Ubuntu 24.04 machine for Rookvale's open world. Run as root; may be run again, it changes only what is missing.
# Installs Node (from nodejs.org, checked) and Caddy (from Caddy's own package source), adds 1 GB of swap, a user without rights that runs the game,
# a firewall that lets in only the console (22) and the web (80, 443), and a timer that fetches new versions. It touches nothing else on the machine.
set -euo pipefail
PAGE=https://meenos-svg.github.io/Rookvale-Games/worlds NODE=v22.24.0 SUM=d97f6cf3dcda8aac8401ffc168b0e6b6debb387a10816752e40e4bc88de33fa2
[ "$(id -u)" = 0 ] || { echo 'run this as root'; exit 1; }
[ "$(uname -m)" = x86_64 ] || { echo 'this needs an x86_64 machine'; exit 1; }
say() { echo "== $*"; }
IP=${IP:-$(curl -fsS -m 5 http://169.254.169.254/metadata/v1/interfaces/public/0/ipv4/address)}
[[ $IP =~ ^[0-9]+(\.[0-9]+){3}$ ]] || { echo 'no public address found'; exit 1; }

say swap
if ! swapon --show | grep -q .; then
  [ -f /swapfile ] || { fallocate -l 1G /swapfile; chmod 600 /swapfile; mkswap /swapfile >/dev/null; }
  swapon /swapfile; grep -q '^/swapfile ' /etc/fstab || echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

say node
if [ ! -x /opt/node/bin/node ] || [ "$(/opt/node/bin/node -v)" != "$NODE" ]; then
  T=$(mktemp -d); curl -fsSL "https://nodejs.org/dist/$NODE/node-$NODE-linux-x64.tar.xz" -o "$T/n.tar.xz"; echo "$SUM  $T/n.tar.xz" | sha256sum -c -
  mkdir "$T/n"; tar -xJf "$T/n.tar.xz" -C "$T/n" --strip-components=1; rm -rf /opt/node; mv "$T/n" /opt/node; chmod 755 /opt/node; rm -rf "$T"
fi

say caddy
if ! command -v caddy >/dev/null; then
  export DEBIAN_FRONTEND=noninteractive NEEDRESTART_MODE=l; apt-get update -q; apt-get install -y -q curl gpg openssl ufw debian-keyring debian-archive-keyring apt-transport-https
  curl -fsSL https://dl.cloudsmith.io/public/caddy/stable/gpg.key | gpg --dearmor --yes -o /usr/share/keyrings/caddy-stable-archive-keyring.gpg
  curl -fsSL https://dl.cloudsmith.io/public/caddy/stable/debian.deb.txt > /etc/apt/sources.list.d/caddy-stable.list
  chmod o+r /usr/share/keyrings/caddy-stable-archive-keyring.gpg /etc/apt/sources.list.d/caddy-stable.list; apt-get update -q; apt-get install -y -q caddy
fi

say 'user and keys'
id rookworlds >/dev/null 2>&1 || useradd --system --home-dir /var/lib/rookworlds --shell /usr/sbin/nologin rookworlds
install -d -m 755 /opt/rookworlds /etc/rookworlds /srv/rookworlds; install -d -m 700 -o rookworlds -g rookworlds /var/lib/rookworlds
# the program is published locked, and only this key opens it. It never leaves this machine; what locks is public
if [ ! -f /etc/rookworlds/key.pem ]; then (umask 077; openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:P-256 -nodes -days 7300 -subj /CN=rookworlds -keyout /etc/rookworlds/key.pem -out /etc/rookworlds/cert.pem 2>/dev/null); fi
install -m 644 /etc/rookworlds/cert.pem /srv/rookworlds/lock.pem
# INVITE=word: only who has this word can make an account. Empty: everybody can
[ -f /etc/rookworlds/env ] || (umask 077; echo "INVITE=${INVITE:-}" > /etc/rookworlds/env)

say services
curl -fsSL "$PAGE/update.sh" -o /usr/local/sbin/rook-update.new; bash -n /usr/local/sbin/rook-update.new; chmod 755 /usr/local/sbin/rook-update.new; mv /usr/local/sbin/rook-update.new /usr/local/sbin/rook-update
cat > /etc/systemd/system/rookworlds.service <<'U'
[Unit]
Description=Rookvale open world
After=network.target
ConditionPathExists=/opt/rookworlds/current
[Service]
User=rookworlds
WorkingDirectory=/opt/rookworlds/current/server
Environment=DATA=/var/lib/rookworlds GAME=/opt/rookworlds/current/city MALLOC_ARENA_MAX=2 NODE_NO_WARNINGS=1
EnvironmentFile=/etc/rookworlds/env
ExecStart=/opt/node/bin/node server.js
Restart=always
RestartSec=3
TimeoutStopSec=15
MemoryMax=850M
UMask=0077
NoNewPrivileges=yes
ProtectSystem=strict
ProtectHome=yes
ReadWritePaths=/var/lib/rookworlds
PrivateTmp=yes
PrivateDevices=yes
ProtectKernelTunables=yes
ProtectControlGroups=yes
CapabilityBoundingSet=
RestrictAddressFamilies=AF_INET AF_INET6 AF_UNIX
[Install]
WantedBy=multi-user.target
U
cat > /etc/systemd/system/rook-update.service <<'U'
[Unit]
Description=Fetch a new version of the Rookvale open world
After=network-online.target
Wants=network-online.target
[Service]
Type=oneshot
ExecStart=/usr/local/sbin/rook-update
U
cat > /etc/systemd/system/rook-update.timer <<'U'
[Unit]
Description=Look for a new version of the Rookvale open world
[Timer]
OnBootSec=2min
OnUnitActiveSec=10min
[Install]
WantedBy=timers.target
U
cat > /etc/caddy/Caddyfile <<U
{
	servers {
		timeouts {
			read_header 10s
		}
	}
}
https://$IP {
	tls {
		issuer acme {
			profile shortlived
		}
	}
	handle /lock.pem {
		root * /srv/rookworlds
		header Content-Type text/plain
		file_server
	}
	handle {
		reverse_proxy 127.0.0.1:8787 {
			header_up X-Forwarded-For {remote_host}
		}
	}
}
U
caddy validate --config /etc/caddy/Caddyfile --adapter caddyfile >/dev/null 2>&1 || { echo 'the Caddyfile is not right'; exit 1; }
systemctl daemon-reload; systemctl enable -q rookworlds.service rook-update.timer; systemctl restart caddy

say firewall
ufw allow 22/tcp >/dev/null; ufw allow 80/tcp >/dev/null; ufw allow 443/tcp >/dev/null; ufw --force enable >/dev/null

say 'first version'
/usr/local/sbin/rook-update || echo 'no version to fetch yet'
systemctl start rook-update.timer
say "ready: https://$IP"; free -m | head -3
