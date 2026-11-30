# Privacy and data-minimisation design notes

## Scope

These are engineering design requirements for a child-nutrition pilot. They are not legal advice or a declaration of compliance. A project guide or qualified privacy reviewer must approve the final notice, consent workflow, retention policy, and operational controls before real child data is processed.

India's Digital Personal Data Protection Act, 2023 and the official Digital Personal Data Protection Rules, 2025 materials should be reviewed during that approval. The project must track the applicable commencement/enforcement position and institution/programme obligations at deployment time rather than assuming this Week 1 note settles them.

## Data-minimisation rules

- Collect a field only when a documented workflow needs it; prefer locality over a precise address and avoid national identifiers, biometrics, and precise location data.
- Keep child identity, guardian contact details, and anthropometric data out of debug logs, analytics telemetry, demos, and screenshots.
- Use generated internal IDs; do not make a name, mobile number, or government identifier a key.
- Treat measurements, nutrition status, risk reasons, referrals, and home-visit notes as sensitive in practice and protect them accordingly.
- Do not commit real child data, device exports, database dumps, or restricted research data.

## Consent and notice requirements

- Before collecting non-essential data or enabling a caregiver-facing flow, present a clear, accessible, language-appropriate notice describing the data, purpose, access, and contact path.
- Record the notice/version, consent or other approved basis, actor, time, and withdrawal/change event. Do not store copied signatures or identity documents unless specifically approved.
- Children require an approved parent/guardian representation and verification approach; guardian relationship, revocation, and access-code lifecycle remain explicit open decisions.
- Do not bundle consent for unrelated optional features such as notifications or research.

## Access, transport, and storage

- Enforce centre and guardian scope in Django querysets/permissions; never trust a client-supplied centre ID or role.
- Use authenticated encrypted transport in deployed environments; keep secrets in environment or managed-secret configuration, not source control.
- Apply least privilege to database users, admin operations, and staff roles.
- Keep auditable actor/action/timestamp records for sensitive create, correction, access, and export events without duplicating raw sensitive payloads in audit logs.
- Keep Android credentials outside Room/outbox, minimise offline cache, and define logout/device-loss handling before field deployment.

## Retention, export, and incidents

- Set retention and deletion/anonymisation rules per entity before production use.
- Allow export only through scoped, logged server workflows; prohibit ad hoc database exports and personal-channel sharing.
- Test backup/restore without real child data in source control.
- Define an incident-response owner, containment process, access revocation procedure, and notification/escalation process before deployment.

## Required review inputs

| Open item | Needed from |
|---|---|
| Child/guardian notice and authorised representation workflow | Project guide, institution/privacy reviewer, S3/S4 |
| Centre hierarchy and least-privilege role mapping | S3/S4 |
| Retention, anonymisation, and export policy | Project guide, institution/privacy reviewer, S4 |
| Offline-cache/logout/device-loss handling | S2/S3/S4 |
| Clinical content and guidance review | Domain reviewer, S5 |

## Sources

- Ministry of Law and Justice, [Digital Personal Data Protection Act, 2023](https://www.meity.gov.in/static/uploads/2024/02/Digital-Personal-Data-Protection-Act-2023.pdf), accessed 30 November 2026.
- Ministry of Electronics and Information Technology, [Digital Personal Data Protection Rules, 2025](https://www.meity.gov.in/documents/act-and-policies/digital-personal-data-protection-rules-2025-gDOxUjMtQWa?pageTitle=Digital-Personal-Data-Protection-Rules-2025), accessed 30 November 2026.
