# POSHAN Tracker gap analysis and BalMitr boundary

## Decision

BalMitr is a pilot-scale companion for Anganwadi Workers (AWWs), supervisors, and caregivers.
It does not replace POSHAN Tracker, claim national-system authority, or assume access to an
official POSHAN Tracker API. Interoperability is future scope and requires formal API access and
data-governance approval.

The public material reviewed for this analysis describes POSHAN Tracker as supporting beneficiary
and AWC/AWW monitoring, service-delivery tracking, growth measurement, nutrition-status
monitoring, dashboards, and counselling resources. BalMitr should complement those capabilities
with transparent decision support and pilot-focused workflows, not duplicate the official system.

## Scope comparison

| Area | POSHAN Tracker public capability | BalMitr MVP role | Explicit boundary |
|---|---|---|---|
| Beneficiary and centre records | Official programme monitoring and beneficiary management | Pilot records scoped to the authorised centre and role | No national registry, no claim of official-record replacement. |
| Growth monitoring | Records anthropometry and classifies child nutrition status | Preserve an explainable WHO-rule calculation, quality warnings, trend flags, and versioned outputs | Do not present a status as diagnosis; domain review remains required. |
| Nutrition service delivery | Tracks programme services such as HCM/THR and operational activity | Show locally relevant, reviewed food/guidance suggestions and feedback | Do not assert that guidance replaces programme entitlement or clinical advice. |
| Home visits and referrals | Supports service-delivery monitoring and outreach workflows | Create follow-up, home-visit, referral, and outcome workflows for the pilot | These are BalMitr records, not an official referral system. |
| Dashboards | Monitoring and reporting at programme scale | Supervisor priority list and transparent pilot analytics | Server-generated, scope-controlled aggregates only. |
| Connectivity | Public information describes mobile/offline capabilities in some workflows | Local-first measurement capture and safe resynchronisation | BalMitr's sync protocol is independent; no POSHAN data exchange is assumed. |
| Languages and guidance | Public materials describe multilingual/counselling content | Hindi/English, reviewed caregiver guidance | Cite sources and retain review status; no copied proprietary content without permission. |

## Product differentiation

BalMitr's planned value is:

1. explainable WHO-based assessment with saved input/output versions;
2. deterministic trend/faltering flags across visits;
3. explicit risk reasons and a rule-based fallback when no validated model is available;
4. practical, reviewed food/guidance content with source attribution;
5. centre-scoped follow-up/referral tracking and intervention-outcome visibility; and
6. clear offline state and recoverable synchronisation for pilot field work.

## Data and safety rules

- Collect only data required for the pilot workflow and role scope.
- Do not import/export official POSHAN Tracker data without written authority and an approved
  data-sharing design.
- Store child data only in the approved backend/database; never commit real child data, device
  exports, or restricted research data to this repository.
- Keep clinical thresholds, follow-up intervals, food rules, and ML claims configurable, sourced,
  reviewed, and versioned.
- Use rule-based assessment as the production fallback. A trained model remains experimental
  unless evaluated on legitimately obtained data and approved for its intended use.

## Sources

- Ministry of Women and Child Development, [POSHAN Tracker](https://www.wcd.gov.in/offerings/poshan-tracker), accessed 30 November 2026.
- Ministry of Women and Child Development, [Saksham Anganwadi and Poshan 2.0](https://wcd.gov.in/pregnant-lactating-women-children/poshan--abhiyaan), accessed 30 November 2026.
- Press Information Bureau, [POSHAN Tracker governance tool and safeguards](https://www.pib.gov.in/PressReleasePage.aspx?PRID=2199403&lang=2&reg=48), accessed 30 November 2026.
