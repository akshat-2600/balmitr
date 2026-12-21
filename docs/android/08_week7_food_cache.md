# Week 7 member 2: food-cache foundation

The Week 7 plan assigns a versioned offline food and nutrient database, cached recommendations, a food repository, and Retrofit synchronization. Member 4's food models exist, but there is no food-download API, catalogue version or pagination contract. Member 3's recommendation endpoint intentionally returns 503 while review, data and safety dependencies remain unresolved. A network endpoint or recommendation response has not been invented.

Room version 6 adds food catalogue metadata, food records and sourced nutrient rows in the existing per-account database. A transaction replaces a complete catalogue and its version together; invalid records fail without discarding the previous cache. This is a storage primitive, not a first-sync implementation, authorization decision, food recommendation or clinical approval. Stored review flags remain explicit. `AccountDatabaseFactory` and the existing database provider register the non-destructive migration.

FoodRepository/Retrofit, first download, cache version checks against the server, and recommendation caching remain blocked on the corresponding server contracts, including freshness, consent, scope and invalidation rules. No production UI or provisional nutrition advice is exposed by this change. Tests have not been executed by the assistant.
