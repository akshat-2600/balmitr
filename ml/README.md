# balmitr_ml – Growth calculator and risk rules (Student 5)

Pure Python package used by the Django backend. No internet, no database.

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
| `balmitr_ml/growth.py` | `assess_growth` (stub now, built in Weeks 4-5) |
| `balmitr_ml/config/thresholds.json` | Status cut-offs (draft, needs expert sign-off) |
| `balmitr_ml/reference_data/` | WHO tables as CSV (see SOURCES.md) |
| `scripts/convert_who_excel.py` | Converts a WHO Excel table into our CSV format |
| `tests/` | Unit tests |

## Getting the WHO tables
1. Download the WHO Excel tables (see `balmitr_ml/reference_data/SOURCES.md`).
2. Convert each file, for example:
```bash
python scripts/convert_who_excel.py ~/Downloads/wfa-boys-zscore-expanded-tables.xlsx balmitr_ml/reference_data/who2006/wfa_boys.csv
```
3. Fill in `SOURCES.md` (file name, URL, download date).
