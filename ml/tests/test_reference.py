"""Tests for the table loader. Uses a tiny fake table made inside the test."""
import pytest

from balmitr_ml.reference import load_table, normalize_sex


def make_csv(tmp_path, source="who2006", name="wfa_boys.csv"):
    folder = tmp_path / source
    folder.mkdir()
    (folder / name).write_text("key,L,M,S\n0,0.3,3.3,0.14\n1,0.29,3.4,0.14\n", encoding="utf-8")


def test_load_and_get(tmp_path):
    make_csv(tmp_path)
    table = load_table("who2006", "wfa", "M", data_dir=tmp_path)
    assert len(table) == 2
    assert table.get(1) == (0.29, 3.4, 0.14)
    assert table.get(1.04) == (0.29, 3.4, 0.14)  # rounded to 1 decimal
    assert table.get(999) is None
    assert table.min_key() == 0 and table.max_key() == 1


def test_missing_file_message(tmp_path):
    with pytest.raises(FileNotFoundError) as e:
        load_table("who2006", "wfa", "F", data_dir=tmp_path)
    assert "convert_who_excel" in str(e.value)


def test_invalid_source_and_indicator(tmp_path):
    with pytest.raises(ValueError):
        load_table("who2010", "wfa", "M", data_dir=tmp_path)
    with pytest.raises(ValueError):
        load_table("who2007", "lhfa", "M", data_dir=tmp_path)


@pytest.mark.parametrize("raw,expected", [("M", "boys"), ("male", "boys"), ("F", "girls"), ("Girl", "girls")])
def test_normalize_sex(raw, expected):
    assert normalize_sex(raw) == expected


def test_bad_sex():
    with pytest.raises(ValueError):
        normalize_sex("x")
