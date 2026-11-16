# BalMitr – Sources I Use (Student 5)

Simple list of where our rules and numbers come from. Update this file when you read a source.

## Main sources
| # | Source | What we use it for | Where to get it |
|---|---|---|---|
| 1 | WHO Child Growth Standards (0–5 years) | Calculate z-scores: weight-for-age, height-for-age, weight-for-height | WHO website → Child growth standards → Tables (Excel) |
| 2 | WHO Growth Reference 2007 (5–19 years) | Children above 5 years | WHO website |
| 3 | WHO Anthro software / macros | Check that our calculator gives the same answers | WHO website |
| 4 | MWCD "Protocol for Management of Malnutrition in Children" (2023) | What Anganwadi workers do for SAM/MAM children (referral, follow-up) | wcd.gov.in (download the PDF manually) |
| 5 | NITI Aayog–UNICEF CMAM report (2023) | Easy-to-read summary of SAM/MAM definitions | niti.gov.in |
| 6 | ICMR-NIN RDA 2020 | How much energy and protein children need | ICMR-NIN website |
| 7 | IFCT 2017 (food composition tables) | Nutrients in foods | nin.res.in |

## Key facts to remember
- **Stunting:** height-for-age z-score below −2. **Wasting:** weight-for-height below −2. **Underweight:** weight-for-age below −2. Below −3 means "severe".
- **SAM:** weight-for-height below −3, or swelling of both feet (oedema).
- **MAM:** weight-for-height between −3 and −2.
- The government protocol does **not** use MUAC (arm tape) for SAM screening, so we keep MUAC only as an optional field.
- **IFCT needs written permission from NIN** before we use its data inside our app. Email nin@ap.nic.in and ask our guide.
- Different websites quote different RDA numbers. Always copy from the official ICMR-NIN table, not from a blog.

## Data for ML
| Data | Can we use it? |
|---|---|
| NFHS-5 child data (DHS Program) | Apply for access now. Good for checking our calculator and a simple model. |
| Real Anganwadi data | Only with permission from our college and the centres. |
| Fake (synthetic) data | Only for testing the app. Label it "synthetic". Never use it to show accuracy. |

## My to-do list
1. Email NIN for IFCT permission.
2. Apply for NFHS data on the DHS Program website.
3. Download the MWCD protocol and read the steps.
4. Download the WHO Excel tables.
5. Ask our guide for a domain expert (nutritionist or doctor) to check our rules.
