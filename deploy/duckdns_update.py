"""Refresh the staging IPv4 record without putting credentials in argv or logs."""
import os
from pathlib import Path
import subprocess
import sys
from urllib.parse import urlencode


def update(token):
    if not token or any(c.isspace() for c in token):
        raise ValueError("Invalid credential")
    query = urlencode({"domains": "balmitr", "token": token, "ip": ""})
    result = subprocess.run(
        ["curl", "-q", "--ipv4", "--silent", "--fail", "--max-time", "20", "--config", "-"],
        input=f'url = "https://www.duckdns.org/update?{query}"\n',
        capture_output=True, text=True, timeout=25,
    )
    return result.returncode == 0 and result.stdout.strip() == "OK"


if __name__ == "__main__":
    try:
        secret = Path(os.environ["CREDENTIALS_DIRECTORY"]) / "duckdns-token"
        success = update(secret.read_text(encoding="ascii").strip())
    except (KeyError, OSError, ValueError, subprocess.TimeoutExpired):
        success = False
    if not success:
        sys.exit("DuckDNS update failed. Check the credential and network.")
    print("DuckDNS accepted the IPv4 update for balmitr.duckdns.org.")
