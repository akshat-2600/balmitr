"""Local inference timing and optional aggregate-only NFHS holdout diagnostics."""
import argparse
from math import ceil
from statistics import median
from time import perf_counter_ns

from balmitr_ml import __version__, assess_growth
from balmitr_ml.risk_history import summarize_risk


def benchmark(n):
    if n < 2:
        raise ValueError("At least two iterations required")
    item = dict(sex="F", date_of_birth="2025-01-01", measurement_date="2026-01-01",
                weight_kg=9.0, length_height_cm=75.0, position="lying", oedema=False)
    timings = []
    for i in range(n + 1):
        start = perf_counter_ns()
        result = assess_growth(item)
        risk = summarize_risk([(item["measurement_date"], result)])
        elapsed = (perf_counter_ns() - start) / 1e6
        if not result["ok"] or risk["level"] == "unknown":
            raise ValueError("Fixture could not be assessed")
        if i:
            timings.append(elapsed)
    return dict(package=__version__, rules=risk["model_version"], n=n, median_ms=median(timings),
                p95_ms=sorted(timings)[ceil(n * .95) - 1])


def groups(held, truth, scores):
    from sklearn.metrics import roc_auc_score, brier_score_loss

    for field, labels in (("female", (0, 1)), ("residence", ("urban", "rural")),
                          ("age_months", ((0, 11), (12, 23), (24, 59)))):
        for label in labels:
            column = held[field]
            mask = column.between(*label) if isinstance(label, tuple) else column.eq(label)
            select = mask.fillna(False).to_numpy(dtype=bool)
            outcomes = truth[select]
            if len(outcomes) < 100 or min(sum(outcomes), len(outcomes) - sum(outcomes)) < 20:
                continue
            yield dict(group=field, band=label, n=len(outcomes),
                       auc=float(roc_auc_score(outcomes, scores[select])),
                       brier=float(brier_score_loss(outcomes, scores[select])))


def evaluate(path):
    from .nfhs.dhs_vars import FEATURE_SETS, load_kr, needed_columns
    from .nfhs.train_screening_model import make_pipeline, screening_split

    x, y, _, _, train, test, _ = screening_split(load_kr(path, needed_columns()), "stunted", 42)
    columns = FEATURE_SETS["plus_household"]
    print("Fitting research forest on cluster-separated training split", flush=True)
    pipe = make_pipeline("random_forest", columns).fit(x.iloc[train][columns], y.iloc[train])
    held = x.iloc[test][columns]
    start = perf_counter_ns()
    scores = pipe.predict_proba(held)[:, 1]
    print("Holdout batch milliseconds", (perf_counter_ns() - start) / 1e6, flush=True)
    for result in groups(held, y.iloc[test].to_numpy(), scores):
        print(result, flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--iterations", type=int, default=200)
    parser.add_argument("--kr")
    args = parser.parse_args()
    print(benchmark(args.iterations), flush=True)
    if args.kr:
        evaluate(args.kr)
