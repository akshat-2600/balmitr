"""WFA checks against WHO's published birth-to-13-weeks z-score tables.

Weights in the source tables are rounded to 0.1 kg, so the tolerances below
reflect that rounding; these are not WHO Anthro software comparison cases.
"""
from datetime import date, timedelta

import pytest

from balmitr_ml.config import is_implausible
from balmitr_ml.growth import assess_growth
from balmitr_ml.lms import value_at_sd
from balmitr_ml.reference import load_table


# Source: WHO tables, rows for weeks 0, 1, 4 and 13, SD columns -3 to +3.
# https://www.who.int/docs/default-source/child-growth/child-growth-standards/indicators/weight-for-age/wfa-boys-0-13-zscores.pdf
# https://cdn.who.int/media/docs/default-source/child-growth/child-growth-standards/indicators/weight-for-age/wfa-girls-0-13-zscores.pdf
WHO_ROWS = [
    ("M", 0, (2.1, 2.5, 2.9, 3.3, 3.9, 4.4, 5.0)),
    ("M", 7, (2.2, 2.6, 3.0, 3.5, 4.0, 4.6, 5.3)),
    ("M", 28, (2.9, 3.3, 3.8, 4.4, 5.0, 5.7, 6.4)),
    ("M", 91, (4.4, 5.0, 5.7, 6.4, 7.2, 8.0, 9.0)),
    ("F", 0, (2.0, 2.4, 2.8, 3.2, 3.7, 4.2, 4.8)),
    ("F", 7, (2.1, 2.5, 2.9, 3.3, 3.9, 4.4, 5.1)),
    ("F", 28, (2.7, 3.1, 3.6, 4.1, 4.7, 5.4, 6.1)),
    ("F", 91, (4.0, 4.5, 5.1, 5.8, 6.6, 7.5, 8.5)),
]


@pytest.mark.parametrize("sex,days,weights", WHO_ROWS)
@pytest.mark.parametrize("sd", range(-3, 4))
def test_wfa_against_published_who_weights(sex, days, weights, sd):
    weight = weights[sd + 3]
    lms = load_table("who2006", "wfa", sex).get(days)
    assert lms is not None
    # WHO prints weights to one decimal place; allow for rounded LMS values too.
    assert value_at_sd(sd, *lms) == pytest.approx(weight, abs=0.051)

    birth = date(2024, 1, 1)
    result = assess_growth({
        "sex": sex,
        "date_of_birth": birth,
        "measurement_date": birth + timedelta(days=days),
        "weight_kg": weight,
        "length_height_cm": 60.0,
        "position": "lying",
        "oedema": False,
    }, today=date(2025, 1, 1))
    assert result["ok"], result
    assert result["age_days"] == days
    assert result["indicators"]["waz"]["z"] == pytest.approx(sd, abs=0.2)


def test_wfa_implausibility_limits_can_be_overridden():
    thresholds = {"implausible_z": {"waz": [-4, 4]}}
    assert not is_implausible("waz", -4, thresholds)
    assert is_implausible("waz", -4.01, thresholds)
    assert not is_implausible("waz", 4, thresholds)
    assert is_implausible("waz", 4.01, thresholds)
