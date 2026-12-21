# CLAUDE.md

This file provides guidance to Claude Code when working with code in this repository.

## Task Workflow (mandatory)

Execute every task per [docs/WORKFLOW.md](docs/WORKFLOW.md) (plan+grill → Linear → feature branch → TDD → gate → evidence page → 3 review agents, at most 3 rounds → PR marked Read or Evidence → self-score). Task detection is Claude's job: when a request is ticket-sized, the FIRST action is plan mode — never code first — and the task ends at the self-score, not the PR. Escape hatch: trivial one-liners skip the ceremony (call it out and just do it). Models per phase (always the latest version of the tier): planning/alignment and verification of review findings on **Fable**, implementation on **Opus** (escalate to Fable when stuck or the plan is wrong), review agents on **Sonnet** (pass the model explicitly). Implementation stays in the main session, never delegated to an agent; JD switches models manually with `/model`. Tickets live in **Linear** (Android client tickets; Jira/`[AND-XXX]` temporarily not in use).

## Build Commands

`:app-games` uses three flavor dimensions — `brand` (`aptoideGames` / `vanilla`) × `distribution` (`direct` / `gplay`) × `mode` (`dev` / `prod`). Variant names combine them in that order, e.g. `aptoideGamesDirectDevDebug`, `vanillaDirectProdRelease`. `vanilla` × `gplay` is disabled: only Aptoide Games is published on Google Play.

```bash
# Legacy Vanilla (:app)
./gradlew app:assembleDevDebug
./gradlew app:assembleProdRelease

# Aptoide Games (modern, :app-games — brand=aptoideGames)
./gradlew :app-games:assembleAptoideGamesDirectDevDebug
./gradlew :app-games:assembleAptoideGamesDirectProdRelease

# Aptoide Games for Google Play (distribution=gplay)
./gradlew :app-games:assembleAptoideGamesGplayDevDebug
./gradlew :app-games:assembleAptoideGamesGplayProdRelease

# Aptoide V10 / Vanilla (modern, :app-games — brand=vanilla)
./gradlew :app-games:assembleVanillaDirectDevDebug
./gradlew :app-games:assembleVanillaDirectProdRelease

# Run all unit tests
./gradlew test

# Run tests for a specific module
./gradlew :feature_search:test

# Run a single test class
./gradlew :feature_search:test --tests "com.example.MyTest"

# Lint check
./gradlew lint

# Clean build
./gradlew clean
```

Google Play build properties (`distribution=gplay` only):

- `-PnewServices=false` — read the catalog from v7 instead of the device API (`BuildConfig.NEW_SERVICES_ENABLED`, on by default); this is the rollback build.
- `-PnewServicesEnv=prod` — point a dev build at the production device API (`BuildConfig.DEVICE_API_DOMAIN`). The dev services hold no Google Play catalog tokens, so inline installs can only be exercised against production.

## Architecture Overview

This is a **multi-module Android app** using **Clean Architecture with MVVM** and **Jetpack Compose**.

### Module Types

- **`:app`** - Aptoide Vanilla (flavors: `dev`, `prod`)
- **`:app-games`** - Aptoide Games
- **`:app-dt`** - Digital Turbine GamesHub (variant of Aptoide Games)
- **Feature modules** (`:feature_search`, `:feature_apps`, `:feature_appview`, etc.)
- **Core modules** (`:aptoide-network`, `:aptoide-installer`, `:aptoide-ui`)
- **`:payments:*`** - Payment system submodules

### Feature Module Structure

Feature modules with UI follow this package structure:
```
feature_xxx/
  data/           # Repository implementations, network services, mappers
  di/             # Hilt modules (RepositoryModule, UseCaseModule)
  domain/         # Use cases, domain models, repository interfaces
  presentation/   # ViewModels, Compose UI, UI state classes
```

**Not all feature modules have UI.** Some are data/domain-only (e.g., `feature-bonus`, `feature_campaigns`). When multiple product variants need different UIs for the same domain logic, the UI lives in product modules instead:

```
app-games/src/main/java/.../feature_apps/presentation/  # UI for app-games
app-dt/src/main/java/.../feature_apps/presentation/     # UI for app-dt (reuses patterns)
```

