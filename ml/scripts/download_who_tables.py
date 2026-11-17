"""Download the WHO LMS tables (Excel) and convert them to our CSV files.

Usage (from the ml/ folder):
    python scripts/download_who_tables.py --dry-run     # only print what it would do
    python scripts/download_who_tables.py               # download + convert all 16 files
    python scripts/download_who_tables.py --keep-xlsx   # also keep the Excel files in ml/data/who_xlsx/

If a download fails (network or WHO blocks scripts), open the URL in your browser,
save the file, and convert it by hand:
    python scripts/convert_who_excel.py <downloaded.xlsx> <output.csv>
After this, fill in balmitr_ml/reference_data/SOURCES.md (Downloaded on, Checked by).
"""
import argparse
import sys
import urllib.request
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from convert_who_excel import convert  # noqa: E402

ML_DIR = Path(__file__).resolve().parents[1]
OUT_DIR = ML_DIR / "balmitr_ml" / "reference_data"
XLSX_DIR = ML_DIR / "data" / "who_xlsx"

S06 = "https://cdn.who.int/media/docs/default-source/child-growth/child-growth-standards/indicators/"
S07 = "https://cdn.who.int/media/docs/default-source/child-growth/growth-reference-5-19-years/"

# (csv path relative to reference_data, url)
TABLES = [
    ("who2006/wfa_boys.csv", S06 + "weight-for-age/expanded-tables/wfa-boys-zscore-expanded-tables.xlsx?sfvrsn=65cce121_10"),
    ("who2006/wfa_girls.csv", S06 + "weight-for-age/expanded-tables/wfa-girls-zscore-expanded-tables.xlsx?sfvrsn=f01bc813_10"),
    ("who2006/lhfa_boys.csv", S06 + "length-height-for-age/expandable-tables/lhfa-boys-zscore-expanded-tables.xlsx?sfvrsn=7b4a3428_12"),
    ("who2006/lhfa_girls.csv", S06 + "length-height-for-age/expandable-tables/lhfa-girls-zscore-expanded-tables.xlsx?sfvrsn=27f1e2cb_10"),
    ("who2006/wfl_boys.csv", S06 + "weight-for-length-height/expanded-tables/wfl-boys-zscore-expanded-table.xlsx?sfvrsn=d307434f_8"),
    ("who2006/wfl_girls.csv", S06 + "weight-for-length-height/expanded-tables/wfl-girls-zscore-expanded-table.xlsx?sfvrsn=db7b5d6b_8"),
    ("who2006/wfh_boys.csv", S06 + "weight-for-length-height/expanded-tables/wfh-boys-zscore-expanded-tables.xlsx?sfvrsn=ac60cb13_8"),
    ("who2006/wfh_girls.csv", S06 + "weight-for-length-height/expanded-tables/wfh-girls-zscore-expanded-tables.xlsx?sfvrsn=daac732c_8"),
    ("who2006/bfa_boys.csv", S06 + "body-mass-index-for-age/expanded-tables/bfa-boys-zscore-expanded-tables.xlsx?sfvrsn=f8e1fbe2_10"),
    ("who2006/bfa_girls.csv", S06 + "body-mass-index-for-age/expanded-tables/bfa-girls-zscore-expanded-tables.xlsx?sfvrsn=ae4cb8d1_12"),
    ("who2007/hfa_boys.csv", S07 + "height-for-age-(5-19-years)/hfa-boys-z-who-2007-exp.xlsx?sfvrsn=7fa263d_2"),
    ("who2007/hfa_girls.csv", S07 + "height-for-age-(5-19-years)/hfa-girls-z-who-2007-exp.xlsx?sfvrsn=79d310ee_2"),
    ("who2007/bfa_boys.csv", S07 + "bmi-for-age-(5-19-years)/bmi-boys-z-who-2007-exp.xlsx?sfvrsn=a84bca93_2"),
    ("who2007/bfa_girls.csv", S07 + "bmi-for-age-(5-19-years)/bmi-girls-z-who-2007-exp.xlsx?sfvrsn=79222875_2"),
    # NOTE: WHO named these two files "hfa-...", but they are in the weight-for-age (5-10 years) folder.
    ("who2007/wfa_boys.csv", S07 + "weight-for-age-(5-10-years)/hfa-boys-z-who-2007-exp_0ff9c43c-8cc0-4c23-9fc6-81290675e08b.xlsx?sfvrsn=b3ca0d6f_4"),
    ("who2007/wfa_girls.csv", S07 + "weight-for-age-(5-10-years)/hfa-girls-z-who-2007-exp_7ea58763-36a2-436d-bef0-7fcfbadd2820.xlsx?sfvrsn=6ede55a4_4"),
]


def download(url, dest):
    req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0 (BalMitr college project)"})
    with urllib.request.urlopen(req, timeout=60) as r:
        dest.write_bytes(r.read())


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--dry-run", action="store_true")
    ap.add_argument("--keep-xlsx", action="store_true")
    args = ap.parse_args()

    XLSX_DIR.mkdir(parents=True, exist_ok=True)
    failed = []
    for rel, url in TABLES:
        xlsx = XLSX_DIR / (rel.replace("/", "_").replace(".csv", ".xlsx"))
        print(f"{rel}\n   {url}")
        if args.dry_run:
            continue
        try:
            download(url, xlsx)
            convert(xlsx, OUT_DIR / rel)
        except Exception as e:  # keep going so one failure does not stop the rest
            print("   FAILED:", e)
            failed.append(rel)
        finally:
            if not args.keep_xlsx and xlsx.exists():
                xlsx.unlink()
    if not args.dry_run:
        print(f"\nDone. {len(TABLES) - len(failed)} of {len(TABLES)} converted.")
        if failed:
            print("Failed (download by hand, then use convert_who_excel.py):", ", ".join(failed))
            sys.exit(1)


if __name__ == "__main__":
    main()
