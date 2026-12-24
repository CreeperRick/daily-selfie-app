#!/bin/sh
# Run as: sudo sh install-service.sh
set -e
DIR=$(cd "$(dirname "$0")" && pwd)
RUN_AS=${SUDO_USER:?run this with sudo from your normal user}
[ -x "$DIR/.venv/bin/uvicorn" ] || { echo "Create .venv first (see README)"; exit 1; }
cat > /etc/systemd/system/daily.service <<UNIT
[Unit]
Description=Daily selfie server
Wants=network-online.target
After=network-online.target tailscaled.service
StartLimitIntervalSec=0

[Service]
User=$RUN_AS
WorkingDirectory=$DIR
ExecStart=/bin/sh -c 'ip=\$\$(tailscale ip -4) && exec .venv/bin/uvicorn server:app --host "\$\$ip" --port 8000'
Restart=always
RestartSec=5

[Install]
WantedBy=multi-user.target
UNIT
systemctl daemon-reload
systemctl enable tailscaled daily
systemctl restart daily
systemctl --no-pager status daily
