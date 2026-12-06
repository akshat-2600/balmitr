import pandas as pd
import pytest

from scripts.compare_wfa_reference import compare


def test_compares_every_day_and_detects_mismatch(tmp_path):
    workbook = tmp_path / "source.xlsx"
    reference = tmp_path / "reference.csv"
    pd.DataFrame({"Day": [0, 1], "L": [1.0, 2.0], "M": [3.0, 4.0], "S": [0.1, 0.2]}).to_excel(workbook, index=False)
    reference.write_text("key,L,M,S\n0,1,3,0.1\n1,2,4,0.2\n", encoding="utf-8")
    assert compare(workbook, reference) == (2, [], [])
    reference.write_text("key,L,M,S\n0,1,3,0.1\n1,2,5,0.2\n", encoding="utf-8")
    assert compare(workbook, reference) == (2, [], [(1, "M")])


def test_rejects_ambiguous_day_keys(tmp_path):
    workbook = tmp_path / "source.xlsx"
    reference = tmp_path / "reference.csv"
    pd.DataFrame({"Day": [0, 0], "L": [1, 1], "M": [3, 3], "S": [0.1, 0.1]}).to_excel(workbook, index=False)
    reference.write_text("key,L,M,S\n0,1,3,0.1\n", encoding="utf-8")
    with pytest.raises(ValueError, match="duplicate"):
        compare(workbook, reference)
