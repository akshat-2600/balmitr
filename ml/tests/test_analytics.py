from balmitr_ml.analytics import aggregate, quality, valid_z


def visit(child, day, z, order=0):
    return dict(child=child, day=day, order=order, weight=10, oedema=False,
                result={"ok": True, "indicators": {k: {"z": z} for k in ("waz", "haz", "whz")}})


def test_hand_count_and_pairs():
    rows = [visit(1, 1, -3), visit(1, 4, -2), visit(2, 3, -3.1), visit(3, 2, 2.1)]
    data = aggregate(4, rows[::-1], {1: 2, 2: 3})
    assert data["coverage"] == {"count": 3, "total": 4, "percent": 75}
    assert data["haz"] == {"count": 1, "total": 3, "percent": 33.33, "severe": 1}
    assert data["overweight"]["count"] == 1
    assert data["trend"] == {"pairs": 1, "mean_waz_change": 1}
    assert data["interventions"] == {"children": 2, "pairs": 1, "mean_waz_change": 1}


def test_missing_exclusions_and_same_day():
    assert aggregate(0, [], {})["coverage"]["percent"] is None
    rows = [visit(1, 1, -4), visit(1, 1, -3, 1), visit(2, 1, None), dict(visit(3, 1, 0), oedema=True)]
    data = aggregate(3, rows, {})
    assert data["waz"] == {"count": 1, "total": 1, "percent": 100, "severe": 0}
    assert data["haz"]["total"] == 2
    assert data["trend"]["pairs"] == 0
    for z in (True, "2", float("nan"), float("inf"), -20):
        assert valid_z(visit(1, 1, z), "waz") is None


def test_preserve_engine_precision_and_report_oedema_separately():
    row = visit(1, 1, -2)
    row["result"]["indicators"]["waz"]["status"] = "moderately_underweight"
    rows = [row, dict(visit(2, 1, -4), oedema=True), visit(3, 1, 3.1)]
    summary = aggregate(3, rows, {})
    assert summary["waz"]["count"] == 1
    assert summary["whz"]["total"] == 2
    assert summary["oedema"] == 1
    assert summary["obese"] == 1


def test_quality_signals():
    row = visit(1, 1, -7)
    assert quality([row])["implausible"] == 1
    row["result"]["warnings"] = [{"indicator": "waz", "code": "IMPLAUSIBLE_VALUE"}]
    assert quality([row])["implausible"] == 1
    assert not quality([row] * 19)["digit_preference"]
    assert quality([row] * 20)["digit_preference"]