This allows `:app-dt` (GamesHub) and `:app-games` (Aptoide Games) to share domain logic from feature modules while customizing their UI independently.

### Key Patterns

- **Dependency Injection**: Hilt with `@HiltViewModel` for ViewModels
- **UI**: Jetpack Compose with Material Design
- **State Management**: `StateFlow` / `MutableStateFlow` with sealed classes for UI state
- **Async**: Kotlin Coroutines and Flow
- **Network**: Retrofit + OkHttp with custom interceptors
- **Database**: Room (schema version 106, name: `aptoide.db`)
- **Navigation**: Navigation Compose with Hilt integration

## Gradle Convention Plugins

Custom plugins in `build-logic/convention/` auto-configure modules:

- **`android-module`** - Base Android config (SDK versions, signing, ProGuard)
- **`composable`** - Enables Compose with all required dependencies
- **`hilt`** - Sets up Hilt + KSP
- **`tests`** - Configures JUnit 5 with test module dependencies

Apply in module's `build.gradle.kts`:
```kotlin
plugins {
    id("android-module")
    id("composable")
    id("hilt")
    id("tests")
}
```

## Code Style

- **2-space indentation** (defined in `codestyle/SquareAndroid.xml`)
- **100-character line limit**
- Java 17 source/target compatibility

## Testing

- **JUnit 5** for unit tests
- **Turbine** for Flow testing
- **Coroutines Test** for suspend function testing
- Shared test dependencies in `:test` module

## Key SDK Versions

- Compile/Target SDK: 35
- Min SDK: 26
- Kotlin: 2.1.10
- Compose: 1.8.1
- Hilt: 2.55
- Room: 2.7.1

## App Variants

| Module | Brand flavor | App ID | Description |
|--------|--------------|--------|-------------|
| `:app` | — | `cm.aptoide.pt.v10` | Aptoide Vanilla (legacy, frozen) |
| `:app-games` | `aptoideGames` | `com.aptoide.android.aptoidegames` | Aptoide Games (`direct`, and `gplay` for Google Play) |
| `:app-games` | `vanilla` | `cm.aptoide.pt` | Aptoide V10 (Vanilla, modern) |
| `:app-dt` | — | `com.dti.hub` | Digital Turbine GamesHub (planned, separate module) |

### Verifying Brand Flavor Changes

Any change in `:app-games/src/main/` is shared between **both** brand flavors (`aptoideGames` and `vanilla`) and **both** distributions (`direct` and `gplay`). Source-set–specific code lives in `src/aptoideGames/` or `src/vanilla/` and only affects that flavor.

**When you change shared code, verify both flavors on-device.** Never claim "done" after testing just one — silently breaking the other flavor is the most common regression in this module.

- Build + install both: `./gradlew :app-games:installVanillaDirectDevDebug :app-games:installAptoideGamesDirectDevDebug` (`-P` env props as needed).
- Launch each and screenshot the affected surface side-by-side.
- Vanilla pkg: `cm.aptoide.pt.dev`. AG pkg: `com.aptoide.android.aptoidegames.dev`. Activity: `com.aptoide.android.aptoidegames.MainActivity` for both.

**Always-test-both applies to**:
- Shared composables / drawables / theme tokens
- Shared DI providers, repositories, network code, navigation
- Anything reading `BuildConfig.FLAVOR_brand`, `MARKET_NAME`, `DEEP_LINK_SCHEMA`, or any other brand-dependent BuildConfig field — especially when intentionally branching on flavor, also confirm the non-targeted flavor is *unchanged*.

**Skip the second flavor only when** the change is physically in `src/<flavor>/…` and the diff cannot reach the other source set.

**Distribution source sets**: `src/direct/` and `src/gplay/` follow the same rule. `src/gplay/` only ever compiles into Aptoide Games for Google Play, so a change there cannot reach vanilla or the direct builds.

For non-visual artifacts (e.g. the per-flavor User-Agent), there's no debug HTTP header-logging interceptor — verify by adding a temporary `Log.d` in the header builder/interceptor, capture via `adb logcat`, then revert.

