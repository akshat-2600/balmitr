#!/bin/bash
set -euo pipefail
umask 077
cd /opt/balmitr/deploy
mountpoint -q /srv/balmitr-backups || { echo 'Backup mount unavailable' >&2; exit 1; }
db=$(docker compose --env-file /etc/balmitr/stage.env ps -q db)
test -n "$db"
file="/srv/balmitr-backups/stage-$(date -u +%Y%m%dT%H%M%SZ).sql"
python3 ../backend/maintenance/mysql_snapshot.py backup "$file" --container "$db"
python3 ../backend/maintenance/mysql_snapshot.py restore-drill "$file" --image mysql:8.4
