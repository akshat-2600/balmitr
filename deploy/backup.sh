#!/bin/bash
set -euo pipefail
umask 077
cd /opt/balmitr/deploy
if [[ ${BALMITR_SMALL_SNAPSHOT:-0} == 1 ]]; then
    # Opt in only after confirming EBS encryption. Keep the standard mount guard below.
    root=/var/lib/balmitr-snapshots
    test -d "$root"
    available=$(df -Pk "$root" | awk 'NR==2 {print $4}')
    if (( available < 2359296 )); then
        echo "Less than 2.25 GiB free. Archive snapshots off host and check disk usage." >&2
        exit 1
    fi
    db=$(docker compose --env-file /etc/balmitr/stage.env -f compose.yaml -f compose.small.yaml ps -q db)
    test -n "$db"
    stamp=$(date -u +%Y%m%dT%H%M%SZ)
    pending=$(mktemp -d "$root/.pending.XXXXXXXX")
    trap 'rm -f -- "$pending/stage.sql" "$pending/stage.sha256"; rmdir -- "$pending" 2>/dev/null || true' EXIT
    python3 ../backend/maintenance/mysql_snapshot.py backup "$pending/stage.sql" --container "$db"
    mv -T "$pending" "$root/$stamp"
    trap - EXIT
    echo "Snapshot ready: $stamp"
    exit 0
fi
mountpoint -q /srv/balmitr-backups || { echo 'Backup mount unavailable' >&2; exit 1; }
db=$(docker compose --env-file /etc/balmitr/stage.env ps -q db)
test -n "$db"
file="/srv/balmitr-backups/stage-$(date -u +%Y%m%dT%H%M%SZ).sql"
python3 ../backend/maintenance/mysql_snapshot.py backup "$file" --container "$db"
python3 ../backend/maintenance/mysql_snapshot.py restore-drill "$file" --image mysql:8.4
