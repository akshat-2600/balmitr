# Week 2 design tokens and Compose component plan — draft

These are proposed starting values for Week 3 implementation, subject to visual, accessibility and Hindi-language review. No Compose code or Figma library is implemented.

## Tokens

| Category | Token | Proposed value / usage |
|---|---|---|
| Colour | `background` / `surface` | `#FFFFFF` / `#F5F7F6` |
| Colour | `onSurface` / `primary` | `#17211C` / `#155E3B`; text/icons must be contrast-tested on their actual background. |
| Colour | `onPrimary` | `#FFFFFF` on primary. |
| Colour | `error` / `onError` | `#B3261E` / `#FFFFFF`; pair with error text and icon, never colour alone. |
| Colour | status | Use semantic labels (pending, synced, needs attention); final status palette requires contrast and domain review. |
| Type | `body` / `label` | 16sp / 14sp starting sizes; allow system font scaling. |
| Type | `title` / `headline` | 20sp / 24sp starting sizes, with flexible line height. |
| Spacing | scale | 4, 8, 12, 16, 24, 32 dp; 16 dp default screen inset. |
| Shape | card / field | 12 dp / 8 dp corner radius as a starting point. |
| Interaction | touch target | At least 48 × 48 dp; visible focus and pressed states. |

Do not fix text to a single line or fixed-height container. Support Devanagari glyphs, longer Hindi labels, large font scales, wrapping and bidirectional-safe layout. Confirm font coverage and translations with a native speaker; do not claim accessibility compliance without device testing.

## Reusable component plan

| Component | Contract / states | Used by |
|---|---|---|
| App scaffold/top bar | Title, back action, optional centre and sync status; semantic labels | All screens |
| Text/date/numeric field | Label, required/optional, units, helper, error and disabled states; retain draft | Login, child and measurement forms |
| Primary/secondary button | Enabled, disabled, loading, focused; meaningful action label | Forms and retry |
| Status chip | Text plus icon, semantic status, optional timestamp; no colour-only meaning | Child list, profile, sync |
| Offline banner | Connection state, pending count when known, retry action | AWW flows |
| Child/summary card | Name, authorised summary, last measurement and accessible click target | List/profile |
| Loading/empty/error panel | Explain state, retry/action where appropriate; no confidential debug details | Lists and results |
| Confirmation dialog | Explicit consequence, cancel and confirm actions | Discard draft / future changes |
| Growth chart point and legend | Date/value/status in accessible text; provisional and unavailable states | Future growth history |

Components are presentation-only: ViewModels expose immutable screen state/events; S2 repositories provide data and sync state; backend permissions and services remain authoritative. Use string resources for user-facing copy. Add previews and UI tests after the Android project exists, including long Hindi text, font scaling, focus order, status labels, offline/retry and form errors.
