# BalMitr – What Student 5 Builds (Simple Scope)

## The idea
Most of our "AI" is simple, reliable calculation using WHO rules. A machine learning model is a **bonus** and only if we have real data.

## What I will build
| # | Part | Type | Week |
|---|---|---|---|
| 1 | **Growth calculator** – gives z-scores and status (normal, underweight, stunted, wasted, SAM, MAM) from age, sex, weight, height | Rules (WHO tables) | 4–6 |
| 2 | **Growth trend** – is the child gaining or losing compared to last visit? | Rules | 6 |
| 3 | **Food suggestions** – simple age-wise food ideas from a small food list | Rules | 7 |
| 4 | **Risk level** – low / watch / high with the reasons | Rules | 8 |
| 5 | **Simple ML model (optional)** – only if we get real data | ML (scikit-learn) | 8 |
| 6 | **Follow-up and progress** – when to check again, did the child improve? | Rules | 9 |

Only part 5 is machine learning. Everything else follows published rules.

## Inputs the calculator needs
- Date of birth, measurement date, sex
- Weight and height/length (and whether the child was lying or standing)
- **Swelling of both feet (yes/no)** – needed to find SAM
- MUAC – optional, just stored

## What the calculator gives back
- Age, z-scores, status for each indicator
- A warning if the number looks like a typing mistake
- A risk level with reasons (e.g. "weight is low for height")

## About the ML part (keep it simple)
- If we get real data (NFHS or a pilot), I train a basic model (logistic regression or random forest) and compare it with the rule-based risk.
- I report the real results honestly, including weaknesses.
- If we do **not** get enough data, we use the rule-based risk only and mention in the report that ML needs more data. That is fine for a college project.
- No made-up accuracy numbers. Fake data is only for testing.

## What we are NOT doing
- Diagnosing or prescribing medicines
- Image or voice models, chatbots
- Anything that needs the official POSHAN Tracker API

## What I need from others
| From | What |
|---|---|
| Student 4 | Fields: weight, height, lying/standing, oedema (yes/no); optional MUAC |
| Student 3 | Plug my Python package into the Django backend |
| Student 2 | I give a small JSON file for a quick offline estimate (Week 10) |
| Student 1 | I give simple text for risk reasons |

## Plan
| Week | Output |
|---|---|
| 1 | These docs |
| 2 | Short spec: inputs and outputs of the calculator |
| 3 | ML folder set up, WHO tables loaded |
| 4–5 | Calculator for all indicators, tested against WHO software |
| 6 | Trend rules and expert check |
| 7 | Food suggestions |
| 8 | Risk level, optional ML model |
| 9 | Follow-up rules |
| 10–16 | Support integration, testing, final report |
