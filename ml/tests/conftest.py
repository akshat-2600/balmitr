"""Shared test setup: a FAKE set of WHO tables (not real WHO values).

Every table uses L=1 so the maths is easy to check by hand:
    z = (value / M - 1) / S
Fake values:
    wfa  (who2006, per day)      M=10,  S=0.10
    lhfa (who2006, per day)      M=80,  S=0.05
    bfa  (who2006, per day)      M=16,  S=0.10
    wfl  (45.0-110.0 cm)         M=10,  S=0.10
    wfh  (65.0-120.0 cm)         M=11,  S=0.10   (different on purpose, to see which table is used)
    who2007 (per month 61-228)   wfa M=20 S=0.10 | hfa M=110 S=0.05 | bfa M=15 S=0.10
"""
from datetime import date

import pytest

from balmitr_ml.growth import assess_growth

TODAY = date(2026, 11, 17)


def _write(path, rows):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text("key,L,M,S\n" + "\n".join(rows) + "\n", encoding="utf-8")


@pytest.fixture
def fake_dir(tmp_path):
    for sex in ("boys", "girls"):
        days = range(0, 1857)
        _write(tmp_path / "who2006" / f"wfa_{sex}.csv", [f"{d},1.0,10.0,0.1" for d in days])
        _write(tmp_path / "who2006" / f"lhfa_{sex}.csv", [f"{d},1.0,80.0,0.05" for d in days])
        _write(tmp_path / "who2006" / f"bfa_{sex}.csv", [f"{d},1.0,16.0,0.1" for d in days])
        _write(tmp_path / "who2006" / f"wfl_{sex}.csv", [f"{i / 10:.1f},1.0,10.0,0.1" for i in range(450, 1101)])
        _write(tmp_path / "who2006" / f"wfh_{sex}.csv", [f"{i / 10:.1f},1.0,11.0,0.1" for i in range(650, 1201)])
        months = range(61, 229)
        _write(tmp_path / "who2007" / f"wfa_{sex}.csv", [f"{m},1.0,20.0,0.1" for m in months if m <= 120])
        _write(tmp_path / "who2007" / f"hfa_{sex}.csv", [f"{m},1.0,110.0,0.05" for m in months])
        _write(tmp_path / "who2007" / f"bfa_{sex}.csv", [f"{m},1.0,15.0,0.1" for m in months])
    return tmp_path


@pytest.fixture
def run(fake_dir):
    """Call assess_growth with a valid 12-month-old girl; override any field."""
    def _run(**override):
        data = {"sex": "F", "date_of_birth": "2025-01-01", "measurement_date": "2026-01-01",
                "weight_kg": 9.0, "length_height_cm": 80.0, "position": "lying", "oedema": False}
        data.update(override)
        return assess_growth(data, data_dir=fake_dir, today=TODAY)
    return _run
