# Argon Developer Usage Guide

Argon is a clean client-side Fabric base for Minecraft `26.2`, `26.3`, `26.4` (and universal `26.x` bundle). All previous optimizations have been removed so new optimizations can be ported cleanly on top of the existing config, registry, settings UI, blur renderer, and mod-compat layers.

## What Stays in the Repo

- `src/main/java/dev/qborder/argon/ArgonClient.java`: mod entrypoint (`ArgonBootstrap.init()`).
- `src/main/java/dev/qborder/argon/cfg/`:
  - `ArgonBootstrap.java`: creates `.argon/` dirs, calls `ArgonFeatures.registerAll()`, loads `ConfigStore` and `UiConfig`.
  - `ArgonFeatures.java`: feature definitions (currently holds one placeholder `EXAMPLE_FEATURE`).
  - `Feature.java`: fluent builder for boolean features (`id`, `category`, `defaultVal`, `effect`, `impact`, `badge`, `mixins`, `onChange`).
  - `FeatureRegistry.java`: auto-indexes features by id, category, and mixin name.
  - `ConfigStore.java`: atomic JSON save/load per category under `.argon/settings/<category>.json` + profiles and backups.
  - `UiConfig.java`: UI/settings config (`showBtnTitle`, `showBtnPause`, `showBtnVideoSettings`, watermarks, `navStyle`, `searchStyle`, `showInlineDesc`, `blurMode`, `blurRadius`).
  - `Category.java`: `GRAPHICS`, `WORLD`, `MISC`.
  - `ApplyEffect.java`: `INSTANT`, `RELOAD_CHUNKS`, `RESTART_GAME`.
  - `OptionImpact.java`: `LOW`, `MEDIUM`, `HIGH`, `VARIES`, `NONE`.
  - `FeatureBadge.java`: `NONE`, `DEV`, `BETA`, `NEW`, `EXP`, `ERROR`.
- `src/main/java/dev/qborder/argon/mixin/`:
  - `ArgonMixinPlugin.java`: gates `Sodium*` mixins on `sodium` being loaded, and gates `RESTART_GAME` mixins registered via `.mixins(...)`.
  - `TitleScreenMixin.java`, `PauseScreenMixin.java`, `VideoOptionsScreenMixin.java`, `ScreenAccessor.java`: config screen buttons/watermarks.
- `src/main/kotlin/dev/qborder/argon/`:
  - `gui/screens/ArgonPages.kt`: auto-builds one page per `Category` from `FeatureRegistry.byCategory(category)`.
  - `gui/screens/ConfigScreen.kt`, `AppearancePage.kt`, `AboutPage.kt`, `TestPage.kt`.
  - `gui/options/*`, `gui/widgets/*`, `gui/render/*`, `gui/render/blur/*`.
  - `compat/ModMenuIntegration.kt`, `compat/SodiumConfigIntegration.kt`.
- `src/main/resources/assets/argon/lang/en_us.json`: translations.

## 1. Add a Boolean Feature

Every feature registered in `ArgonFeatures.registerAll()` automatically gets:
- persistence in `.argon/settings/<category>.json` via `ConfigStore`
- a toggle row in the matching category tab via `ArgonPages.createAll()`
- apply-effect badge/flag (`INSTANT`, `RELOAD_CHUNKS`, or `RESTART_GAME`)
- performance impact label and optional badge (`DEV`, `BETA`, `NEW`, `EXP`, `ERROR`)

### Step 1: Register it in `src/main/java/dev/qborder/argon/cfg/ArgonFeatures.java`

```java
public static Feature MY_FEATURE;

MY_FEATURE = Feature.define("my_feature", Category.WORLD)
    .defaultVal(true)
    .effect(ApplyEffect.INSTANT)
    .impact(OptionImpact.HIGH)
    .badge(FeatureBadge.NEW)
    .onChange(enabled -> {
    })
    .register();
```

Rules for `.mixins(...)`:
- Only attach `.mixins("MyMixin")` when the feature is `ApplyEffect.RESTART_GAME`.
- Never attach `.mixins(...)` to an `ApplyEffect.INSTANT` or `ApplyEffect.RELOAD_CHUNKS` feature. `ArgonMixinPlugin.shouldApplyMixin` skips loading any mixin whose owning feature starts `false`, which prevents live toggling until restart.
- Check `ArgonFeatures.MY_FEATURE.isEnabled()` at runtime inside `INSTANT` / `RELOAD_CHUNKS` hooks.

### Step 2: Add lang keys in `src/main/resources/assets/argon/lang/en_us.json`

`Feature.nameKey()` returns `argon.feature.<id>` and `Feature.descKey()` returns `argon.feature.<id>.desc`.

