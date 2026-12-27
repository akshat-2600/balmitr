# Week 12 · AWC monitoring indicators

This is a service cohort. Selection, missing visits, migration between centres and consent changes can all affect the percentages. Do not interpret them as population estimates.

## Period and inclusion

A month runs from its first day through the day before the next month in UTC. The current month is incomplete. Centre assignment, deletion and consent are evaluated at query time. Historical results can therefore change. Include children currently registered in that centre, born and registered before the next month, with recorded consent and a recording timestamp. Exclude soft-deleted centres, children, visits and care records.

Coverage counts distinct children measured in the month divided by eligible children. A missing assessment still counts as a visit. For each child, take the latest visit in the month, breaking same-day ties by creation time and UUID. Do not substitute an older visit for a missing score. Require matching measurement version, visit date, child sex and date of birth. Each indicator has its own denominator of valid scores. Empty denominators yield null. Percentages are rounded to two decimals.

## Growth indicators

Use [WHO child malnutrition indicator definitions](https://www.who.int/data/nutrition/nlis/info/malnutrition-in-children) with the applicable references in the existing growth engine. The dashboard includes all eligible ages with applicable scores. It does not restrict all indicators to children under five. The existing engine provides WHZ only where applicable.

| Measure | Numerator |
| --- | --- |
| Underweight | Weight-for-age Z (WAZ) below −2 |
| Stunting | Height-for-age Z (HAZ) below −2 |
| Wasting | Weight-for-length/height Z (WHZ) below −2 |
| Overweight including obesity | WHZ above +2 |

The first three include severe cases below −3. WHZ above +3 is shown separately within overweight. Retain the stored engine category because it uses greater precision than displayed Z. If absent, classify the stored score with the same engine configuration. Exclude failed, missing, non-finite, implausible or flagged values. Oedema is counted separately at the latest visit and excludes weight-based scores. The wasting share alone cannot be used as an acute malnutrition case count.

## Care and change

- Follow-up completion uses non-provisional tasks due during the month and completed before the following month. Early completions count.
- Referral completion uses referrals created in the month with current status attended or closed. The model has no completion timestamp, so historical month-end completion cannot be reconstructed.
- Cohort trend averages last minus first valid WAZ across children with at least two distinct observation dates in the month. Each child contributes once.
- Intervention reach counts children with at least one intervention in the month. For the first intervention per child, compare the last valid WAZ strictly before it to the last valid WAZ strictly after it within the month. Exclude unpaired children from the mean and show the pair count. Changes are descriptive and cannot establish efficacy.

## Quality heuristics

Count a visit once if the engine flags implausibility or a numeric WAZ, HAZ or WHZ falls outside the configured plausibility range. Across all visits in the month, flag digit preference if at least 20 weights are recorded and the most common tenths-of-kg digit after rounding accounts for at least half. This is a local screening heuristic. Review original measurements before drawing conclusions.

## Hand check

The Django fixture has four eligible children plus one withdrawn child. Three eligible children are measured. Latest scores are −2, −3.2 and 0 for each indicator. Coverage is 3/4 (75%). Each low-score indicator has 1/3 (33.33%), including one severe case. The first child moves from −3 to −2 around an intervention, yielding +1 for both paired means. One of two due tasks is complete (50%). One of one referrals is attended (100%). Invalidating the first child's assessment version reduces the valid denominator to two without changing coverage.
