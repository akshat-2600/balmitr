# Week 7 — member 3 recommendation integration

The Android Diet screen and scoped Django service now share a meal request and feedback contract. The existing ML package ranks foods by group. This does not calculate nutrient gaps, portions or adequate intake. The bundled rules remain provisional and the starter foods remain unreviewed.

## Contract

- GET `/api/v1/children/{child_id}/recommendations/` returns the current context fingerprint, catalogue allergen labels, rule version, source and measurement date. All routes recheck child scope, consent and eligibility. Missing dependencies return 503. Other centres get 404.
- POST to the same route requires JSON with the returned context, diet (veg, egg or nonveg), exclude_allergens (list of exact labels) and confirmed (true). The worker must check the full history and stop if any allergy cannot be represented. These answers stay in memory. Empty exclusions require explicit confirmation. Changes invalidate confirmation. Only AWW and admin roles can submit. A stale context returns 409.
- Results include ranked options, missing groups, reasons, preparation notes and at most three reviewed recipes whose ingredients are all in the picks. A missing group is not filled with invented data. No recipes are seeded.
- POST `recommendations/feedback/` under the child with a receipt UUID and helpful boolean. Only an issued receipt for that user and unchanged context is accepted. Repeated ratings replace the prior rating. Migration children.0005 stores receipt, version, rating and update time. Establish a retention policy before real use.

## Deployment and verification

### Isolated classroom exercise

From backend, build the growth image with `docker build --build-context growth=../ml -f Dockerfile.growth -t balmitr-classroom .`. Run `docker run --rm --network none balmitr-classroom python -m tests.meal_demo --check` for an offline smoke check. To connect a phone, run `docker run --rm -p 127.0.0.1:8017:8017 balmitr-classroom python -m tests.meal_demo`. Only use this local loopback binding. The header identifying the classroom client is not a security boundary.

This standalone test process uses test settings, a temporary key, a fictional worker, one synthetic assessment and an in-memory database. It simulates reviewed inputs for the two meal routes only. It does not verify real sign-in, growth classifications or clinical suitability. No real child records or food imports belong here. Its startup check exercises excluded ingredients, recipe selection, rating persistence and route restrictions. Stopping the process discards all ratings.

Install the devDebug APK, run `adb -d reverse tcp:8017 tcp:8017`, then `adb -d shell am start -n org.balmitr.app.dev/org.balmitr.app.ui.classroom.MealClassroomActivity`. Choose vegetarian and egg, compare the three sample combinations with the two remaining after excluding milk, then submit a rating. Stop the server and remove only this forwarding rule with `adb -d reverse --remove tcp:8017`. The normal application continues to use its existing backend.

### Reviewed deployment

Keep the reviewed JSON outside Git. Set BALMITR_MEAL_RULES_FILE to its absolute host path and append `-f compose.meals.example.yaml` after the existing growth override. Compose mounts the file read-only and supplies RECOMMENDATION_RULES_PATH. Use `python manage.py check_meal_setup --rules-only` inside the web container to validate the rule structure. Run `python manage.py check_meal_setup` to check the reviewed food catalogue as well. These checks do not certify the review, modify records or check a specific child.

Default disabled. The growth image must have the ML package. RECOMMENDATION_RULES_PATH is an optional server-only path to an independently reviewed JSON file mounted read-only. It needs the engine configuration plus nonblank version and source, provisional false and a reviewed nonnegative integer max_measurement_age_days. Do not relabel the bundled file. Reviewed food allergen labels must use the same lowercase vocabulary. Review ingredient completeness and recipe steps separately. Flags do not establish clinical validation.

Conservative initial scope uses only the latest nondeleted measurement, its matching assessment and completed calendar months at measurement. Missing or mismatched records, warnings, oedema or non-normal WAZ, HAZ or WHZ classifications block suggestions. No medical action is inferred from unavailability.

Responses use HTTP no-store. Server cache keys bind the actor, child, centre, day, assessment, consent/version, rules, reviewed catalogue, recipes and preferences. Results expire after 120 seconds and receipt bindings after 900 seconds. Use a private shared Django cache across workers or expect expired receipts after worker changes. Android never writes meal replies to Room.

Verification pending. Use the growth image with config.settings.test and tests.test_week7_meals to exercise temporary synthetic records and the real engine. Check that engine tests are not skipped. Android MealReplyTest covers parsing and MealPanelTest covers confirmation and feedback with synthetic input. No live child data, clinical review or device results are asserted.
