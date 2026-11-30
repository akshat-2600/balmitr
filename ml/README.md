# balmitr_ml – Growth calculator and risk rules (Student 5)

Pure Python package intended for the Django backend; backend integration is not yet implemented. The calculator itself makes no network or database calls.

## Setup
```bash
cd ml
python -m venv .venv
.venv\Scripts\activate          # Windows   (Mac/Linux: source .venv/bin/activate)
pip install -r requirements.txt
pip install -e .
pytest
```

## Folders
| Path | What |
|---|---|
| `balmitr_ml/lms.py` | WHO LMS z-score math |
| `balmitr_ml/reference.py` | Loads WHO tables from CSV |
| `balmitr_ml/growth.py` | `assess_growth` implementation; clinical validation remains pending |
| `balmitr_ml/config/thresholds.json` | Status cut-offs (draft, needs expert sign-off) |
| `balmitr_ml/reference_data/` | WHO tables as CSV (see SOURCES.md) |
| `scripts/convert_who_excel.py` | Converts a WHO Excel table into our CSV format |
| `tests/` | Unit tests |

## WHO tables and provenance

WHO reference CSVs are already tracked in `balmitr_ml/reference_data/who2006/` and `who2007/`; source links are in `balmitr_ml/reference_data/SOURCES.md`. Download dates and independent reviewer fields there are not recorded, so provenance and independent verification remain open. Do not overwrite the tracked tables simply to set up the package.

If an authorised refresh is needed, obtain the corresponding WHO Excel table and convert it, for example:
```bash
python scripts/convert_who_excel.py ~/Downloads/wfa-boys-zscore-expanded-tables.xlsx balmitr_ml/reference_data/who2006/wfa_boys.csv
```
Record the source file, URL, download date, conversion and reviewer in `SOURCES.md`, then run the reference tests and independently check the results before use.
