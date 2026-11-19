from datetime import date, datetime

import pytest

from balmitr_ml.age import age_in_days, age_in_months, to_date


def test_birth_day_is_day_zero():
    assert age_in_days("2024-03-10", "2024-03-10") == 0


def test_next_day_is_day_one():
    assert age_in_days("2024-03-10", "2024-03-11") == 1


def test_one_year_normal_and_leap():
    assert age_in_days("2023-03-10", "2024-03-10") == 366  # spans 29 Feb 2024
    assert age_in_days("2024-03-10", "2025-03-10") == 365


def test_born_on_leap_day():
    assert age_in_days("2024-02-29", "2025-02-28") == 365
    assert age_in_days("2024-02-29", "2025-03-01") == 366


def test_accepts_date_and_datetime_objects():
    assert age_in_days(date(2024, 1, 1), datetime(2024, 1, 31, 10, 30)) == 30


def test_before_birth_raises():
    with pytest.raises(ValueError):
        age_in_days("2024-03-10", "2024-03-09")


@pytest.mark.parametrize("bad", ["10-03-2024", "2024/03/10", "abc", "", None, 20240310])
def test_bad_dates_raise(bad):
    with pytest.raises(ValueError):
        to_date(bad)


def test_age_in_months():
    assert age_in_months(0) == 0
    assert age_in_months(365.25) == pytest.approx(12.0)
