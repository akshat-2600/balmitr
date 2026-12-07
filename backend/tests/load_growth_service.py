"""Synthetic, in-process growth-adapter load probe; does not contact a database."""
from concurrent.futures import ThreadPoolExecutor
from datetime import date
from decimal import Decimal
from time import perf_counter
from types import SimpleNamespace

from children.growth_service import assess_measurement


def run_one(_):
    child = SimpleNamespace(sex="F", date_of_birth=date(2024, 1, 1))
    measurement = SimpleNamespace(child=child, measurement_date=date(2025, 1, 1),
                                  weight_kg=Decimal("9.00"), length_height_cm=Decimal("75.00"),
                                  position="lying", oedema=False, muac_mm=None)
    started = perf_counter()
    result = assess_measurement(measurement)
    if not result.get("ok"):
        raise RuntimeError("Growth adapter returned an error")
    return (perf_counter() - started) * 1000


def main():
    count = 400
    start = perf_counter()
    with ThreadPoolExecutor(max_workers=4) as executor:
        times = sorted(executor.map(run_one, range(count)))
    elapsed = perf_counter() - start
    print(f"Calls: {count}; workers: 4; elapsed: {elapsed:.3f}s")
    print(f"Latency ms: p50={times[count // 2]:.3f}; p95={times[int(count * 0.95) - 1]:.3f}")
    print("Synthetic in-process probe only; not an HTTP, database or production capacity test.")


if __name__ == "__main__":
    main()
