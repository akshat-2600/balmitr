# Release and recovery runbook

## 1. Validate the candidate

Use Windows PowerShell from the repository root. Keep Docker Desktop running. Run each step separately and stop on any failure. Use a new external destination each time.

```powershell
.\qa\week15\backend.ps1
.\qa\week16\export.ps1 -Destination "E:\Balmitr\exports\candidate-01"
Set-Location ml
.\.venv\Scripts\python.exe -m pytest -q -rs
Set-Location ..\android
.\gradlew.bat assembleDevDebug assembleDevDebugAndroidTest lintDevDebug testDevDebugUnitTest -PbalmitrUsbBackend=true
.\gradlew.bat connectedDevDebugAndroidTest -PbalmitrUsbBackend=true
Set-Location ..
```

Check the exported 67 operations against the contract, render erd.mmd locally and compare the dictionary with migrations. In Postman use an isolated local test server. Set baseUrl, language, month and relevant IDs as local variables. Keep access_token private. Try users/me/ without credentials and then with a valid synthetic session. Expect 401 then 200. For writes, populate request_json using the operation schema and test fixtures. Review each operation separately. The collection includes destructive requests.

For an isolated development database with DEBUG and growth enabled, preview `python manage.py seed_integration`. Add `--apply` only on that disposable database. Expect one synthetic centre, two inactive accounts and four children. Use an approved test account and the app to enter synthetic visits on EC2. Keep debug disabled there.

## 2. Assemble from the reviewed main commit

Review the feature PR into develop. After green checks, merge develop into main through a PR. Keep the Week 15 working tree intact. In a separate clean checkout run the final regression suite again. Keep environments and evidence outside the checkout or in ignored paths.

```powershell
git fetch origin
git worktree add --detach E:\Balmitr\final-v1 origin/main
Set-Location E:\Balmitr\final-v1
git status --short --branch
git rev-parse HEAD
```

Provide the matching Firebase configuration privately under android/app/src/staging/google-services.json. Follow android/README.md for the SDK, dev client and signing environment. Use the original signing key. Compare with the trusted Week 14 certificate fingerprint. Never paste private values into the report. Set $ApkSignerPath to the full path of apksigner.bat.

```powershell
$ApkSignerPath = Read-Host "Full path to apksigner.bat"
$cert = Read-Host "Trusted release certificate SHA-256"
$out = 'E:\Balmitr\exports\v1-final'
.\qa\week16\release.ps1 -Destination $out -ApkSigner $ApkSignerPath -CertificateSha256 $cert
Get-Content "$out\release.txt"
Get-Content "$out\SHA256SUMS"
adb -d install -r "$out\BalMitr-1.0.0.apk"
```

Stop on any discrepancy. Preserve the R8 mapping privately. Review the server archive inventory before transport. Transfer only server-<commit>.tar.gz by SCP to the trusted Ubuntu host. Check the fingerprint on any host change. Compare its SHA-256 against the locally held manifest before extraction.

## 3. Upgrade the existing small EC2 instance

The college instance uses balmitr.duckdns.org, Nginx, a 1 GiB host with swap, and the balmitr-stage Compose project. Confirm DNS matches the current instance, free disk and memory, container health, valid TLS and the encrypted snapshot location. Keep the running deployment at /opt/balmitr for its installed systemd jobs. This upgrade assumes unchanged deploy files and the same project, credentials and database volume. If those files differ, stop for review.

```bash
read -r -p 'Full reviewed Git commit: ' revision
read -r -p 'Trusted archive SHA-256: ' digest
archive="$HOME/server-$revision.tar.gz"
candidate="/opt/balmitr-releases/$revision"
prepare_candidate() {
    [[ "$revision" =~ ^[0-9a-f]{40}$ && "$digest" =~ ^[0-9a-fA-F]{64}$ ]] || return 1
    printf '%s  %s\n' "$digest" "$archive" | sha256sum -c - || return 1
    sudo mkdir -p /opt/balmitr-releases || return 1
    sudo mkdir "$candidate" || return 1
    sudo tar --no-same-owner -xzf "$archive" -C "$candidate" || return 1
    sudo diff -qr /opt/balmitr/deploy "$candidate/deploy" --exclude=__pycache__
}
prepare_candidate
```

