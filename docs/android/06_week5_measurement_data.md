# Week 5 — Member 2 Android data layer

The account-scoped Room database now has a version 3-to-4 migration and a measurement table linked to the local child. Measurements use decimal strings and are inserted as `PENDING`. `MeasurementRepository` requires an active `ChildScope` and a child in the selected centre. Recording requires locally recorded consent; this is a staff assertion, not independent consent verification. A pending child may have a local measurement, but the child must be uploaded first before its measurements can be sent.

Manual `syncPending` refreshes centre access, sends the existing stable client UUID to the Week 5 backend and marks a row synced only after a matching response. Failures leave the row pending. `fetch` reads paginated measurements and does not replace pending rows. The current API has no measurement-deletion feed; deletion reconciliation and offline revocation are not implemented. Cached access cannot learn about an access change while offline.

The child list supports local name/client/server-ID search and displays 25 results per page. `ChildRepository.cachedPage` also provides a bounded Room query; the existing screen still holds its current cached list in memory. The Retrofit interface includes child detail and measurement list/create routes. Measurement screens and their ViewModels are not wired here; Student 1's approved UI must invoke this repository, and end-to-end device/backend tests remain necessary.

Room migration, DAO and input-validation tests are included but were not run by the assistant. The backend returns `assessment: null`; this data layer does not invent or calculate growth results. Data at rest, retention and offline authorization policies remain deployment dependencies.
