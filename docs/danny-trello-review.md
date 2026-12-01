# Danny's Trello review and implementation

Reviewed November 29, 2026 against the [Macronomicon board](https://trello.com/b/ivMCANVT/macronomicon),
updated main (`f4da8c3`) and the Deliverable 3 architecture changes in this working tree.
All 18 visible cards whose titles include Danny were inspected. The board was subsequently
updated: all six active Danny cards are in Testing, #35 was renamed, and stale descriptions
on seven completed cards were corrected. The assessment below records the review and
implementation rationale; it does not claim live deployment.

## Open/testing cards

| Card | Assessment and proposed update | Work implemented |
| --- | --- | --- |
| [#35 Persist pantry](https://trello.com/c/GFXHWVvf) | The in-memory replacement description is obsolete. Persistence already exists through AccountRepository. Keep the remaining atomic-meal scope; rename to “Atomic pantry meal commits and cross-device verification.” | Added commitMeal repository contract, one RPC transaction, snapshot conflict checks and owner-only access. PantryViewModel plans with User.recordMeal, commits once, then applies returned inventory through User.replacePantryItems. Pantry reload now reads persisted items. |
| [#15 Manual pantry entry](https://trello.com/c/jUyeaJPP) | Already implemented and marked complete, despite being in In Progress. Remove the “persistence missing” claim and move to device acceptance/testing or Completed after verification. | Kept search/select/confirm persistence; strengthened input validation under #53. |
| [#19 Recommend using available ingredients](https://trello.com/c/t28Nbhkz) | Keep in Testing with revised acceptance criteria. Dietary/cuisine propagation was already implemented. | Added explicit “Recommend recipe from pantry” action, full unexpired quantity/unit sufficiency filtering, incomplete-requirement exclusion, favorite priority, and tools display. |
| [#20 Expiration notification](https://trello.com/c/4zrRqjSE) | Still necessary; this is the user-facing acceptance card for #40, not a second independent implementation. Move to Testing after deployment/device verification. | Daily reminder reads persisted account/pantry, includes positive stock expiring today/tomorrow, honors preference and Android permission, and avoids duplicate item/date notifications within a day. |
| [#40 WorkManager/channel/permission](https://trello.com/c/ZtkgaLL6) | Still necessary; infrastructure implementation for #20. Existing dependency and manifest permission were retained. | Added unique daily network-constrained WorkManager job, bounded retries, notification channel, Android 13+ runtime request, per-account delivery ledger, and cancellation on sign-out/deletion/disabled preference. |
| [#53 Ingredient string validation](https://trello.com/c/ZxCnwup2) | Still useful, but basic positive/finite quantity and shelf-life validation already existed. Scope should specify malformed/oversized input and feedback. | Added bounded printable search text (100 chars), barcode length/digits, decimal-only finite positive quantity, integer shelf-life, bounded unit text (30 chars), control-character rejection and useful UI feedback. |

## Completed cards

| Card | Assessment / changes needed |
| --- | --- |
| [#8 Create Account](https://trello.com/c/aEiPSkXt) | Keep completed for the functional path. Implemented the noted password-composition gap in signup and password-change UI/ViewModel/repository plus local Supabase config. Apply the same policy to the hosted project; client checks alone are insufficient. |
| [#9 Log in](https://trello.com/c/pPSVOoTW) | Keep completed for ordinary email/Google login. Optional MFA and account-wide five-attempt/15-minute lockout remain separate security work; this implementation does not claim to complete those NFRs. |
| [#10 Log out](https://trello.com/c/xSL7Gxi9) | Keep completed. Update text: session state is cleared, persistent pantry/comments remain on the server. Reminder work and visible reminder are now canceled too. |
| [#21 Retrieve Recipe](https://trello.com/c/4OLFN9XG) | Keep completed. Tools are now displayed in addition to ingredients/instructions; missing provider tools are explicitly labeled. |
| [#22 Favorite](https://trello.com/c/WkLnOZWP) | Keep completed after regression verification. The documented missing favorite-priority ranking is now implemented for full-pantry recommendations. |
| [#23 Unfavorite](https://trello.com/c/oi6D0hLE) | Keep completed. Removing favorite status now also removes its recommendation priority; recommendations refresh after the toggle. |
| [#25 Name search](https://trello.com/c/a5iCRZnW) | Keep completed. Name search intentionally remains a broader search; full-pantry eligibility applies to the pantry recommendation flow. |
| [#36 Auth/AccountRepository](https://trello.com/c/ORPLtHYu) | Keep completed. Remove stale claim that account deletion throws: deletion is implemented. Retain separate MFA follow-up. Pantry persistence stays on AccountRepository under the revised architecture. |
| [#37 Auth screens/navigation](https://trello.com/c/WJ7s0COn) | Keep completed. OTP/MFA remains a separate scope, not an ordinary-login blocker. |
| [#38 Recipe/ingredient clients](https://trello.com/c/N2cKlYOk) | Keep completed. Retain the SRS provider-documentation correction (Spoonacular barcode lookup, not Open Food Facts). Mapper now flags incomplete requirements for safe pantry matching. |
| [#39 Barcode scanning](https://trello.com/c/iATYEYah) | Keep completed for barcodes. Ingredient-photo recognition is a different feature and remains unimplemented; do not reopen this as a CameraX rewrite. |
| [#46 Backend/proxy](https://trello.com/c/5ZP3ZIwG) | Keep completed for existing infrastructure. Remove stale “no comments table” claim. Add deployment/verification of the new pantry RPC migration. Sharing remains separate work. |

## Architecture and behavior

- User owns pantry mutations, including replacing a validated snapshot. Pantry does
  allocation/expiration calculations. The ViewModel controls loading, validation and
  persistence; AccountRepository commits the planned result atomically.
- `commit_pantry_meal` uses invoker security and `auth.uid()` with existing RLS. It locks
  current owner rows, compares IDs/quantities/ingredient IDs/units/expiration dates,
  allows only reductions/removals, and returns the current owner's rows. A stale or
  repeated deduction fails without partially updating inventory. A concurrently inserted
  unrelated item is not deleted. No client-supplied owner ID is trusted.
- RecipeRepository obtains provider candidates, removes blocked/unmakeable/incomplete
  recipes, then sorts favorites first while retaining provider order within each group.
  It does not invent unit conversions. The API's bounded candidate set can yield an empty
  eligible result even when other recipes exist outside that set.
- AccountViewModel synchronizes the injected PantryReminders service after resolved
  account/pref changes; it does not clear existing delivery history during an unresolved
  startup state. Worker reads fresh persisted data. It checks account identity again
  before delivery through the local active-account guard.
- WorkManager timing is best effort, not an exact daily alarm. Offline/Doze restrictions
  can delay delivery. Permission denial is explained, and the preference remains stored;
  Android settings can re-enable delivery. The automatic permission prompt is attempted
  at most once per account on this installation. One summary notification identifies
  due ingredients; tapping it opens the app.

## Deployment and acceptance

1. Done November 29, 2026: `supabase/migrations/20261130010000_atomic_pantry_meals.sql` is
   applied to the hosted project and recorded in its migration history. `commit_pantry_meal`
   is executable by `authenticated` only and runs as security invoker.
2. Done: the hosted Supabase password policy is minimum 8 characters and
   `lower_upper_letters_digits_symbols`, matching the repository config (confirmed
   November 29, 2026). Verify reset flows use the same policy.
3. Run `supabase/tests/pantry_meals.sql` on a disposable migrated Supabase database.
   It checks stale snapshots, duplicate retry, increases/foreign IDs, rollback on write
   failure, successful deduction and owner isolation.
4. On Android 13+, allow then deny notifications; verify one prompt, visible due-item
   names, no same-day duplicate on app restart, no alert for expired/empty stock, and no
   alert after disabling/sign-out/account switching. Also test API 29–32 channel behavior.
5. Verify pantry add/reload and a meal from a second device. Simultaneous/stale meal
   commits must fail safely; reload and retry after a conflict. Test real notification
   timing under background restrictions and loss of connectivity.

## Validation performed

- Android unit tests cover recipe eligibility/ranking, validation, notification due-item
  selection, disabled/signed-out/mismatched account behavior, scheduling lifecycle, and
  atomic commit success/failure without local partial deductions.
- The initial schema, new migration and `pantry_meals.sql` ran successfully in a temporary
  PGlite PostgreSQL runtime with simulated Supabase auth roles/identity. This validates
  SQL behavior and RLS, not multi-connection concurrency or a deployed Supabase instance.
- All 91 unit tests passed, along with debug assembly and Android lint. Kotlin formatting
  checks are included in final verification.
- No emulator/device was attached. Notification rendering/permission prompts and live
  cross-device/backend acceptance remain unverified. No hosted project settings were changed.

Implementation references: [Android unique/periodic work](https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/manage-work),
[Supabase database function security](https://supabase.com/docs/guides/database/functions),
[PGlite test runtime](https://pglite.dev/docs/).
