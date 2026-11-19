"""Age calculation. WHO 2006 standards use age in completed days (0 to 1856)."""
from datetime import date, datetime

DAYS_PER_MONTH = 30.4375  # 365.25 / 12


def to_date(value, field="date"):
    """Accept a date, datetime or 'YYYY-MM-DD' string. Raise ValueError otherwise."""
    if isinstance(value, datetime):
        return value.date()
    if isinstance(value, date):
        return value
    if isinstance(value, str):
        try:
            return date.fromisoformat(value.strip())
        except ValueError:
            pass
    raise ValueError(f"{field} must be a date or a YYYY-MM-DD string")


def age_in_days(date_of_birth, measurement_date):
    """Completed days between birth and measurement. Birth day itself is day 0."""
    born = to_date(date_of_birth, "date_of_birth")
    measured = to_date(measurement_date, "measurement_date")
    if measured < born:
        raise ValueError("measurement_date is before date_of_birth")
    return (measured - born).days


def age_in_months(age_days):
    """Approximate age in months (for display and range checks only)."""
    return age_days / DAYS_PER_MONTH
