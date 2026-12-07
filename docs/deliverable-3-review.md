# Deliverable 3 architecture corrections and requirements audit

Reviewed November 29, 2026 against SRS v1.3, Figure 9 and its page-32 feedback,
and updated `main` at `f4da8c3`. This report supersedes the initial inspection of the
older checkout. “Implemented path” means connected source code, not verified deployment
or device acceptance. The supplied PDF is reference material, not proof of completion.

## Subsequent Danny-card implementation

The [Trello follow-up](danny-trello-review.md) implements atomic meal commits, full-pantry
eligibility, favorite ranking, tools display, daily expiration notifications and stronger
input/password validation. The requirement table below records the earlier audit baseline;
consult the follow-up for current implementation and remaining deployment/device checks.

## Architecture changes

| Feedback | Code correction |
| --- | --- |
| Pantry manipulation belongs on User because of composition | User now exposes addPantryItem, removePantryItems, removeExpiredPantryItems and recordMeal. PantryViewModel calls these operations. Pantry's add/remove/deduct helpers are internal. |
| Comment/workflow methods do not belong on the domain User | Loading, publishing, deleting, liking and updating the loaded discussion now reside in AccountViewModel. User holds comment data only. Bookmark workflows remain in RecipeViewModel/repositories; favorite/unfavorite/block helpers were removed from User. |
| Recipe must manipulate its composed RecipeIngredients | Recipe now exposes addIngredient, updateIngredient and removeIngredient, returning updated Recipes. Index-based editing supports repeated ingredients, such as sauce and filling quantities. |

Pantry retains its existing mutable session semantics: User pantry operations return Unit
and update that user's pantry. A shallow `User.copy()` shares that pantry intentionally
for profile refreshes; a meal preview explicitly copies the pantry before deduction.
RecipeIngredient remains a validated value object. Recipe permits an empty draft,
while repository save validation still requires name, ingredients and instructions.

ViewModels coordinate UI state and repository calls; repositories handle persistence.
Domain calculations (expiration, earliest-expiring allocation, unit matching and
all-or-nothing local deductions) remain in Pantry. Comment author checks and likes
retain both client checks and existing server rules. No network work moved into User.
The existing database connection/query abstractions and service factories are preserved.

### Figure 9 revision specification

- Keep User ◆— Pantry (1:1), Pantry ◆— PantryItem (1:0..*), and
  Recipe ◆— RecipeIngredient (1:0..* for drafts).
- Add the four pantry operations above to User; mark Pantry transformation helpers
  internal, retaining its public items/expiration/sufficiency queries.
- Remove loadComments, showComments, publishComment, deleteComment, likeComment,
  favorite, unfavorite, block and isBlocked from User's operation compartment.
- Show comment coordination and `commentsForRecipe(recipeId)` on AccountViewModel.
  Keep User.comments as loaded data, rather than a persistence interface.
- Add `addIngredient(requirement): Recipe`,
  `updateIngredient(index, requirement): Recipe`, and `removeIngredient(index): Recipe`.
  Keep RecipeIngredient → Ingredient as a reference to shared ingredient data.
- Preserve PantryViewModel → AccountRepository for writes and → User for domain changes;
  AccountViewModel → AccountRepository; RecipeViewModel → RecipeRepository.

This updates source architecture and provides precise diagram edits. The submitted PDF
and external Lucid document have not been modified.

## Functional requirements

Code paths below are relative to `app/src/main/java/com/example/macronomocon/`, except
Supabase paths. A method, mock implementation or SQL table alone does not complete a flow.

