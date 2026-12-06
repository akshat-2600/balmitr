"""NFHS-5 (DHS) Children's Recode (KR) variables and cleaning.

DHS variable names below are the standard DHS-7 recode names. CHECK each one in the
DHS Recode Manual and the country Word file that comes with the data. Run
inspect_kr.py first: it shows which variables exist and what codes they contain.

Codes used here (verify with inspect_kr.py):
  b4        sex of child: 1 male, 2 female
  hw1       child age in months (anthropometry)
  hw2       weight in kg x 10;  hw3 height in cm x 10   (9990 and above = missing/flagged)
  hw70      height-for-age z x 100;  hw71 weight-for-age z x 100;  hw72 weight-for-height z x 100
            (9990 and above = flagged or missing)
  v005      sample weight (divide by 1,000,000);  v001 cluster;  v024 state
"""
import numpy as np
import pandas as pd

MISSING_FROM = 9990

WEIGHT_VAR, CLUSTER_VAR, STATE_VAR = "v005", "v001", "v024"
VALIDATION_VARS = ["b4", "hw1", "hw2", "hw3", "hw70", "hw71", "hw72", WEIGHT_VAR]

# our feature name -> DHS variable
FEATURE_VARS = {
    "age_months": "hw1", "sex": "b4", "birth_order": "bord", "size_at_birth": "m18",
    "breastfeeding": "m4", "diarrhoea": "h11", "fever": "h22", "cough": "h31",
    "residence": "v025", "mother_education": "v106", "wealth": "v190",
}
FEATURE_SETS = {
    "age_sex": ["age_months", "female"],
    "child_factors": ["age_months", "female", "birth_order", "size_at_birth", "breastfeeding",
                      "diarrhoea", "fever", "cough"],
    "plus_household": ["age_months", "female", "birth_order", "size_at_birth", "breastfeeding",
                       "diarrhoea", "fever", "cough", "residence", "mother_education", "wealth"],
}
CATEGORICAL = ["breastfeeding", "residence"]
TARGETS = {"stunted": "hw70", "underweight": "hw71", "wasted": "hw72"}


def needed_columns():
    cols = set(VALIDATION_VARS) | set(FEATURE_VARS.values()) | {CLUSTER_VAR, STATE_VAR}
    return sorted(cols)


def num(series):
    return pd.to_numeric(series, errors="coerce")


def dhs_z(series):
    """z-score x100 -> z-score; flagged/missing codes become NaN."""
    s = num(series)
    return s.where(s.abs() < MISSING_FROM) / 100.0


def dhs_tenths(series):
    """weight kg x10 or height cm x10 -> kg or cm; missing codes become NaN."""
    s = num(series)
    return s.where((s > 0) & (s < MISSING_FROM)) / 10.0


def sample_weight(series):
    return num(series) / 1_000_000.0


def sex_letter(series):
    return num(series).map({1: "M", 2: "F"})


def _binary_illness(series):
    return num(series).map({0: 0.0, 1: 1.0, 2: 1.0})      # 8/9 (don't know/missing) -> NaN


def build_features(df):
    """Return (features DataFrame, list of feature names that could not be built)."""
    out, missing = pd.DataFrame(index=df.index), []

    def have(name):
        ok = FEATURE_VARS[name] in df.columns
        if not ok:
            missing.append(name)
        return ok

    if have("age_months"):
        out["age_months"] = num(df["hw1"])
    if have("sex"):
        out["female"] = num(df["b4"]).map({1: 0.0, 2: 1.0})
    if have("birth_order"):
        out["birth_order"] = num(df["bord"]).clip(upper=6)
    if have("size_at_birth"):
        out["size_at_birth"] = num(df["m18"]).where(num(df["m18"]).between(1, 5))
    if have("breastfeeding"):
        m4 = num(df["m4"])
        out["breastfeeding"] = np.select([m4 == 94, m4 == 95, m4.between(0, 93)],
                                         ["never", "still", "stopped"], default="")
        out["breastfeeding"] = out["breastfeeding"].replace("", np.nan)
    for name, var in (("diarrhoea", "h11"), ("fever", "h22"), ("cough", "h31")):
        if have(name):
            out[name] = _binary_illness(df[var])
    if have("residence"):
        out["residence"] = num(df["v025"]).map({1: "urban", 2: "rural"})
    if have("mother_education"):
        out["mother_education"] = num(df["v106"]).where(num(df["v106"]).between(0, 3))
    if have("wealth"):
        out["wealth"] = num(df["v190"]).where(num(df["v190"]).between(1, 5))
    return out, missing


def make_target(df, target):
    """Return (y 0/1 Series, valid mask). 'any' = stunted, underweight or wasted (all three z valid)."""
    if target == "any":
        zs = [dhs_z(df[v]) for v in TARGETS.values()]
        valid = pd.concat(zs, axis=1).notna().all(axis=1)
        y = (pd.concat(zs, axis=1) < -2).any(axis=1).astype(int)
        return y, valid
    z = dhs_z(df[TARGETS[target]])
    return (z < -2).astype(int), z.notna()


def load_kr(path, columns=None):
    """Read only the needed columns from a DHS .dta file (the full file is very large)."""
    wanted = [c.lower() for c in (columns or needed_columns())]
    with pd.read_stata(path, iterator=True, convert_categoricals=False) as reader:
        names = {n.lower(): n for n in reader.variable_labels()}
    use = [names[c] for c in wanted if c in names]
    df = pd.read_stata(path, columns=use, convert_categoricals=False, convert_missing=False)
    df.columns = [c.lower() for c in df.columns]
    return df
