"""Only invoked for a pinned, trusted research artifact in an experiment image."""
import hashlib
import io
import json
import sys
from pathlib import Path


def main():
    path = Path(sys.argv[1])
    if not path.is_absolute() or path.suffix != ".joblib":
        raise SystemExit(1)
    with path.open("rb") as stream:
        payload = stream.read(64 * 1024 * 1024 + 1)
    if len(payload) > 64 * 1024 * 1024 or hashlib.sha256(payload).hexdigest() != sys.argv[2]:
        raise SystemExit(1)
    import joblib

    pipeline = joblib.load(io.BytesIO(payload))
    print(pipeline.predict([json.load(sys.stdin)])[0])


if __name__ == "__main__":
    main()
