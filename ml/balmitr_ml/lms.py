"""WHO LMS z-score math.

Formula (WHO Child Growth Standards, Methods and Development):
    z = ((x / M) ** L - 1) / (L * S)      if L != 0
    z = ln(x / M) / S                      if L == 0

For weight-based indicators (weight-for-age, weight-for-length/height,
BMI-for-age) WHO adjusts z-scores beyond +-3 (adjust_tails=True).
Height/length-for-age is NOT adjusted (adjust_tails=False).

TODO (Week 4): confirm this against the WHO book and the WHO Anthro software.
"""
import math


def _check(x, L, M, S):
    if x is None or x <= 0:
        raise ValueError("value must be greater than 0")
    if M <= 0 or S <= 0:
        raise ValueError("M and S must be greater than 0")


def raw_z(x, L, M, S):
    """z-score without the beyond +-3 adjustment."""
    _check(x, L, M, S)
    if L == 0:
        return math.log(x / M) / S
    return ((x / M) ** L - 1) / (L * S)


def value_at_sd(k, L, M, S):
    """The measurement that sits exactly k SD from the median."""
    if L == 0:
        return M * math.exp(k * S)
    base = 1 + k * L * S
    if base <= 0:
        raise ValueError("invalid LMS values for this SD")
    return M * base ** (1 / L)


def lms_zscore(x, L, M, S, adjust_tails=False):
    """z-score for measurement x using LMS values.

    adjust_tails: set True for weight-for-age, weight-for-length/height and
    BMI-for-age. Set False for length/height-for-age.
    """
    z = raw_z(x, L, M, S)
    if not adjust_tails or -3 <= z <= 3:
        return z
    sd2 = value_at_sd(2, L, M, S)
    sd3 = value_at_sd(3, L, M, S)
    sd2n = value_at_sd(-2, L, M, S)
    sd3n = value_at_sd(-3, L, M, S)
    if z > 3:
        return 3 + (x - sd3) / (sd3 - sd2)
    return -3 + (x - sd3n) / (sd2n - sd3n)
