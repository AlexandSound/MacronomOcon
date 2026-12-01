# Macronomicon

Android meal-planning app built with Kotlin and Jetpack Compose. Manage pantry stock,
find recipes, save favorites, record meals, and receive ingredient expiration reminders.
Supabase provides authentication and persistence; a Supabase Edge Function proxies
Spoonacular recipe and ingredient requests.

## Setup

1. Open the project in Android Studio and sync Gradle.
2. Add the client key to the ignored root `local.properties`, preserving `sdk.dir`:
   ```properties
   SUPABASE_PUBLISHABLE_KEY=sb_publishable_your_key
   ```
3. Follow the [backend setup](supabase/README.md) for migrations, Edge Functions and
   Google sign-in. Keep server secrets out of the Android app.
4. Run on an Android device or emulator (API 24+). Barcode scanning uses Google Play
   services; expiration reminders require notification permission on Android 13+.

**Before using meal recording:** deploy
[`20261130010000_atomic_pantry_meals.sql`](supabase/migrations/20261130010000_atomic_pantry_meals.sql).
Also configure the hosted Supabase password policy to require at least eight characters
with uppercase and lowercase letters, digits and symbols. Local configuration does not update hosted settings.

## Architecture

- **MVVM:** Compose renders ViewModel state and sends events through callbacks.
  ViewModels coordinate loading, validation, persistence and comment workflows.
- **Domain ownership:** `User` owns pantry mutations; `Recipe` owns its composed
  ingredient edits. Meal deductions are planned locally and committed atomically,
  rejecting stale pantry snapshots.
- **Repositories and injection:** `AuthAppContainer` supplies Supabase repositories,
  API clients, barcode scanning and reminders. `MockAppContainer` supports previews
  and tests. Factories create clients and validated pantry items; adapters wrap external APIs.

Pantry recommendations require sufficient unexpired quantities and compatible units,
exclude incomplete recipes, prioritize favorites and respect saved preferences.
Units are matched without guessed conversions. Daily WorkManager reminders use
persisted pantry data and respect account preferences, permissions and sign-out.
Background delivery is best effort.

Custom recipe create/list/find/update operations use Supabase user storage. UUID recipe
IDs route to that storage; provider IDs still route to Spoonacular.

Comment photo uploads use Supabase Storage through `AccountViewModel.publishComment(text,
photoUri = ...)`. Existing image URLs and text-only comments remain supported. The photo
picker/display, storage cleanup, and custom recipe screens remain follow-up work.

## Checks

```sh
./gradlew ktlintCheck :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

Use `./gradlew ktlintFormat` to format Kotlin. With a device or emulator attached,
run `./gradlew :app:connectedDebugAndroidTest` for UI tests. If Java is unavailable on
macOS, prefix Gradle commands with
`JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home'`.

## Status and follow-up

Merge validation passed: 123 unit tests, debug build, ktlint, Android lint (warnings
only), and Android test compilation. SQL regression tests were not rerun for this merge.
PR #9 reports the hosted migration and password policy are deployed; that deployment
was not independently verified here. Real-device notifications and cross-device/concurrent
meal checks remain pending.

See the [Trello implementation review](docs/danny-trello-review.md) for card-level
acceptance checks and the [Deliverable 3 audit](docs/deliverable-3-review.md) for
architecture feedback and remaining requirements, including MFA, login lockout,
photo recognition and other unfinished features.
