# Argon Architecture & Developer Wiki

Client-side Fabric optimization mod built with Stonecutter across Minecraft `26.x` releases. This document defines durable contracts, registries, UI primitives, and conventions rather than enumerating individual features so it stays accurate as modules are added or removed.

## 1. Layer Architecture

| Layer | Location | Responsibility |
| --- | --- | --- |
| Entrypoint | `dev.qborder.argon.ArgonClient` | Runs bootstrap, registers module configs in `ConfigRegistry`, loads and syncs configs, initializes engines, hooks lifecycle/reload/disconnect/shutdown events. |
| Bootstrap & Paths | `dev.qborder.argon.cfg.ArgonBootstrap`, `ArgonPaths`, `ArgonLog` | Ensures `.argon/` directories exist, loads `UiConfig`, registers features, loads `ConfigStore`. |
| Feature Registry | `dev.qborder.argon.cfg.Feature`, `FeatureRegistry`, `ArgonFeatures` | Defines feature metadata, defaults, categories, apply effects, impact ratings, badges, and optional restart-only mixin ownership. |
| Config Registry & I/O | `dev.qborder.argon.cfg.ConfigRegistry`, `ConfigIO`, `ConfigStore`, `UiConfig` | Single lifecycle registry for module configs plus atomic JSON I/O, backups, and typed getters. |
| Compatibility Layer | `dev.qborder.argon.blockentity.compat.ModCompat` | Central mod-detection and shader/shadow-pass guards shared across modules. |
| Mixin Gatekeeper | `dev.qborder.argon.mixin.ArgonMixinPlugin` | Loads early configs before mixin selection and gates optional/restart-only mixins. |
| Settings UI | `dev.qborder.argon.gui.*` | Kotlin option model, controls, page builder, search, collapse memory, modals, and blur renderer. |
| Translations | `src/main/resources/assets/argon/lang/en_us.json` | Single source for player-facing names, summaries, tooltips, and status strings. |
| Port Attribution | `.ports/` | External source notes only. Never leave source-mod names, packages, or prefixes inside `src/main`. |

## 2. Config Principles

1. **One registry, one lifecycle.** Every module config exposes a `ConfigRegistry.Module` created with `ConfigRegistry.module(id, load, reload, save, resetDefaults, isDirty)` and registers it in `ArgonClient.onInitializeClient()`. Do not invent standalone loaders, save loops, or ad-hoc reset paths.
2. **One I/O helper.** All JSON reads, atomic writes, backups, and clamped/validated getters go through `ConfigIO` (`readObject`, `writeJson`, `writeAtomic`, `moveReplacing`, `backup`, `getBool`, `getInt`, `getIntClamped`, `getChoice`, `getStringList`).
3. **Sync features from configs.** After `ConfigRegistry.loadAll()`, `ArgonFeatures.syncFromConfigs()` pushes persisted enabled flags into registered `Feature` instances via `applyLoaded(...)`.
4. **Early-loaded mixin configs.** Any config read inside `ArgonMixinPlugin.shouldApplyMixin(...)` must be loaded in `ArgonMixinPlugin.onLoad(...)` before mixin selection runs.
5. **Category vs. module storage.**
   - `ConfigStore` persists per-category `Feature` states, profiles, and backups.
   - Module configs persist module-specific tuning options via `ConfigRegistry`.
   - `UiConfig` stores screen appearance, layout, navigation, search placement, inline descriptions, and blur settings.

## 3. Feature Contract

A `Feature` is defined with `Feature.define(id, category)` and registered into `FeatureRegistry` via `.register()`:

- `category`: `Category.GRAPHICS`, `Category.WORLD`, or `Category.MISC`.
- `defaultVal(boolean)`: initial state before user overrides.
- `effect(ApplyEffect)`: `INSTANT`, `RELOAD_CHUNKS`, or `RESTART_GAME`.
- `impact(OptionImpact)`: `LOW`, `MEDIUM`, `HIGH`, `VARIES`, or `NONE`.
- `badge(FeatureBadge)`: `NONE`, `DEV`, `BETA`, `NEW`, `EXP`, or `ERROR` (`NEW` badges obey `UiConfig.shouldShowNewBadge(id)`).
- `onChange(listener)`: bridges live UI toggles to the backing module config flag.
- `mixins(names...)`: **restart-only**. Never attach `.mixins(...)` to `INSTANT` or `RELOAD_CHUNKS` features, because `ArgonMixinPlugin` skips loading mixins whose owning feature starts disabled and prevents live toggling until restart.

## 4. Settings UI System

### Page Construction

`ArgonPages.createAll()` builds one `OptionPage` per `Category` and groups options under broad sections (`rendering`, `chunks`, `simulation`, `general`). Avoid creating a dedicated top-level group for a single feature.

- **Auto-generated rows:** any `Feature` not listed in `customIds` becomes a standard boolean row using `feature.nameKey()`, `feature.summaryKey()`, and `feature.descKey()`.
- **Custom expandable rows:** build them via `featureOption(...)` with child controls and/or `Option.subSection(...)`. **Always add the feature's `id` to `customIds`** in `ArgonPages.createAll()`; omitting it produces a duplicate unstyled checkbox row.

### Option & Control Primitives (`gui/options/`)

