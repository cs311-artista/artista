<!-- Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com> -->
# AGENTS.md

Durable rules for any AI agent working in this repository. Read this before acting.
Writing them down also helps the human team agree on how we build.

## The app

A Kotlin/Android Artista app (`com.artista.artista`), built with an **MVVM** architecture: users discover
artworks around them on a map, save artworks and favourite artists, and share them with friends.

- **Architecture diagram**: [`resources/architecture_v3.png`](resources/architecture_v3.png) shows the modules
  and how they interact. The [Application Architectural Design](https://github.com/cs311-artista/artista/wiki/Application-Architectural-Design)
  wiki page explains it.
- Source root: `app/src/main/java/com/artista/artista/`. Tests mirror the same packages under `app/src/test/`
  (unit and Robolectric) and `app/src/androidTest/` (instrumented). Fakes shared by both test sets
  (`FakeAuthRepository`, `FakeSavedArtworksRepository`, ...) live in `app/src/sharedTest/`: reuse them before writing new ones.

## Repository map

Use this index to find what already exists before creating anything. Keep it up to date when you add,
move or remove a package.

Root files:

- `MainActivity.kt`: the app entry point and the navigation host that wires every screen to its ViewModel.
- `resources/C.kt`: app-wide constants ("like `R`, but `C`"): notification channels, geofence radius, test tags.

`model/` (data and repositories, no Android UI):

- `artist/`: the `Artist` model, artist search (`RemoteArtistRepository`) and the user's favourite artists (`SavedArtistsRepository`).
- `artwork/`: the `Artwork` model and filters, remote artwork search, Wikidata metadata (`WikiDataRepository`), the user's saved artworks (`SavedArtworksRepository`), image loading.
- `authentication/`: sign-in and the current user (`AuthRepository`, Firebase implementation).
- `error/`: `AppException`, the app's typed errors, and the translation of Firestore exceptions into them.
- `friend/`: friend relations and friend codes (`FriendRepository`).
- `geofence/`: geofences around artworks and the receivers that react to them (nearby-artwork alerts).
- `location/`: the user's current location (`UserLocationProvider`).
- `map/`: coordinates, locations and reverse geocoding into addresses (`AddressRepository`).
- `notifications/`: per-artwork nearby notifications: turning them on or off (`ArtworkNotificationManager`), the device cache of notifying artworks, channels and posting notifications.
- `user/`: the `User` profile and preferences (`UserRepository`), username validation and cache.
- `walking/`: walking routes between two coordinates (`WalkingRouteRepository`).

`ui/` (screens, their ViewModels and composables):

- `artwork/`: the artwork detail screen, the saved artworks screen, and artwork cards, tiles and filters.
- `authentication/`: the sign-in screen and Google credential handling.
- `components/`: **shared composables** reused by several screens (`ArtistCard`, `ImageTile`, `RemoteImage`).
- `error/`: `launchCatching` and `toMessageRes`, the shared error handling for ViewModels.
- `friend/`: the friend list screen (search by friend code, add and remove friends), `FriendCard`, and a friend's profile screen (their favourite artists and saved artworks).
- `location/`: location and background-location permission checks.
- `map/`: the map screen, its markers, walking routes and Google Maps navigation.
- `navigation/`: navigation actions, the bottom navigation menu and the back button.
- `overview/`: the home screen listing nearby and saved artworks.
- `permission/`: the screen that explains and requests the location permission.
- `preferences/`: the favourite artists screen.
- `profile/`: the current user's profile screen and profile picture picker.
- `search/`: the search screen (saved, nearby and Wikidata suggestions).
- `shared/`: **legacy** map helpers (`ArtworkMarker`, `CameraAnimation`). Put new shared composables in `components/`.
- `theme/`: colors, dimensions, typography and palettes.

## Starting a feature

Build on what exists instead of writing it again:

1. **Read the spec.** Specs live in the **GitHub issue** of the feature: its description and acceptance
   criteria are the source of truth for what to build. Read it (`gh issue view <number>`) or ask the developer
   to paste it. If no issue was given, ask for one before coding instead of guessing the intent.
2. **Read the architecture diagram** (`resources/architecture_v3.png`) to see where the feature fits.
3. **Check the repository map** above for an existing package, repository, ViewModel or composable that
   already covers part of the feature, and read it.
4. **Only create something new when nothing existing fits.** Extend the feature's existing package rather
   than opening a sibling one (e.g. no `ui/artworks/` next to `ui/artwork/`).

## Code conventions

These conventions are used everywhere in the code; follow them in new code.

- **MVVM**: ViewModels never receive a concrete implementation: they depend on repository interfaces.
- **Repository pattern**: each data source is a set of classes in its `model/` package:
  - `XRepository`: the interface that ViewModels depend on;
  - `XRepositoryFirestore` (or `XRepositoryRemote` for a web API): the real implementation;
  - `XRepositoryLocal`: an in-memory implementation that behaves like the real one, used in tests,
    previews and demos;
  - `XRepositoryProvider`: an `object` holding the single instance the app uses, so every screen shares it.
- **ViewModel creation**: each ViewModel exposes its own factory in a `companion object`, as
  `fun provideFactory(...): ViewModelProvider.Factory`, taking the repository interfaces it needs.
  The navigation host passes the providers' repositories in; tests pass `…Local` ones or the fakes from `sharedTest/`.
- **Error handling**:
  - repositories throw an `AppException` (`model/error/`), translating the raw exceptions they receive;
  - ViewModels launch work with `launchCatching` (`ui/error/LaunchCatching.kt`) instead of writing try/catch;
  - the UI turns the error into a message with `toMessageRes()` (`ui/error/ErrorMessages.kt`).
- **Shared composables** go in `ui/components/`. Composables used by a single feature stay in that feature's package.
- **Dimensions and colors**: declare them in `ui/theme/Dimensions.kt` and `ui/theme/Color.kt`, and use those
  instead of hardcoding values in screens.
- **Test tags** are declared in a `…TestTags` object next to the screen they belong to.

## Language and documentation

- **Everything is in English**: code, identifiers, comments, KDoc, test names, commit messages, PR descriptions.
- Every public class and function gets a **KDoc** comment describing what it does, its parameters and its return value. Constants, properties and one-line functions whose name says everything may skip it:

```kotlin
/**
 * Computes the total price of an order line.
 * 
 * @param price unit price of the product
 * @param quantity number of units
 * @return the total price
 * @author the one writing
 */
fun calculateTotal(price: Double, quantity: Int): Double = price * quantity
```

- Use `@param` for each parameter, `@author` with the GitHub ID of the author, `@return` when the function returns something, and `@throws` when it can throw.
- Comments explain **why**, not what the code already says.

## Branches

Format: `<type>/<short-description>`

- `<type>` is one of the commit types below (`feat`, `fix`, `refactor`, `test`, `docs`, `ci`, `chore`, ...).
- `<short-description>` is brief, lowercase and hyphen-separated.
- Do not put the issue number in the branch name; it goes in the PR and in commit footers.

Examples: `feat/login-screen`, `fix/location-permission-crash`, `refactor/repository-layer`.

## Commits

Commits are made by humans. We follow **Conventional Commits**:

```
<type>[optional scope]: <description>

[optional body]

[optional footer(s)]
```

| Type       | Use for                                                 |
|------------|---------------------------------------------------------|
| `feat`     | A new feature                                           |
| `fix`      | A bug fix                                               |
| `refactor` | Code change that neither fixes a bug nor adds a feature |
| `test`     | Adding or updating tests                                |
| `docs`     | Documentation only (README, wiki, comments)             |
| `style`    | Formatting changes with no logic change                 |
| `build`    | Build system or dependency changes                      |
| `ci`       | CI configuration changes                                |
| `chore`    | Other maintenance tasks                                 |

- Description in the **imperative mood**, **lowercase**, **no trailing period** (`add`, not `Added`).
- Be descriptive: say what changed, and avoid generic messages like `fix` or `update`.
- First line **at most 72 characters**.
- Optional scope names the affected area: `feat(auth): add google sign-in`.
- Use the body, after a blank line, to explain **why** when it isn't obvious, wrapped at 72 characters.
- Breaking changes: `!` after the type/scope (`feat(api)!: ...`) plus a `BREAKING CHANGE:` footer.
- Keep commits **focused and small**; never mix unrelated changes. Push regularly.
- Stage only the files you changed; never `git add .` or `git add -A` (it can pull in local config like `local.properties`).
- **Acknowledge your contributors**: an AI agent is a contributor, so credit it with a `Co-authored-by:` footer in the commit message and a `Co-authored-by:` comment at the top of each file it created or modified.

## Testing and TDD

- **Tests are required; TDD is encouraged**: writing them before the implementation is recommended, not mandatory.
- **All new code comes with tests**, in the **same PR** as the feature.
- **UI tests identify elements by test tags** (`Modifier.testTag(...)`), never by pixel positions or screen coordinates.
- Keep **one `@Preview` per screen**, showing its main state. Previews are tested like the rest of the code.
- Read failing tests carefully and iterate until they pass.

## Definition of done

- The feature works and matches the acceptance criteria of its issue.
- Tests are written and included in the PR.
- `./gradlew check` is green (unit tests + lint) and `./gradlew ktfmtCheck` passes (formatting).
- Features covered by instrumented tests (under `androidTest/`) also pass `./gradlew connectedDebugAndroidTest`, with an Android emulator and the Firebase emulator running.
  These tests take a long time, so the agent asks once per session whether to run them itself or leave them to the developer.
- **CI passes** on the PR. CI runs after pushing, so the rule is "green before merging", not "green before pushing".
- The PR links its issue and has at least one accepting review.

## How to work

- Make one **bounded, reviewable** change per PR. If it sprawls across unrelated files, split it.
- Read the failing tests carefully and iterate until `./gradlew check` passes.

## No dead code

Dead code confuses the next agent and the reviewers, and lowers code quality.

- **Delete what you replace**: when new code supersedes a class, function or composable, remove the old one
  and its tests in the same PR.
- Leave **no unused** classes, functions, parameters, imports, resources or test tags behind.
- Never merge **stubs that throw** (`TODO()`, `NotImplementedError`) or placeholder implementations.
- No commented-out code: git history keeps the old version.

## Agent boundaries

The agent **only writes code and tests**, and may run local builds and tests (`./gradlew ...`) to check its work. Everything that touches the repository history or the team's process stays **human**. The agent never:

- commits, pushes, force-pushes or rewrites git history;
- creates, switches or deletes branches;
- opens, reviews, approves or merges Pull Requests;
- creates, edits, assigns or closes GitHub Issues, or moves cards on the Scrum Board;
- changes CI configuration, repository settings or secrets.

When its work is done, the agent stops and summarizes the changed files. It may **suggest** a commit message following the conventions above; a human decides whether to use it.

## The role of the Developer

You provide the goal, the context, the acceptance criteria and the permissions. The agent plans, acts and observes. **You review the diff, and you own every line you submit.** "The agent wrote it" is not a defense.
