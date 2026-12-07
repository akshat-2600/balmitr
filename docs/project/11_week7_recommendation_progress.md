# Week 7 — member 3 recommendation integration

The allocation calls for a centre-scoped recommendation API, caching, an engine adapter, feedback, and configurable age/meal rules. The existing ML package supplies a knowledge-based engine and configuration, but labels its rules and starter food rows provisional. Member 4's food database, review and allergy-capture contracts are not present in this branch.

The new scoped recommendation route intentionally returns 503 and `Cache-Control: no-store`; it does not expose provisional advice. The service boundary requires reviewed foods and explicitly non-provisional rules and an explicit allergy input. It is not connected to the endpoint until authoritative data and the remaining contracts exist. The endpoint returns 404 for children outside the user's assigned centres.

Caching and feedback persistence remain unimplemented: safe cache invalidation depends on the eventual food/rule versions and assessment/consent lifecycle; feedback needs an agreed model and privacy contract. The existing engine owns its configuration, including its current age threshold and meal pattern. No nutrient targets or clinical approval are claimed. Backend and integration tests have not yet been run for these changes.
