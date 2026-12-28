# BalMitr Week 14 staging runbook

Use a new EC2 instance and synthetic accounts only. These instructions assume Ubuntu 24.04, root shell, a dedicated public DNS name and an encrypted, separately mounted backup volume. Provisioning incurs AWS costs. Keep development Compose and its volumes separate.

## Prepare

For the 1 vCPU, 951 MiB Ubuntu 26.04 test host with 2 GiB swap, replace the stage function below with:

```bash
stage() { docker compose --env-file /etc/balmitr/stage.env -f compose.yaml -f compose.small.yaml "$@"; }
```

Use the same function on every deployment. Build before starting services. Start the database, migrate, then start web and check memory before starting reports. Measure with `docker stats --no-stream`, `free -h` and `vmstat 2 5` during a synthetic sync and PDF job. Check kernel logs for OOM kills. The override reduces database buffers and worker count but gives no memory guarantee. Run restore drills on a separate trusted machine until spare capacity for a second MySQL server is confirmed. Leave the combined backup and restore timer disabled until its mount and resources are available. Keep encrypted off-host backups.

1. Restrict SSH to the operator IP or use SSM. Allow public TCP 80 and 443 only for web traffic. Require IMDSv2. Keep 3306, 8000 and 8014 private. Use encrypted EBS, a restricted instance role, patching and alerting. See [AWS security group guidance](https://docs.aws.amazon.com/AWSEC2/latest/UserGuide/security-group-rules-reference.html).
2. Point DNS at the instance and verify both IPv4 and any IPv6 records. This proxy listens on IPv4 only. Install maintained Docker Engine with Compose v2, Nginx, Certbot, Python 3.11+ and Git. Check out the reviewed revision into /opt/balmitr. Only trusted administrators may write the repository, Docker socket or service units.
3. Use a separate staging Firebase project. Place its service-account JSON outside Git in a private temporary location. The following commands assume an operator shell without inherited development variables. Never print the rendered Compose config or Docker environment.

```bash
set -eu
cd /opt/balmitr/deploy
read -rp 'Staging hostname: ' host
read -rp 'Firebase project ID: ' project
python3 configure.py "$host" "$project" "$(git rev-parse --short=12 HEAD)"
install -o 10001 -g 10001 -m 0400 /root/private/firebase-admin.json /etc/balmitr/firebase-admin.json
stage() { docker compose --env-file /etc/balmitr/stage.env "$@"; }
stage config -q
stage build --pull web
stage up -d --wait db
stage run --rm web python manage.py check --deploy
stage run --rm migrate
```

The configuration generator refuses to overwrite secrets. Keep the protected stage.env and database volume paired. On later releases update only RELEASE_TAG to the new revision after preserving the previous tag. The MySQL bootstrap runs only for a fresh volume. Verify SHOW GRANTS for app, migrator and snapshot before use. App gets CRUD, migrator adds schema changes, snapshot gets SELECT and SHOW VIEW. Keep Docker admin access restricted because container environments include credentials. Rotate credentials in MySQL and the external environment together.

## Migrations and recovery

Rehearse against an isolated restore first on upgrades. Review the plan, migration SQL, lock duration and data backfill. Pause writers and the report worker. Take a verified snapshot before schema changes on an existing installation. MySQL DDL may commit independently. Stop if any check fails. Keep the old image for backward-compatible rollback. For incompatible changes restore a verified dump into a fresh isolated volume, reconcile counts, audit and switch only after operator approval. Never import over the existing database.

```bash
stage run --rm migrate python manage.py migrate --noinput
stage run --rm web python manage.py migrate --check
stage run --rm web python manage.py audit_integration
stage up -d web reports
stage exec -T web python -c 'from balmitr_ml import __version__; from balmitr_ml.risk_history import summarize_risk; print(__version__, summarize_risk([])["model_version"])'
stage exec -T web python manage.py privacy_maintenance --export
```

Run check --deploy on every release. Investigate all findings. HSTS starts at one hour on a dedicated hostname. W021 is expected because preload remains off pending domain-owner review. Do not suppress security checks. Follow the [Django deployment checklist](https://docs.djangoproject.com/en/5.2/howto/deployment/checklist/).

## HTTPS edge

Run on a new host before installing the TLS template. Stop any default Nginx listener for the first standalone challenge. Reconfigure renewal for webroot immediately. The name below must be the validated STAGE_HOST. Keep proxy headers set by Nginx and the Gunicorn port bound to loopback.

```bash
host=$(sed -n 's/^STAGE_HOST=//p' /etc/balmitr/stage.env)
install -d /var/www/acme
systemctl stop nginx
certbot certonly --standalone -d "$host"
sed "s/STAGE_HOST/$host/g" nginx.conf > /etc/nginx/conf.d/balmitr.conf
nginx -t
systemctl enable --now nginx
certbot reconfigure --cert-name "$host" --authenticator webroot --webroot-path /var/www/acme --deploy-hook 'systemctl reload nginx'
certbot renew --dry-run
curl -sS -D - -o /dev/null "https://$host/api/v1/users/me/"
```

Expect 401 with HTTPS, HSTS and private no-store headers. Check HTTP redirects, rejected foreign Host, blocked admin/schema paths, no permissive CORS headers and renewal scheduling. Native clients require no browser CORS allowlist. Confirm credentials work through the staging app before closing the change window.

After registering a synthetic child in the staging app, run `stage exec -T web python manage.py audit_integration --explain`. Review the centre and visit query plans. The development-only seed command is intentionally disabled.

## Staging reminder timer

Use the numeric staging AWW user ID as the systemd instance. Verify the account, device registration and due synthetic task first. Run `stage exec -T web python manage.py send_follow_up_reminders --user-id "$AWW_ID"` without --apply. Confirm the device count. Install the reminder templates in /etc/systemd/system and verify both instantiated units with systemd-analyze verify. Starting the service sends real FCM messages to eligible installations of that account. Check the notification and follow-up route on the phone before enabling the timer. A successful command with zero eligible devices does not verify delivery.

The daily 03:30 UTC timer matches 09:00 India time. Persistent timers can catch up after downtime. Django checks due dates and duplicate claims by UTC date at execution. A missed day is not replayed individually. Check journalctl after restarts. Disable with `sudo systemctl disable --now "balmitr-reminders@${AWW_ID}.timer"` and stop the matching service if a retry is pending. Keep the Windows development task separate from staging.

## Backups and maintenance

### Small EC2 alternative

Only after verifying encrypted root EBS storage, install balmitr-backup-small.conf as /etc/systemd/system/balmitr-backup.service.d/small.conf. This opt-in mode uses the existing backup service and timer, stores completed pairs in root-only /var/lib/balmitr-snapshots/UTC_TIMESTAMP, and skips the on-host restore. It reserves at least 2 GiB by checking for 2.25 GiB before each dump and limiting each file to 256 MiB. Concurrent writes can consume space independently. Monitor free space and failed service runs. No automatic pruning. Stop the timer if storage is low and archive verified copies before an approved retention cleanup.

Pull each required snapshot using deploy/fetch_snapshot.py with the timestamp, an encrypted destination outside Git, --key and --host. The host must already be trusted by SSH. The tool checks transfer integrity and refuses to overwrite a previous download. Verify the downloaded stage.sql on a trusted workstation using backend/maintenance/mysql_snapshot.py restore-drill with --image mysql:8.4. Compare counts with the source taken during a write pause. Copy off host before terminating EC2. Recovery from host loss depends on these independent copies. A database dump does not include deployment secrets.

### Standard mode with a separate volume

Mount an encrypted, root-only volume at /srv/balmitr-backups. Set an approved backup retention policy, capacity alarm and independent encrypted off-host replication before enabling the timer. SQL files contain sensitive data. Checksums detect corruption, so keep the trusted digest separately. Restore only trusted snapshots. The drill uses a disposable server with no network and checks every base table. Compare the three counts to the source taken during a write pause. This is a logical backup of Django tables and excludes triggers, routines and grants.

```bash
install -m 0644 balmitr-backup.service balmitr-backup.timer /etc/systemd/system/
systemctl daemon-reload
systemctl start balmitr-backup.service
journalctl -u balmitr-backup.service -n 25
systemctl enable --now balmitr-backup.timer
systemctl list-timers balmitr-backup.timer
```

Alert on failed units and missing daily snapshots. Keep the tested MySQL 8.4 image cached. The backup uses the existing snapshot tool and a read-only database principal. Review [mysqldump privileges](https://dev.mysql.com/doc/refman/8.4/en/mysqldump.html) when the schema changes.

Preview with `stage exec -T web python manage.py privacy_maintenance --device-days 90`. The value is an example. Only add --apply after approval. This deletes stale device registrations and expired JWT records and clears unredeemed expired access-code digests. The existing report worker purges expired PDFs. No child or consent deletion policy is assumed. --export emits global ever-measured counts for active consenting records only, suppressing either cell below ten. Prevent repeated differencing and review disclosure risk before sharing. This is not a guarantee of anonymity.

For monitoring run `stage logs --since 1h --no-log-prefix web | python3 ../backend/maintenance/risk_monitor.py`. Exit 1 indicates failures or unavailable shadow inference. Exit 2 means no fresh inference. Investigate availability, latency and cache counts using synthetic visits. Never publish raw logs. Check the staging device registration and dry-run reminders before scheduling any real sends.
