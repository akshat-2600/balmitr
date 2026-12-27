"""Read raw Django logs on stdin. Emit only counters and latency aggregates."""
import json
import re
import sys

EVENT = re.compile(
    r"risk (?:method=[\w.-]+ version=[\w.-]+ experimental_version=[\w.-]+ "
    r"shadow=(off|cached|agree|disagree|unavailable) package=[\w.-]+|unavailable error=[\w.]+) "
    r"ms=(\d{1,10}(?:\.\d{1,6})?)$"
)


def summary(lines):
    counts = dict(predictions=0, cached=0, failures=0, shadow_disagree=0, shadow_unavailable=0)
    total = peak = 0.0
    for line in lines:
        match = EVENT.search(line.rstrip())
        if not match:
            continue
        shadow, elapsed = match.groups()
        if not shadow:
            counts["failures"] += 1
            continue
        if shadow == "cached":
            counts["cached"] += 1
            continue
        counts["predictions"] += 1
        total += float(elapsed)
        peak = max(peak, float(elapsed))
        if shadow in {"disagree", "unavailable"}:
            counts["shadow_" + shadow] += 1
    n = counts["predictions"]
    return dict(counts, mean_ms=round(total / n, 2) if n else None, max_ms=peak if n else None)


if __name__ == "__main__":
    report = summary(sys.stdin)
    print(json.dumps(report))
    if report["failures"] or report["shadow_unavailable"]:
        sys.exit(1)
    if not report["predictions"]:
        sys.exit(2)