**Brand divergence via source sets**: prefer per-source-set files over `if (BuildConfig.FLAVOR_brand == "vanilla")` branches, especially for icons/drawables/config. Define the same symbol in both `src/vanilla/` and `src/aptoideGames/`. Examples: `theme/AptoidePalette.kt`, `drawables/icons/BonusIconBrand.kt`, `di/WidgetsConfig.kt` (`WIDGETS_URL_PATH`), `network/UserAgentBrand.kt` (`USER_AGENT_BRAND`).

## Common Patterns & Conventions

### Commit Messages

Every commit message carries the **Linear** ticket ID (see [docs/WORKFLOW.md](docs/WORKFLOW.md) §3). The Jira `[AND-XXX] Short description` prefix is temporarily not in use — historical commits keep it, new work does not add it.

Commits end with the `Co-Authored-By: Claude …` trailer only — no "Claude-Session:" links and no "Generated with Claude Code" footers, on commits or PR bodies.

### String Resources

- **Client-side strings**: use `stringResource(R.string.xxx)` — never hardcode user-facing text
- **Naming**: snake_case with feature prefix: `{feature}_{component}_{property}` (e.g., `appview_info_version_name_title`, `post_install_sponsored_label`)
- **Server-provided strings**: use `"text".translateOrKeep(LocalContext.current)`

### Theming & Brand Colors

**Never hardcode `Color(0x…)` / `Color.White` / `Color.Black` in UI** — PRs get rejected for it. And don't "fix" a literal by blindly reverting to `Palette.Black`/`Palette.White`: those **invert** in Vanilla's light theme (`Palette.Black`→white, `Palette.White`→dark), which is live via `isSystemInDarkTheme()`. Pick the right tool by intent:

| Need | Use | Behaviour |
|------|-----|-----------|
| Brand accent | `Palette.Primary` | lime in `aptoideGames`, orange in `vanilla`; does NOT invert |
| Adapts to light/dark (icon/text on the screen background) | `Palette.Black` / `Palette.White` | theme-adaptive; **invert** in vanilla light |
| Fixed color regardless of theme (text/icons on `Palette.Primary`, AppCoins gift outlines, labels/overlays on images) | `FixedColors` (`theme/FixedColors.kt`: `Dark`, `White`, `Scrim`, `VanillaOrange`, `VanillaGiftGold`) | theme-invariant; plain object, also usable from non-composable code |

- **`Palette` is `@Composable`** — it can't be called from `ImageVector`/`PathBuilder`/`Notification` builders. Pattern: the builder takes a `Color` param; the composable call-site resolves `Palette.X`/`FixedColors.X` and passes it down (see `getLeftArrow`, `getBonusIconRight`, `levelUpBackgroundColor`+`getLevelUpBackground`, `tierCoinColors`+`getTierCoinIcon`). Do **not** reference `DarkPalette`/`LightPalette` directly as a workaround.
- **`Icon(tint = …)` overrides the vector's own fills** — the whole ImageVector renders in the tint color. Use `Image` to keep a vector's internal colors.
- Recolor AG-lime (`0xFFC8ED4F`) elements for Vanilla by routing them through `Palette.Primary`, not a new literal.

### AppCoins Billing Indicator

Any app card showing an icon must include the gift overlay for apps with `app.isAppCoins`:
```kotlin
Box(contentAlignment = Alignment.TopEnd) {
  AppIconWProgress(app = app, ...)
  if (app.isAppCoins) {
    Image(
      imageVector = getBonusIconRight(
        iconColor = Palette.Primary,
        outlineColor = FixedColors.Dark, // theme-invariant; Palette.Black would invert to white in vanilla light
        backgroundColor = Palette.Secondary
      ),
      contentDescription = null,
      modifier = Modifier.size(32.dp),
    )
  }
}
```
Reference implementations: `AppItems.kt`, `AppGridView.kt`, `CarouselAppView.kt`

### RTB / Analytics Wrappers

- RTB placements must be wrapped in `OverrideAnalyticsBundleMeta` + `WithUTM`
- `rememberRTBApps(tag, salt)` uses `salt` as a ViewModel key — the salt **must** be stable across recompositions (wrap in `remember {}` if computed)

### Import Ordering

Alphabetical within package groups (enforced by code style)
