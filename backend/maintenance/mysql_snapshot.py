"""Operator-run MySQL 8 backup and isolated restore drill. Never restore over the source."""
import argparse
import hashlib
from pathlib import Path
import re
import subprocess
import uuid


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def backup(container, path):
    if not re.fullmatch(r"[a-zA-Z0-9][a-zA-Z0-9_.-]+", container):
        raise ValueError("Invalid database container")
    checksum = path.with_suffix(".sha256")
    if checksum.exists():
        raise FileExistsError(checksum)
    with path.open("xb") as destination:
        subprocess.run(["docker", "exec", container, "sh", "-ec",
                        'export MYSQL_PWD="$MYSQL_PASSWORD"; exec mysqldump --single-transaction '
                        '--quick --no-tablespaces --skip-lock-tables --set-gtid-purged=OFF --hex-blob '
                        '--skip-triggers --skip-add-drop-table -u "$MYSQL_USER" "$MYSQL_DATABASE"'],
                       stdout=destination, check=True)
    if not path.stat().st_size:
        raise ValueError("Empty backup")
    with checksum.open("x", encoding="ascii") as output:
        output.write(digest(path) + "\n")
    print("Snapshot saved. Verify it with a restore drill.")


def check_tables(client):
    def query(sql):
        result = subprocess.run(client, input=sql.encode("utf-8"), stdout=subprocess.PIPE, check=True)
        return result.stdout.decode("utf-8").splitlines()

    tables = query("SELECT TABLE_NAME FROM information_schema.TABLES "
                   "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_TYPE = 'BASE TABLE' ORDER BY TABLE_NAME;")
    if not tables or any(not re.fullmatch(r"[A-Za-z0-9_]+", name) for name in tables):
        raise RuntimeError("Missing tables or unsupported table names in restored database")
    expected = {"verify_snapshot." + name for name in tables}
    rows = query("CHECK TABLE " + ", ".join(f"`{name}`" for name in tables) + ";")
    for row in rows:
        fields = row.split("\t")
        if len(fields) != 4 or fields[0] not in expected or fields[1:] != ["check", "status", "OK"]:
            raise RuntimeError(f"Unexpected CHECK TABLE result: {row}")
        expected.remove(fields[0])
    if expected:
        raise RuntimeError(f"Missing CHECK TABLE results: {sorted(expected)}")
    return len(tables)


def restore_drill(path, image="mysql:8.0"):
    if digest(path) != path.with_suffix(".sha256").read_text(encoding="ascii").strip():
        raise ValueError("Checksum mismatch")
    # Disposable server, no host mounts, no network and no published ports.
    name = "balmitr-restore-" + uuid.uuid4().hex
    subprocess.run(["docker", "run", "--pull=never", "-d", "--rm", "--network", "none",
                    "--name", name, "-e", "MYSQL_RANDOM_ROOT_PASSWORD=yes",
                    "-e", "MYSQL_DATABASE=verify_snapshot", "-e", "MYSQL_USER=verify",
                    "-e", "MYSQL_PASSWORD=" + uuid.uuid4().hex, image], check=True)
    try:
        cmd = ["docker", "exec", "-i", name, "sh", "-ec"]
        auth = 'export MYSQL_PWD="$MYSQL_PASSWORD"; '
        mysql = 'mysql --local-infile=0 -u verify verify_snapshot'
        subprocess.run(cmd + [auth + 'until ' + mysql + ' -h127.0.0.1 -e "SELECT 1" >/dev/null 2>&1; '
                              'do sleep 1; done'], timeout=150, check=True)
        with path.open("rb") as stream:
            subprocess.run(cmd + [auth + "exec " + mysql], stdin=stream, check=True)
        query = ("SELECT COUNT(*) AS child_count FROM children_child; "
                 "SELECT COUNT(*) AS visits FROM children_measurement; "
                 "SELECT COUNT(*) AS migrations FROM django_migrations;")
        subprocess.run(cmd + [auth + "exec " + mysql + " -e '" + query + "'"], check=True)
        checked = check_tables(cmd + [auth + "exec " + mysql + " --batch --skip-column-names"])
    finally:
        subprocess.run(["docker", "stop", name], check=True)
    print(f"Restore drill passed. Verified {checked} base tables.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("action", choices=["backup", "restore-drill"])
    parser.add_argument("file", type=Path)
    parser.add_argument("--container", default="balmitr-firebase-13b589a6-db-1")
    parser.add_argument("--image", choices=("mysql:8.0", "mysql:8.4"), default="mysql:8.0")
    args = parser.parse_args()
    target = args.file.resolve()
    if target.is_relative_to(Path(__file__).resolve().parents[2]) or target.suffix != ".sql":
        parser.error("Choose a .sql file outside the working tree.")
    if args.action == "backup":
        backup(args.container, target)
    else:
        restore_drill(target, args.image)