```json
"argon.feature.my_feature": "My Feature",
"argon.feature.my_feature.desc": "Short description shown inline and in tooltip."
```

That is all that is required for a boolean feature to appear in the UI and persist to disk.

## 2. Add a Slider, Cycling, or Extra Tuning Option

For non-boolean options (integers, enums, extra toggles inside a custom group):

1. Add the field, default, load, missing-key check, fallback reset, and save in `src/main/java/dev/qborder/argon/cfg/UiConfig.java` (or a dedicated config class loaded from `ArgonBootstrap.init()`).
2. Add an option builder function (`createMyOption(): Option<Boolean>`) in `src/main/kotlin/dev/qborder/argon/gui/screens/ArgonPages.kt` and append it to an existing broad group (`Rendering`, `Chunks & Entities`, `Simulation`, or `General`). Do not create a new `OptionGroup` section for a single feature; only add a new group when it holds a broad category shared by multiple features.

```kotlin
Category.WORLD -> {
    val chunks = OptionGroup.builder()
        .name(Component.translatable("argon.group.chunks_entities"))
        .option(createChunkLoadingOption())
        .option(createStaticPropsOption())
        .option(createMyOption())
        .build()
}
```

Example slider option:

```kotlin
Option.builder<Int>()
    .id("tuning_my_slider")
    .name(Component.translatable("argon.option.tuning.my_slider.name"))
    .tooltip(Component.translatable("argon.option.tuning.my_slider.desc"))
    .control(SliderControl.of(UiConfig.mySlider, 1, 16, 1))
    .binding({ UiConfig.mySlider }, { UiConfig.mySlider = it; UiConfig.save() })
    .applyEffect(ApplyEffect.INSTANT)
    .build()
```

Available controls in `dev.qborder.argon.gui.options`:
- `TickBoxControl.of(default)` (checkbox or sliding toggle via `TickBoxVariant`)
- `SliderControl.of(default, min, max, step)` (thumb, bar, or percentage via `SliderVariant`)
- `CyclingControl` (enum/choice lists)
- `ExpandableOption` (nested child options)
- `ActionControl` (one-shot button)
- `InfoControl` (read-only info row)

See `src/main/kotlin/dev/qborder/argon/gui/screens/TestPage.kt` for working examples of every control, badge, and modal.

3. Add matching lang keys in `src/main/resources/assets/argon/lang/en_us.json`.

## 3. Add a Mixin

1. Place the mixin under `src/main/java/dev/qborder/argon/mixin/`.
2. Register the short class name in `clientMixins` inside `build.gradle.kts` (`processResources` expands `${client_mixins}` into `src/main/resources/argon.mixins.json`).
3. Prefix Sodium-only mixins with `Sodium` so `ArgonMixinPlugin` automatically skips them when Sodium is not installed. Always mark them `@Pseudo` with `require = 0` only if optional.
4. For `RESTART_GAME` features, pass the short mixin name to `.mixins(...)` in `ArgonFeatures.java`.
5. Keep mixin compatibility clean:
   - Never replace a whole vanilla method with `@Inject(HEAD, cancellable=true)` + `ci.cancel()` unless strictly required; prefer `@Redirect`, `@WrapOperation`, or narrow `@Inject`.
   - Never wrap a vanilla object passed into mod-accessible callbacks where another mod might cast it to a duck interface (e.g. Sodium's `DebugScreenOverlayExtension`).
   - Do not leave inline `@Unique` instance initializers that rely on `<init>` ordering; initialize lazily or inside the target constructor.

## 4. Multi-Version Support (Stonecutter)

Argon targets `26.2`, `26.3`, and `26.4` using Stonecutter comments:

```java
//? if >=26.4 {
// 26.4+ code
//?} else {
// 26.2 / 26.3 code
//?}
```

Before writing or modifying any mixin or MC call, verify the exact class, method signature, field visibility, shader, and JSON layout in all three target versions against local MC sources (`mc_index.py outline|diff|snippet`).

## 5. Verify and Build

Always run the mixin checker before building:

```powershell
python C:\Users\luaud\.gemini\config\skills\minecraft-versions\scripts\verify_mixins.py f:\.ALL\Projects\Minecraft\Mods\Argon 26.2 26.3 26.4 --warn
```

Then build all versions and the universal bundle:

```powershell
gradle -p f:\.ALL\Projects\Minecraft\Mods\Argon chiseledBuild
```

Output JARs:
- `build-jars/26.2/argon-26.2-1.0.0.jar`
- `build-jars/26.3/argon-26.3-1.0.0.jar`
- `build-jars/26.4/argon-26.4-1.0.0.jar`
- `universal/argon-26.x-1.0.0.jar`
