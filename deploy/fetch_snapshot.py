"""Pull one trusted EC2 snapshot over SSH without PowerShell text conversion."""
import argparse
import hashlib
from pathlib import Path
import re
import subprocess
import tempfile


def fetch(ssh, stamp, output):
    if not re.fullmatch(r"[0-9]{8}T[0-9]{6}Z", stamp):
        raise ValueError("Expected a UTC snapshot timestamp such as 20270131T021500Z")
    output = output.resolve(strict=True)
    if not output.is_dir() or output.is_relative_to(Path(__file__).resolve().parents[1]):
        raise ValueError("Choose an existing protected directory outside the repository")
    final = output / stamp
    if final.exists():
        raise FileExistsError(final)
    base = "/var/lib/balmitr-snapshots/" + stamp + "/stage"
    with tempfile.TemporaryDirectory(dir=output) as temporary:
        folder = Path(temporary) / stamp
        folder.mkdir(mode=0o700)
        for suffix in (".sha256", ".sql"):
            with (folder / ("stage" + suffix)).open("xb") as stream:
                subprocess.run([*ssh, "sudo", "-n", "cat", base + suffix], stdout=stream, check=True)
        expected = (folder / "stage.sha256").read_text(encoding="ascii").strip()
        with (folder / "stage.sql").open("rb") as stream:
            if not stream.read(1):
                raise ValueError("Empty SQL file")
            stream.seek(0)
            if hashlib.file_digest(stream, "sha256").hexdigest() != expected:
                raise ValueError("Snapshot checksum mismatch")
        folder.rename(final)
    return final / "stage.sql"


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("stamp")
    parser.add_argument("folder", type=Path)
    parser.add_argument("--key", type=Path, required=True)
    parser.add_argument("--host", required=True)
    args = parser.parse_args()
    if not re.fullmatch(r"[a-zA-Z0-9][a-zA-Z0-9.-]*", args.host):
        parser.error("Supply the verified EC2 hostname or IP")
    command = ["ssh", "-T", "-o", "StrictHostKeyChecking=yes", "-i", str(args.key), "ubuntu@" + args.host]
    print(fetch(command, args.stamp, args.folder))