- `Option.Builder<T>`: fluent builder with `id`, `name`, `summary`, `tooltip`, `control`, `binding`, `defaultValue`, `applyEffect`, `impact`, `flag(OptionFlag)`, `enabled`, `badge`, `children(..., defaultExpanded, columns)`, `subSection`, `conflictsWith(modId, name)`, and `turnsOffWith(modId, name)`.
- Mod rules propagate automatically from parent options to nested children via `inheritModRules`, resolving into `SupportStatus`.
- `OptionBinding<T>`: `get`/`set` bridge between pending UI edits and live config values (`Option` tracks `originalVal` vs. `pendingVal` until `apply()` or `reset()`).
- Controls:
  - `TickBoxControl` (`TickBoxVariant`: checkbox or sliding toggle)
  - `SliderControl` (`SliderVariant`: thumb, bar, percentage)
  - `CyclingControl`
  - `SegmentedControl`
  - `ActionControl`
  - `InfoControl`
  - `SubPageControl`
  - `ExpandableOption` / `Collapsible` / `ExpandState`

Check `gui/screens/TestPage.kt` for live examples of every control, badge, and modal.

### Supporting UI Infrastructure (`gui/screens/`, `gui/widgets/`, `gui/render/`)

- `ConfigScreen`, `PageView`, `PageStack`, `AppearancePage`, `AboutPage`
- `OptionDispatcher`, `OptionRenderer`, `OptionListWalker`, `OptionSearch`, `CollapseMemory`, `ScrollController`, `EntryAnimation`
- Widgets: `Button` (`ButtonVariant`), `IconButton`, `BackButton`, `IconWidget`, `Badge`, `Modal`, `SearchWidget`
- Rendering & input: `UIRenderer`, `Colors`, `Icon`, `TextUtil`, `Tooltip`, `HoverState`, `PressState`, `InputPoller`, `KeyCodes`, `SoundUtil`, `blur/ArgonBlurRenderer`, `blur/BlurUniforms`

## 5. Naming & Translation Conventions

### Translation Keys

`Feature` generates three keys from its `id`:
- `argon.feature.<id>`: title (used by auto-generated rows).
- `argon.feature.<id>.summary`: one-line inline summary shown under the title.
- `argon.feature.<id>.desc`: tooltip description.

Custom-built rows use explicit module keys (for example `argon.<module>.master` and `argon.<module>.master.desc`) while still reading `argon.feature.<id>.summary` for the inline summary.

### Writing Player-Facing Text

- **Titles:** short noun phrase naming the part of the game affected, using familiar Minecraft/modding terms. Avoid internal implementation jargon, hype words, or verb-first slogans.
- **Inline summaries:** one short, literal sentence leading with plain action words (`Optimizes`, `Rewrites`, `Skips`, `Moves`, `Refreshes`, `Batches`). Describe what changes, not generic FPS promises.
- **Tooltips:** one natural sentence adding behavior, compatibility, or edge-case detail not already covered by the title and summary.
- **Saved keys:** never rename existing config or translation keys when polishing player-facing text.
- **Code & logs:** plain, readable developer identifiers (avoid corporate verbs like `perform`, `execute`, `facilitate`, `initialize`). Prefix logs with `[Argon]` and keep diagnostic values intact.

## 6. Compatibility & Mixin Discipline

1. **Reuse `ModCompat`.** Query optional mods, shadow passes, and shader packs through shared helpers in `ModCompat` (`querySafe(...)`, `isShadowPass()`, `isShaderPackInUse()`) instead of duplicating reflection code in feature packages.
2. **Automatic mixin gating (`ArgonMixinPlugin`).**
   - `Sodium*` class prefix requires `sodium`.
   - Package gates automatically guard `.compat.sodium.`, `.compat.vulkanmod.`, `.compat.vanillin.`, `.compat.lootr.`, `.compat.netherchested.`, and `.advancement.` (yields to `achiopt`).
   - Any mixin registered via `Feature.mixins(...)` is gated on at least one owning feature being enabled at launch.
3. **Bytecode & identity safety.**
   - Prefer `@Redirect`, `@WrapOperation`, or narrow `@Inject` over cancelling full vanilla methods.
   - Never wrap vanilla objects passed into mod-accessible callbacks where another mod may cast them to a duck interface.
   - Do not rely on inline `@Unique` instance initializers that depend on constructor ordering; initialize lazily or inside `<init>`.
   - Mark optional third-party mixins `@Pseudo` and gate them by package/prefix in `ArgonMixinPlugin`.
4. **Backend portability.**
   - Build GPU features on Minecraft's `RenderPipeline` / `RenderPass` APIs so OpenGL and Vulkan share one code path.
   - Never call raw `org.lwjgl.opengl` APIs or cast to backend-specific types (`GlTexture`) inside shared rendering paths.
   - Maintain version-specific shader variants when Minecraft changes shader compilation rules (for example `#moj_import` vs. separate shader objects).
   - Isolate shared renderer state by active owner/dispatcher so secondary `FeatureRenderDispatcher` passes (outlines, ESP, overlays) cannot corrupt primary batches.

## 7. Multi-Version & Build Workflow

Argon uses Stonecutter comments (`//? if >=26.4 { ... //?} else { ... //?}`) across all targeted `26.x` versions.

1. Verify every target class, method signature, field visibility, shader input/uniform, and resource schema against real decompiled sources for **every** target version before editing (`mc_index.py outline | diff | snippet`).
2. Run the mixin checker before building:

```powershell
python C:\Users\luaud\.gemini\config\skills\minecraft-versions\scripts\verify_mixins.py <repo_root> <versions...> --warn
```

3. Build all versions and the universal bundle:

```powershell
gradle -p <repo_root> chiseledBuild --no-parallel --offline
```

4. Check output JAR timestamps and sizes under `build-jars/<version>/` and `universal/`.
5. Do not treat a clean compile or mixin check as runtime proof; test both OpenGL and Vulkan in-game before declaring a rendering feature done.
