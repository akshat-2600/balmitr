from django.core.exceptions import ValidationError
from django.utils.translation import get_language
from .models import Guidance


def cards(months, level):
    try:
        from balmitr_ml.guidance import topics
    except ImportError:
        return []
    order = topics(level)
    rows = Guidance.objects.filter(language=get_language(), reviewed=True, topic__in=order,
                                   min_months__lte=months, max_months__gte=months).order_by("pk")
    result = []
    for row in sorted(rows, key=lambda item: order.index(item.topic)):
        try:
            row.full_clean(validate_unique=False, validate_constraints=False)
        except ValidationError:
            continue
        if row.source.startswith("https://") and row.body.strip() and row.title.strip():
            result.append(dict(topic=row.topic, title=row.title, body=row.body, source=row.source,
                               reviewer=row.reviewer, translation_reviewer=row.translation_reviewer))
    return result
