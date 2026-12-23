# Material Glass: guide for agents

Liquid glass components for Material 3 Expressive in Jetpack Compose, plus a
sample app. One Gradle module (`:app`); the library-shaped code and the
sample live in separate packages under `dev.supergooey.materialglass`.

## Layout

| Package | What's there | Depends on |
|---|---|---|
| `glass/` | The rendering engine: `GlassScope`, `Modifier.glass`, `GlassGroup`, `GlassAppearance`, the AGSL shader | Compose only |
| `components/` | The glass components (`Glass*.kt`) and the shared press geometry (`PressShape`, `PressSpring`) | `glass/` |
| `ui/theme/` | `MaterialGlassTheme`, the shared `ThemeSettings` + `SharedTheme`, seeds, type | Material Kolor |
| `playground/` | One tuning page per component (`*Playground.kt`), built on `ComponentPlayground` and the controls in `Controls.kt` | everything above |
| `scenes/` | The landing screen, the four prototypes (`*Scene.kt`), the all-components lineup, and the registry in `Scenes.kt` | everything above |

Keep that direction: `glass/` and `components/` never import from
`playground/`, `scenes/` or `ui/theme/`.

### The engine in brief

- `GlassScope { … }` draws its content as the backdrop, then every glass
  element in it on top, refracting that backdrop. Glass is lifted into an
  overlay, so it can sit anywhere in the scope's tree.
- `Modifier.glass(corners, tint, group, scale, appearance, mergeRadius)` makes
  a node glass. Its content draws on top of the glass.
- Shapes sharing a `GlassGroup` render as one smooth-union surface and blob
  together within the merge radius. At most `MAX_GLASS_SHAPES` (8) per group.
- `GlassShader.kt` holds the AGSL source. `GlassScopeNode` gathers shapes and
  feeds it; `GlassElementNode` is one element; `GlassBackdrop` captures what's
  behind.

### Components

Each component file follows the same shape: a `…Colors` data class, a
`…Defaults` object (sizes, colors, `Appearance`, `TravelMergeRadius`,
springs), and a `GlassScope.Glass…()` composable. All of them must be called
inside a `GlassScope`.

## Building and running

```sh
./gradlew :app:compileDebugKotlin   # fast check
./gradlew :app:installDebug          # install on the connected device
adb shell am start -n dev.supergooey.materialglass/.MainActivity --es scene <Name>
```

`<Name>` is an enum name from `scenes/Scenes.kt`: a `Prototype` (`Pinboard`,
`Photos`, `MediaPlayer`, `Camera`) or a `ComponentPage` (`Lineup`,
`SplitButton`, `ButtonGroup`, `IconButton`, `FabMenu`, `FloatingToolbar`,
`MediaControls`, `RadialMenu`). Without it the app opens on the landing screen.

Prefer a real device: the glass is almost all GPU cost and the emulator
doesn't represent it. Requires API 34+.

## Rules the code follows

- **Glass floats above content.** Put glass only on the fixed, floating
  layer (toolbars, FABs, controls), never on scrolling content.
- **One press formula.** Every pressable piece uses `PressShape`: morph to
  one even rounded rect at `PressShape.corner(height)` and scale 1.12×
  uniformly. The springs that drive it stay per component.
- **Merge only while traveling.** Merge radius is 0 at rest and follows a
  `4t(1 − t)` bell during travel. No press or resting merge.
- **Animate in layout and draw.** Read `Animatable`s in measure, layout and
  draw lambdas, not in composition.
- **Progress uses Material's wavy indicator**, not glass.
- **Theme:** scenes and playground pages wrap themselves in `SharedTheme`, so
  seed, dark mode and palette style carry across screens. Change them
  through `ThemeSettings`.

The full design rules are in [docs/appearance.md](docs/appearance.md) and
[docs/motion.md](docs/motion.md). Read them before adding or changing a component.

## Adding things

- **A component:** add `components/GlassX.kt` following the shape above, a
  `playground/XPlayground.kt` page using `ComponentPlayground`, and a
  `ComponentPage` entry in `scenes/Scenes.kt`.
- **A prototype:** add `scenes/XScene.kt` wrapped in `SharedTheme`, and a
  `Prototype` entry in `scenes/Scenes.kt` with its art.