| SRS | Requirement | Status | Evidence / remaining work |
| --- | --- | --- | --- |
| 3.1.1 | Create account | Implemented path, configuration dependent | AuthForm/AccountViewModel/SupabaseAccountRepository register and load the user. Local config disables email confirmation, allowing automatic login. If deployed confirmation is enabled, verify the confirmation path; no in-app OTP verification is wired. |
| 3.1.2 | Log in | Implemented path | Email/password and Google Supabase flows, session gate and error UI exist. Optional MFA remains absent. |
| 3.1.3 | Log out | Implemented path | Profile action signs out and resets account state. Verify device/session restoration behavior. |
| 3.1.4 | Delete account | Implemented path | Confirmation UI, repository invocation and `supabase/functions/delete-account` exist; FK cascades remove associated rows. Server deletes first, then client clears session (SRS describes logout first). Test failure handling and dependent-data deletion against the deployed backend. |
| 3.1.5 | Update account information | Partial | ProfileDialogs edits name, email, password, restrictions, cuisines and cooking methods. Diet/intolerance/cuisine preferences reach searches. Cooking methods rank search and pantry results (soft preference via CookingMethods; never exclude recipes). Password policy also falls short of the NFR. |
| 3.1.6 | Camera pantry entry | Partial | Google barcode scanning, Spoonacular lookup, fallback search and confirmation exist; stock is persisted. No ingredient-photo recognition. Provider differs from SRS's Open Food Facts dependency. |
| 3.1.7 | Uploaded-photo pantry entry | Missing | No ingredient photo picker/classifier/confirmation flow. |
| 3.1.8 | Manual pantry entry | Implemented path | Search/select ingredient and validate quantity/unit/expiry before saving through AccountRepository. Verify cross-device reloads and provider lookup failure behavior. |
| 3.1.9 | Recipe filters | Partial | RecipeViewModel supports single meal type/difficulty/max time; UI exposes All/Saved/Quick only. Need multi-select categories, time input, clear behavior and exclusion of unknown metadata. |
| 3.1.10 | Remove expired items | Partial | Expired labels and removeExpired VM method exist; no connected bulk action or confirmation UI. Per-item removal is immediate. |
| 3.1.11 | Remove selected pantry items | Partial | VM accepts ID sets, but PantryScreen deletes one immediately. Need selection, multi-remove and confirmation. Multiple server deletes are not atomic. |
| 3.1.12 | Recommend from all available ingredients | Partial | Unexpired pantry ingredients and supported preferences reach the API. Results are not filtered to recipes entirely cookable from current quantities/units. Require sufficiency checks and explicit treatment of incomplete provider requirements. |
| 3.1.13 | Expiration notification | Missing | Saved preference and three-day “use soon” display exist. No one-day notification scheduler/channel/permission/deduplication flow. |
| 3.1.14 | Retrieve recipe | Implemented path | Detail load, name, ingredients and instructions are connected; recipe images are supported. Validate incomplete provider payloads. |
| 3.1.15 | Favorite recipe | Partial | UI toggle and persisted bookmark/title/image exist. Favorites are not prioritized in recommendation ranking. |
| 3.1.16 | Unfavorite recipe | Partial | UI toggle and persistence work; removing recommendation priority depends on the missing ranking behavior. |
| 3.1.17 | Block recipe | Partial | VM/backend block and search exclusion exist, but no block callback/button is connected in RecipeDetailScreen. |
| 3.1.18 | Search recipes by name | Implemented path | RecipesScreen → RecipeViewModel → RecipeRepository → Spoonacular proxy, including supported preferences. |
| 3.1.19 | Recommend selected pantry ingredients | Partial | API/VM accept a list and proxy requests ingredient-match ranking. Pantry UI has no selection/recommend action; the app passes all usable ingredients. |
| 3.1.20 | Publish comment | Implemented | Shared persisted text, photo and photo-only comments. The composer offers the system photo picker (images only) with a removable thumbnail; photos are downscaled, re-encoded and uploaded to the `comment-images` bucket before publishing, and rendered in each comment. |
| 3.1.21 | Delete own comment | Implemented | Client author validation, author-only RLS and deletion UI. Deleting a photo comment also removes its object from the owner's `comment-images` folder (best effort; failures are logged and do not block the delete). |
| 3.1.22 | Like another user's comment | Implemented path | Shared comments, server unique likes, self-like prohibition and disabled/liked UI are present. Confirm migrations/RLS against a second real account. |
| 3.1.23 | Share recipe | Missing | Production createShareLink throws; no share sheet, recipe deep-link routing or public preview. Login callback is not a recipe link. |
| 3.1.24 | Create custom recipe | Missing user flow | VM/validation contract and SQL table exist, but production saveCustom throws and there is no editor/collection flow. Need owner assignment and custom retrieval. |
| 3.1.25 | Edit owned recipe | Missing | No editor or owner-aware update/retrieval workflow. New Recipe operations supply the domain foundation only. |

