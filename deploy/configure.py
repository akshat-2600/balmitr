"""Prepare a new external staging configuration without printing secret material."""
import argparse
import os
from pathlib import Path
import re
import secrets

parser = argparse.ArgumentParser()
parser.add_argument("hostname")
parser.add_argument("firebase_project")
parser.add_argument("release", help="Git revision used as an image tag")
args = parser.parse_args()
if len(args.hostname) > 253 or not re.fullmatch(r"(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}", args.hostname):
    parser.error("Invalid DNS hostname")
if not re.fullmatch(r"[a-z][a-z0-9-]{4,28}[a-z0-9]", args.firebase_project):
    parser.error("Invalid Firebase project ID")
if not re.fullmatch("[a-f0-9]{7,40}", args.release):
    parser.error("Use a Git revision")
os.umask(0o077)
folder = Path("/etc/balmitr")
folder.mkdir(mode=0o700, exist_ok=True)
with (folder / "stage.env").open("x", encoding="ascii") as stream:
    print("STAGE_HOST=" + args.hostname, file=stream)
    print("FIREBASE_PROJECT_ID=" + args.firebase_project, file=stream)
    print("FIREBASE_CREDENTIALS_PATH=/etc/balmitr/firebase-admin.json", file=stream)
    print("RELEASE_TAG=" + args.release, file=stream)
    for name in ("DJANGO_SECRET_KEY", "BALMITR_JWT_KEY", "ROOT_PASSWORD", "BACKUP_PASSWORD",
                 "APP_PASSWORD", "DDL_PASSWORD"):
        print(name + "=" + secrets.token_hex(32), file=stream)
