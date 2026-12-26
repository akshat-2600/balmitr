from balmitr_ml.risk_history import summarize_risk


def test_missing_and_invalid(run):
    assert summarize_risk([])["level"] == "unknown"
    result = run(weight_kg=9.0)
    result["indicators"]["waz"]["status"] = "invalid"
    assert summarize_risk([("2026-01-01", result)])["level"] == "unknown"


def test_single_and_repeated_visits(run):
    visits = [("2025-12-01", run(weight_kg=9.0, measurement_date="2025-12-01"))]
    single = summarize_risk(visits)
    assert single["method"] == "rules" and single["model_version"]
    assert single["explanation"]["trend"] == "unknown"
    visits.append(("2026-01-01", run(weight_kg=9.0, measurement_date="2026-01-01")))
    result = summarize_risk(visits)
    assert result["explanation"]["trend"] == "steady"
    assert "WEIGHT_UNCHANGED" in [f["code"] for f in result["explanation"]["factors"]]
