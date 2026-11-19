import pytest

from balmitr_ml.config import classify_waz, is_implausible, load_thresholds


def test_thresholds_load():
    t = load_thresholds()
    assert t["waz"]["underweight"] == -2 and t["waz"]["severe"] == -3


@pytest.mark.parametrize("z,expected", [
    (0, "normal"),
    (-1.99, "normal"),
    (-2.0, "normal"),                       # exactly -2 is normal
    (-2.01, "moderately_underweight"),
    (-3.0, "moderately_underweight"),       # exactly -3 is still moderate
    (-3.01, "severely_underweight"),
    (-5, "severely_underweight"),
    (2.5, "normal"),                        # high weight is not "underweight"
])
def test_classify_waz(z, expected):
    assert classify_waz(z) == expected


@pytest.mark.parametrize("z,expected", [
    (-6.0, False), (-6.01, True), (5.0, False), (5.01, True), (0, False),
])
def test_waz_implausible_limits(z, expected):
    assert is_implausible("waz", z) is expected