Review the comparison. Record the old image tag and image ID before proceeding. Use the existing Compose files to run services so the database bind path remains stable. Build only the new image from the verified archive.

```bash
cd /opt/balmitr/deploy
stage() { sudo docker compose --env-file /etc/balmitr/stage.env -f compose.yaml -f compose.small.yaml "$@"; }
stage ps
stage images
sudo grep '^RELEASE_TAG=' /etc/balmitr/stage.env
sudo docker build --build-context growth="$candidate/ml" -f "$candidate/backend/Dockerfile.growth" -t "balmitr-stage:$revision" "$candidate/backend"
```

Pause writes and scheduled reminders during maintenance. Record the timers previously enabled. Check counts, take a snapshot and confirm the service succeeded.

```bash
stage exec -T web python manage.py shell -c 'from children.models import Child, Measurement; from django.db.migrations.recorder import MigrationRecorder; print(Child.objects.count(), Measurement.objects.count(), MigrationRecorder.Migration.objects.count())'
stage stop web reports
sudo systemctl start balmitr-backup.service
sudo journalctl -u balmitr-backup.service -n 12 --no-pager
```

From a trusted workstation use the timestamp in the log. Keep an existing encrypted directory, verified SSH host and key outside Git. Run from the original checkout with the ML environment installed.

```powershell
$stamp = Read-Host "Snapshot stamp"
$protected = Read-Host "Existing encrypted folder"
$key = Read-Host "Private key file path"
$server = Read-Host "Trusted EC2 hostname or IP"
.\ml\.venv\Scripts\python.exe deploy\fetch_snapshot.py $stamp "$protected" --key "$key" --host $server
.\ml\.venv\Scripts\python.exe backend\maintenance\mysql_snapshot.py restore-drill "$protected\$stamp\stage.sql" --image mysql:8.4
```

Require matching counts and successful table checks. On failure restart the existing services with `stage start web reports` and investigate. After verification, use `sudoedit /etc/balmitr/stage.env` to change only RELEASE_TAG to the full reviewed revision. Keep the original value for rollback.

```bash
stage config -q
stage run --rm --no-deps web python manage.py check --deploy
stage run --rm --no-deps migrate
```

Review all warnings and the plan. Week 16 documentation and UI changes require no new tables. Stop on unexpected operations. For previously reviewed and rehearsed migrations only, use `stage run --rm --no-deps migrate python manage.py migrate --noinput`.

```bash
stage run --rm --no-deps web python manage.py migrate --check
stage run --rm --no-deps web python manage.py audit_integration
stage up -d --no-build --no-deps web reports
stage ps
stage images
stage exec -T web python -c 'from balmitr_ml import __version__; print(__version__)'
sudo nginx -t
curl -i https://balmitr.duckdns.org/api/v1/users/me/
```

Expect the reviewed image for both services, ML 0.6.0, a trusted HTTPS connection and anonymous 401 with authentication_required. Resume previously active timers and verify their next runs. Use the two-tester matrix in README.md. Record the archive path for future builds. The older /opt/balmitr source must never be rebuilt under the new tag.

## 4. Recovery and acceptance

On failure, pause writes. For an unchanged schema restore the previous RELEASE_TAG and run `stage up -d --no-build --no-deps web reports`. Check service IDs, counts, login and sync. If migrations changed compatibility, keep the service isolated and rehearse recovery to a separate volume from the verified snapshot. Reconcile writes before switching. Preserve the original volume and snapshot. Never run down -v on the shared deployment.

After acceptance, compare the manifest commit to freshly fetched origin/main. Confirm no existing tag locally or remotely and ensure both testers used that build. The maintainer can then publish one repository tag for Android and the server.

```powershell
git fetch origin --tags
git rev-parse origin/main
git tag --list v1.0.0
git ls-remote --tags origin refs/tags/v1.0.0
```

Only if both tag checks return no matches and the revision agrees, from the clean release worktree run the following individually.

```powershell
git tag -a v1.0.0 HEAD -m "BalMitr 1.0.0 synthetic college release"
git rev-parse 'v1.0.0^{commit}'
git push origin refs/tags/v1.0.0
```

Verify the remote peeled commit equals release.txt. Deliver the APK and approved documentation and media with their hashes. Keep SQL, private keys, Firebase files, raw logs and restricted research data out of the submission.
