# Week 1 UX foundations (Student 1)

This folder contains the Week 1 Android UI/UX discovery artefacts. They are planning inputs for
the Android and API work; they do not define clinical policy or duplicate the POSHAN Tracker.

| Document | Purpose |
|---|---|
| [POSHAN Tracker comparison](01_poshan_tracker_screen_flow_comparison.md) | Existing workflow, BalMitr complement, and screen implications |
| [Personas and journeys](02_personas_and_journeys.md) | Three user personas, MVP stories, and end-to-end journeys |
| [Android technical decision](03_android_technical_decision.md) | Proposed Android UI architecture and implementation boundaries |
| [Offline requirements](04_offline_requirements.md) | User-visible offline behaviour and requirements for the sync design |

## Ownership and status

- Owner: Student 1 (Android UI/UX)
- Reviewed inputs needed from: Student 2 (offline/sync), Student 3 (authentication and API contract), Student 4 (field definitions), and Student 5 (plain-language growth/risk wording).
- Status: planning baseline. Requirements labelled **open** must be resolved in the Week 2 architecture and API review before implementation.

The `android/` directory currently contains only `.gitkeep`. Therefore these documents deliberately
do not add a Gradle project, Kotlin sources, or build rules. Those are Week 3 tasks after the
Android project scaffold and CI baseline are agreed.
