"""Tests for the LMS math.

These use made-up LMS numbers ONLY to test the formula. They are not WHO values.
Real checks against WHO tables and the WHO software come in Week 4.
"""
import math

import pytest

from balmitr_ml.lms import lms_zscore, raw_z, value_at_sd

LMS_SETS = [
    (1.0, 10.0, 0.1),
    (-0.5, 12.0, 0.12),
    (0.0, 9.0, 0.08),
    (-1.2, 14.0, 0.09),
]


@pytest.mark.parametrize("L,M,S", LMS_SETS)
def test_median_is_zero(L, M, S):
    assert lms_zscore(M, L, M, S) == pytest.approx(0.0, abs=1e-12)


@pytest.mark.parametrize("L,M,S", LMS_SETS)
@pytest.mark.parametrize("k", [-3, -2, -1, 1, 2, 3])
def test_value_at_k_sd_gives_k(L, M, S, k):
    x = value_at_sd(k, L, M, S)
    assert raw_z(x, L, M, S) == pytest.approx(k, abs=1e-9)


def test_l_zero_uses_log():
    M, S = 9.0, 0.08
    x = M * math.exp(0.08 * 1.5)
    assert lms_zscore(x, 0.0, M, S) == pytest.approx(1.5)


@pytest.mark.parametrize("L,M,S", LMS_SETS)
def test_tail_adjustment_positive(L, M, S):
    sd3 = value_at_sd(3, L, M, S)
    sd2 = value_at_sd(2, L, M, S)
    step = sd3 - sd2
    assert lms_zscore(sd3 + step, L, M, S, adjust_tails=True) == pytest.approx(4.0)
    assert lms_zscore(sd3 + 2 * step, L, M, S, adjust_tails=True) == pytest.approx(5.0)


@pytest.mark.parametrize("L,M,S", LMS_SETS)
def test_tail_adjustment_negative(L, M, S):
    sd3n = value_at_sd(-3, L, M, S)
    sd2n = value_at_sd(-2, L, M, S)
    step = sd2n - sd3n
    assert lms_zscore(sd3n - step, L, M, S, adjust_tails=True) == pytest.approx(-4.0)


def test_no_adjustment_inside_3sd():
    L, M, S = -0.5, 12.0, 0.12
    x = value_at_sd(2.5, L, M, S)
    assert lms_zscore(x, L, M, S, adjust_tails=True) == pytest.approx(
        lms_zscore(x, L, M, S, adjust_tails=False)
    )


def test_height_for_age_is_not_adjusted():
    L, M, S = -0.5, 12.0, 0.12
    x = value_at_sd(3, L, M, S) * 1.2
    assert lms_zscore(x, L, M, S, adjust_tails=False) == raw_z(x, L, M, S)


@pytest.mark.parametrize("x", [0, -1, None])
def test_bad_value_raises(x):
    with pytest.raises(ValueError):
        lms_zscore(x, 1.0, 10.0, 0.1)


def test_bad_m_or_s_raises():
    with pytest.raises(ValueError):
        lms_zscore(10, 1.0, 0.0, 0.1)
    with pytest.raises(ValueError):
        lms_zscore(10, 1.0, 10.0, 0.0)
