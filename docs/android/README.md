# Android data and offline foundations (Week 1 - Student 2)

This folder records Student 2's Week 1 architecture work for the Android data and offline layer.
It complements, rather than duplicates, the user-facing requirements in
[`docs/ux/04_offline_requirements.md`](../ux/04_offline_requirements.md).

| Document | Purpose |
|---|---|
| [Offline sync strategy](01_offline_sync_strategy.md) | Outbox, delta pull, retry, conflict, and security proposal |
| [Data-layer architecture](02_data_layer_architecture.md) | Room/Retrofit/repository boundaries, interfaces, and device assumptions |

## Status

These are proposed Week 1 decisions. The following must be agreed in Week 2 before a Room schema
or sync engine is implemented: the OpenAPI sync contract (S3), server model/audit fields (S4),
and the authoritative/offline calculation boundary (S5). There is no Android project in the
repository yet; therefore this work adds no Gradle configuration, dependencies, Kotlin sources,
or generated schema files.