## Features and risks needing further work

1. **Atomic inventory writes.** PantryViewModel.recordMeal computes a valid local result
   but saves/deletes server rows one at a time. Failure midway or concurrent devices can
   leave partial deductions or overwrite inventory. Add a transactional server operation
   and refresh after conflicts. Local allocation tests do not prove server atomicity.
2. **Recommendation correctness.** Enforce full-pantry sufficiency, implement selected
   ingredient selection/ranking, favorite priority and cooking-method constraints. Expose
   the required multi-select filters. Distinguish missing duration/difficulty/meal type
   from actual zero minutes/easy/dinner; SpoonacularMapper currently supplies defaults.
   It can discard invalid requirements, so incomplete ingredient lists must not be
   treated as proof that a recipe can be cooked. Clarify serving sizes and unit conversions.
3. **Account/security completion.** verifyOtp still throws “MFA is not configured.” Add
   enrollment, verification, disabling and SRS expiry/attempt rules. Account-wide five-failure,
   15-minute lockout is not established by this client. Local Supabase config allows six
   characters with no composition requirements; registration checks eight characters and
   password editing allows six. Align server policies across signup/change/reset with the
   eight-character letter/number/symbol requirement. Deployed policies were not inspected.
4. **Notifications and photos.** Complete the one-day expiration notification flow;
   disabling the preference must cancel scheduled work. Add ingredient camera/gallery
   recognition with confirmation, then comment image upload/render/delete and storage rules.
5. **Custom recipes and sharing.** Implement owned recipe collection/create/edit and
   authorization before adding public preview/share links. The PDF pages 35–36 claim
   custom recipes and image comments are completed; this checkout does not support those
   user flows. It also claims OTP verification that is absent here.
6. **Offline, retry and session behavior.** Persistent pantry loads currently depend on
   the backend; add an offline readable cache. The proxy uses fetch without an explicit
   timeout; test the SRS 10-second failure/retry limit and retained form data. AccountVM
   mergeSession retains the current pantry on profile reload, so define a fresh inventory
   reload for cross-device changes. Test session expiry and account switching during writes.
7. **Measured NFR acceptance.** Measure <4-second searches, resource use and availability.
   Run API 29+ and at least three differing devices/emulators, screen sizes/font scaling,
   rotation and accessibility checks. Confirm cross-device pantry/preferences/bookmarks/
   custom recipes. Inspect deployed TLS and RLS behavior with separate users. Source
   inspection and unit tests alone do not establish these requirements.

## Suggested implementation order

1. Atomic pantry writes, fresh reloads, and confirmed single/bulk removal.
2. Correct recommendations, required filters, selection, blocking UI and favorite ranking.
3. Custom recipe collection/create/edit with owner checks.
4. Account security policy/MFA and notification delivery.
5. Ingredient photo recognition and comment image storage/display/cleanup.
6. Sharing with recipe links and unauthenticated previews.

## Validation

Ownership tests cover User pantry operations, unchanged inventory after failed deductions,
expiration boundaries, selected-lot removal, repeated recipe ingredients and invalid edit
indexes. Comment workflow tests now exercise AccountViewModel for discussion replacement,
author checks, image-only model flow, preserving other readers' likes and account isolation.
Existing domain, repository, mapper and ViewModel tests remain in the Gradle suite.
Live services, instrumented device tests and cross-device acceptance were not run.
