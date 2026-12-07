# Macronomicon

An Android cookbook app that helps people cook with what they already have. Users keep a
digital pantry, get recipe recommendations based on its contents, and are reminded before
ingredients expire, so they waste less food and learn to cook along the way.

Main features:

- **Accounts:** email/password or Google sign-in, profile and dietary preferences.
- **Pantry:** add ingredients by barcode scan or search, track quantities and expiration
  dates, remove items, and record meals to deduct the ingredients used.
- **Recipes:** recommendations from pantry ingredients, name search, and saved favorites.
- **Community:** comment on recipes, like other users' comments, and delete your own.
- **Reminders:** daily notifications for ingredients that expire soon.

## Architecture

The app is written in Kotlin with Jetpack Compose and follows **MVVM**.

```
ui/       Compose screens and ViewModels (account, pantry, recipe)
domain/   Model classes (User, Pantry, Recipe, …) and factories
data/     Repositories, API clients, Supabase access, scanner, notifications
di/       AppContainer: creates and injects dependencies
```

- **UI layer:** screens render ViewModel state and send user actions back through
  callbacks. ViewModels handle loading, validation, and errors.
- **Domain layer:** model classes own their own rules. `User` owns its `Pantry`, and changes
  to the pantry go through `User`. `Recipe` owns its ingredient list.
- **Data layer:** repositories hide where data comes from. Supabase provides
  authentication, a Postgres database, and file storage. Recipe and ingredient data come
  from Spoonacular through a Supabase Edge Function, so the Spoonacular API key never
  ships in the app.
- **Dependency injection:** `AuthAppContainer` builds the real repositories and clients
  once per app process. `MockAppContainer` provides in-memory versions for tests.
- **Background work:** WorkManager runs the daily expiration check.

## Running the app

### Requirements

- Android Studio with JDK 17 or later (the bundled JDK works)
- Android SDK Platform 37 (compile and target SDK); install it from Android Studio's SDK Manager if Gradle sync asks for it
- An Android device or emulator running Android 7.0 (API 24) or later. Barcode scanning
  needs Google Play services, so use a "Google Play" emulator image.

### Steps

1. Clone the repository and open it in Android Studio. Let Gradle sync.
2. Add the Supabase publishable key to `local.properties` in the project root (this file
   is not committed). Keep the existing `sdk.dir` line:
   ```properties
   SUPABASE_PUBLISHABLE_KEY=sb_publishable_your_key
   ```
   Without a key the app still builds, but sign-in is disabled.
3. Select a device or emulator and click **Run**.

To set up your own backend (database migrations, Edge Functions, and Google sign-in), see
the [Supabase guide](supabase/README.md).

### Tests and checks

```sh
./gradlew ktlintCheck testDebugUnitTest assembleDebug lintDebug
```

- `./gradlew ktlintFormat` fixes Kotlin formatting.
- `./gradlew connectedDebugAndroidTest` runs the UI tests on an attached device or emulator.
- If `java` isn't found on macOS, use Android Studio's bundled JDK:
  `export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`
