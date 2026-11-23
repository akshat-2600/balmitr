import pytest

from balmitr_ml.config import (classify_baz, classify_haz, classify_waz, classify_whz,
                               is_implausible, load_thresholds, measurement_config)


def test_thresholds_load():
    t = load_thresholds()
    assert t["waz"]["underweight"] == -2 and t["waz"]["severe"] == -3
    assert measurement_config()["lying_standing_switch_days"] == 731


@pytest.mark.parametrize("z,expected", [
    (0, "normal"), (-1.99, "normal"), (-2.0, "normal"), (-2.01, "moderately_underweight"),
    (-3.0, "moderately_underweight"), (-3.01, "severely_underweight"), (2.5, "normal"),
])
def test_classify_waz(z, expected):
    assert classify_waz(z) == expected


@pytest.mark.parametrize("z,expected", [
    (0, "normal"), (-2.0, "normal"), (-2.01, "stunted"), (-3.0, "stunted"), (-3.01, "severely_stunted"),
])
def test_classify_haz(z, expected):
    assert classify_haz(z) == expected


@pytest.mark.parametrize("z,oedema,expected", [
    (0, False, "normal"), (-2.0, False, "normal"), (-2.01, False, "MAM"), (-3.0, False, "MAM"),
    (-3.01, False, "SAM"), (2.0, False, "normal"), (2.01, False, "overweight"),
    (3.0, False, "overweight"), (3.01, False, "obese"),
    (0, True, "SAM"), (None, True, "SAM"), (None, False, None),
])
def test_classify_whz(z, oedema, expected):
    assert classify_whz(z, oedema) == expected


def test_baz_is_info_only():
    assert classify_baz(-4) == "info"


@pytest.mark.parametrize("ind,z,expected", [
    ("waz", -6.0, False), ("waz", -6.01, True), ("waz", 5.0, False), ("waz", 5.01, True),
    ("haz", -6.01, True), ("haz", 6.0, False), ("whz", 5.01, True), ("whz", -5.0, False),
    ("baz", -5.01, True), ("baz", 5.0, False),
])
def test_implausible_limits(ind, z, expected):
    assert is_implausible(ind, z) is expected
