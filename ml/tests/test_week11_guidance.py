from balmitr_ml.guidance import DRAFTS, household_portion, topics


def test_topic_coverage():
    for level in ("low", "watch", "high", "unknown"):
        for age in range(72):
            assert any(topic in topics(level) and lo <= age <= hi and url.startswith("https://")
                       and all(en + hindi) for topic, lo, hi, url, en, hindi in DRAFTS)
    assert topics("high") == topics("unknown") == ("support",)


def test_portions_require_review_and_both_labels():
    food = dict(portion_en="test", portion_hi="परीक्षण")
    assert household_portion(food) is None
    assert household_portion(dict(food, reviewed=True)) == {"en": "test", "hi": "परीक्षण"}
    assert household_portion(dict(food, reviewed=True, portion_hi=" ")) is None
