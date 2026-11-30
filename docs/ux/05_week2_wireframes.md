# Week 2 core screen wireframes — draft

Eight low-fidelity, text-based layouts for design review. They are not Figma screens or implemented Android UI. Field labels and navigation depend on the draft S2–S4 contracts; consent, caregiver and role flows require approval. All sample content is fictional.

## Navigation

`Login → AWW home → Child list → Register / Child profile → Measurement → Save state → Growth history`

Supervisor home is role-scoped. Back preserves or confirms before discarding an unsaved draft. All screens have loading, empty, error/retry and offline states where relevant; cached data and pending uploads are labelled separately.

### 1. Login

```text
┌──────────────────────────────┐
│ BalMitr                      │
│ Sign in                      │
│ Username / phone [________]  │
│ Password         [________]  │
│ [Show password]              │
│ [ Sign in ]                  │
│ Error: Check your details    │
└──────────────────────────────┘
```

Username is the current draft API field; phone policy awaits S3. Do not reveal which credential failed or display tokens.

### 2. AWW home / centre dashboard

```text
┌──────────────────────────────┐
│ Home       Centre name       │
│ Offline · 2 pending [Sync]   │
│ [ Children ]                 │
│ [ Record measurement ]       │
│ Follow-up summary (later)    │
│ Last synced: date/time       │
└──────────────────────────────┘
```

Show centre and role from authorised session; do not invent counts or display unavailable risk/follow-up data.

### 3. Child list

```text
┌──────────────────────────────┐
│ Children         [+ Register]│
│ Search name or ID [_______]  │
│ Example Child     Pending >  │
│ Another Child      Synced >  │
│ [Load more]                  │
└──────────────────────────────┘
```

Empty state offers registration; error state offers retry. Search/pagination contracts await S4.

### 4. Child registration

```text
┌──────────────────────────────┐
│ < Register child             │
│ Name*            [________]  │
│ Date of birth*   [Pick date] │
│ Sex for growth reference*    │
│ ( ) F  ( ) M                 │
│ Guardian name*   [________]  │
│ Locality (if required) [__]  │
│ Notice / consent [Review]    │
│ [ Save child ]               │
└──────────────────────────────┘
```

Required/optional labels and consent capture are provisional. Do not present consent as verified from a checkbox alone. Field-level errors preserve entered data.

### 5. Child profile

```text
┌──────────────────────────────┐
│ < Example Child     Pending  │
│ DOB · centre                 │
│ Latest measurement: date     │
│ Assessment: not available    │
│ [ Add measurement ]          │
│ [ Growth ] [ Follow-up ]     │
│ [ Visits ] [ Diet ]          │
└──────────────────────────────┘
```

`assessment: null` means unavailable, not normal. Later tabs require their respective APIs and must not show fabricated information.

### 6. Measurement entry

```text
┌──────────────────────────────┐
│ < Add measurement            │
│ Date*            [Pick date] │
│ Weight (kg)*        [_____]  │
│ Length / height (cm)* [___]  │
│ Position* ( ) Lying          │
│           ( ) Standing       │
│ Swelling of both feet?*      │
│ ( ) Yes  ( ) No              │
│ MUAC (mm), optional [_____]  │
│ [ Save measurement ]         │
└──────────────────────────────┘
```

Show reviewed age-appropriate position guidance, numeric input, units and actionable field errors. Never default unknown oedema to no. Client validation supplements server validation.

### 7. Save / synchronisation state

```text
┌──────────────────────────────┐
│ Measurement saved on device  │
│ Pending sync                 │
│ Assessment not yet available │
│ [ Back to profile ] [ Retry ]│
└──────────────────────────────┘
```

Variants: syncing, server accepted, or needs attention with an actionable error. Retain an unsent draft; do not claim server acceptance or show a clinical result before it exists.

### 8. Growth history

```text
┌──────────────────────────────┐
│ < Growth history             │
│ [ Weight ] [ Height ] [ WH ] │
│ Chart: child points + curves │
│ Date · value · status text   │
│ Warnings / data unavailable  │
│ Last updated: date/time      │
└──────────────────────────────┘
```

Chart and reference curves are future Week 6 dependencies. Use text alongside colour, expose points to assistive technology, and label provisional or stale information.

## Review and validation

- S2: confirm navigation/state and pending/failed behavior against Room/repository design.
- S3/S4: confirm role scope, child/guardian fields, consent flow, and errors against the approved API/ERD.
- S5/domain reviewer: confirm growth labels, measurement guidance and warnings.
- Design review must walk all eight screens against field lists, Hindi text expansion, font scaling and a small device. No user testing or Figma sign-off has been performed.
