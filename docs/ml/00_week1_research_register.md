# Week 1 research and data-source register

Status: research baseline for Student 5; domain and team review pending. This supplements the existing source list and ML scope; it does not approve clinical rules or claim that access permissions have been obtained.

## Guideline sources

| Source | Intended project use | Review needed |
|---|---|---|
| [WHO 2006 growth standards: methods and development](https://www.who.int/publications-detail-redirect/924154693X) | Source of growth standards and LMS methodology for children under five. | Independently verify implementation, measurement adjustments, and reference cases against WHO materials/software. |
| [WHO growth standards and 2007 reference](https://www.who.int/news-room/questions-and-answers/item/child-growth-standards) | Distinguishes the 2006 early-childhood standards from the 2007 reference for older children. | Review age boundaries and table selection with the domain expert. |
| [MWCD/MoHFW protocol for management of malnutrition](https://www.wcd.gov.in/offerings/schemes-services-mission-poshan-2-0-portals-protocol-for-management-of-malnutrition-in-children) | Identification, referral, management and follow-up context. | Review the actual protocol and local applicability before approving any action or threshold. |
| [ICMR-NIN Nutrient Requirements for Indians, RDA and EAR 2020](https://www.nin.res.in/RDA_Full_Report_2024.html) | Potential source for age-appropriate nutrient requirements. | Verify age bands, units, applicable targets and permissions before use. |
| [ICMR-NIN Indian Food Composition Tables](https://nin.res.in/downloads/) | Potential source for food composition data. | Confirm permitted access, reproduction and product-use terms with the rights holder before copying values. |
| [WHO infant and young child feeding indicators](https://apps.who.int/nutrition/landscape/global-monitoring-framework?ISO=ind) | Starting point for IYCF guidance and indicators. | Review the underlying guidance and obtain expert approval for child-facing content. |

Sources accessed 1 December 2026. The existing source list contains claims about MUAC and IFCT permissions that require source-specific verification; they are not treated as established clinical or legal conclusions here.

## Candidate data sources

| Source | Potential purpose | Conditions and limits |
|---|---|---|
| NFHS/DHS Children's Recode | Compare aggregate anthropometric results and explore current-status screening. | Restricted access: use only under the actual account's approved terms and project purpose; do not commit or redistribute records. Cross-sectional data do not establish future deterioration. Verify variable codes and survey design. |
| Authorised pilot/Anganwadi data | Evaluate workflows and, if adequate, real-world performance. | Requires institutional, centre, privacy and ethics approvals and a documented lawful collection protocol. Availability and approval are unverified. |
| Synthetic cases | Exercise interfaces, error handling, and repeatable software tests. | Label clearly as synthetic; cannot support real-world model accuracy or clinical validation claims. |
| WHO published tables/software cases | Independent calculation checks. | Record source, versions, and tolerances; table-derived cases do not replace independent review. |

## Problem statements and boundaries

- **Deterministic growth assessment:** Given validated sex, dates and measurements, calculate indicator scores using versioned WHO references and show warnings. The existing `balmitr_ml` package implements a candidate; independent validation and expert review remain open.
- **Deterministic trends, food and risk:** Apply explicit, versioned rules to available data and return reasons. Existing rules and food metadata are provisional; they must not be presented as approved diagnosis or treatment.
- **Optional trained screening model:** On legitimately obtained, suitable data, evaluate whether a model improves a stated baseline for its intended current-status use, reporting actual metrics, subgroup limitations and uncertainty. It must not be represented as forecasting future decline from cross-sectional data. If evidence or approvals are inadequate, retain the rule-based fallback.

## Dependencies and decisions

- S3: service boundary, access controls and versioned output contract; no direct UI-to-ML calls.
- S4: validated measurement fields, consent/data governance, and storage of inputs, warnings and versions.
- S1/S2: plain-language reasons and provisional offline display; no unsupported medical claims.
- Domain reviewer and project guide: approve applicable standards, rules, permitted datasets and clinical wording before real use.
- Verify DHS access and data-use terms independently; existing experimental reports are not proof that permission extends to redistribution or deployment.
