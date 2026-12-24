# Week 7 member 2: food-cache foundation

The Week 7 plan assigns a versioned offline food and nutrient database, cached recommendations, a food repository, and Retrofit synchronization. Member 4's food models exist, but there is no food-download API, catalogue version or pagination contract. Member 3's recommendation endpoint intentionally returns 503 while review, data and safety dependencies remain unresolved. A network endpoint or recommendation response has not been invented.

Room version 6 adds food catalogue metadata, food records and sourced nutrient rows in the existing per-account database. A transaction replaces a complete catalogue and its version together; invalid records fail without discarding the previous cache. This is a storage primitive, not a first-sync implementation, authorization decision, food recommendation or clinical approval. Stored review flags remain explicit. `AccountDatabaseFactory` and the existing database provider register the non-destructive migration.

No production UI or provisional nutrition advice is exposed by this change. Tests have not been executed by the assistant.

An initial food catalogue contract now serves a bounded complete snapshot containing only reviewed foods. Its version is a SHA-256 digest of the returned content, and it requires active centre access. `FoodRepository.refresh` downloads and validates the entire snapshot, then atomically replaces the account-scoped cache; an empty reviewed catalogue is valid. `loadOrRefresh` downloads on first use, while `cached` and `nutrients` read the scoped cache. After centre authorization the child ViewModel triggers that first load in a separate job and exposes its status; later refresh is explicit. The catalogue is not yet displayed in the UI. Offline access cannot immediately detect revoked centre access.

Recommendation caching remains blocked: the existing endpoint returns 503 and `Cache-Control: no-store`, and no safe recommendation freshness, consent or invalidation contract exists. New backend and Android tests have been added but not run by the assistant.
