# Reporte de pruebas — Plume TV Launcher (`dev.plume`) en emulador

Fecha: 2026-12-26. APK probado: `plume launch.apk` (4.7 MB, v1.8 / versionCode 11, DEBUGGABLE),
aportado por el usuario e instalado con `adb install -r` → Success.
Emulador: AVD `plume_tv_33`, Android TV API 36 (Android 16), x86_64, 1920×1080, GPU host (RX 9060 XT).
Lanzador: `dev.plume/.LauncherEntry` (resuelve como actividad principal; views internas `MainActivity`).

## Alcance real de esta sesión (importante)
- ✅ §2.1/2.2/2.4 y §3 completados vía ADB/D-pad sintético sobre el APK: `adb devices` (emulator-5554),
  API 36, RAM por proceso vía `dumpsys meminfo` (dev.plume ≈214 MB RSS al arrancar),
  instalación -r OK, `logcat -c` previo y revisión final sin crashes/ANR/errores AGSL.
- ✅ Las escalas de animación globales se restauraron a `1` al terminar (ver §C).
- Capturas y logs en `C:\Users\PC\Downloads\emu tv\_downloads\plume-test\` (s0…s46, gfxinfo-*.txt).
- Nota API 26–32 (respaldo Canvas sin AGSL): **N/A**, solo existe el AVD API 36. La ruta API 33+ (AGSL
  `RuntimeShader`) se ejercitó sin errores en logcat en todo el recorrido.

## Tabla de checks

| Sección | Check | Resultado | Evidencia |
|---|---|---|---|
| A | Marco Material Glass por icono + tinte de banda (`glass_style=material`, `glass_hue` en prefs) | PASS | s1/s3/s4-home: cada tile con su marco; tintes distintos por tile en Rail (s36–s38) |
| A | Modo oscuro / claro | PASS | Dark: s1. Light: panel claro y Light seleccionado (s37); tinta de Home se adapta (blanca sobre foto oscura) |
| A | ≥2 fondos (oscuro + claro/cálido) | PARTIAL | Fondo único `res:Alpine Dusk` (wp_dark=wp_light); se probó además tema *Wallpaper* (Rail, s36). No se cambió a un segundo wallpaper distinto |
| A | Sin doble cristal bajo la lente al enfocar | PASS (en reposo) | s1/s3/s4/s46 sin halo/doble marco tras enfocar |
| A | Ráfagas rápidas D-pad ≥6 (~100 ms): carry-over, onda (`SWEEP_*`), glint/`lensSweepPaint`, `rowLabel` | PARTIAL | Foco y etiqueta compartida terminan correctos tras 8×RIGHT y 8×LEFT, sin clipping ni fantasmas en reposo (s3/s4). El detalle intra-animación (glint/sweep/squish) no es observable con screencap ADB (latencia > animación de ~150 ms): no verificado en vídeo |
| B | `gfxinfo reset` + 10 s de navegación D-pad | PASS | Post-reset: **701 frames, janky 0.14%, legacy 0.00%, p50 17 ms, p90 18 ms; GPU p50 15 ms/p90 16 ms**; Pipeline Skia (OpenGL). (El contador incluye frames de reposo/vsync y latencia de inyección ADB: "High input latency" alto es artefacto sintético) |
| B | Clave `glass_quality_tier` en `home.xml` vía run-as | FAIL (no observable) | Tras >10 s navegando y numerosas sesiones, `home.xml` **no contiene** `glass_quality_tier` (solo `glass_style`, `glass_hue`). O la clave solo se escribe al degradar, o este build no persiste el tier: no verificable. Sin indicadores ni logs de depuración en la UI: PASS en ese sub-check |
| B | En FLUID se mantienen marcos/tinte/lente | PASS (visual) | Marcos y lente visibles en todas las capturas; sin onda ni aberración RGB en stills |
| C | `force_app_anim` OFF por defecto con escalas globales en 0: movimiento reducido | PARTIAL | Ver medición abajo: reduce (30 frames/movimiento) pero **no suprime** la animación por completo |
| C | Toggle «Always animate» ON: persiste `force_app_anim=true`, globales siguen en 0, animación fluida | PASS | `home.xml`: `force_app_anim=true` al activar y `false` al revertir; `settings get` globales = 0/0/0 durante el ON; 1×RIGHT = **62 frames** (≈ escalas=1) |
| C | Restaurar escalas globales a 1 | PASS | animator/window/transition = `1` verificados tras las pruebas |
| C | Export/import backup (`SettingsTransfer`) y fugas al salir (`glideStep`/`labelTick`) | N/A | Sin fuente ni flujo de backup ejercitado; sin callbacks colgados observables (sin crashes ni frames en idle: 0 frames/s en reposo con force ON y OFF) |
| D | Abrir app desde tile y volver: foco restaurado, sin cascada | PASS | Abre Play Games (s20); BACK → Home con foco en el tile origen "Play Games" (s21, desc. accesible correcta), sin cascada visible |
| D | Rotar estilos de cristal (Material/Frosted/Clear/Off) | FAIL (1 caso) | Material/Frosted/Clear correctos (s40/s42). **Off + tema Light: el tile enfocado queda sólido blanco y sin icono** (s44, y sigue al foco en s45) — bug visual reproducido |
| D | Sin artefactos/marcos fantasma/OOM al rotar estilos | PASS | Sin `OutOfMemoryError` ni marcos fantasma en ninguna captura; logcat limpio |
| — | Crash/ANR/AGSL en logcat (`AndroidRuntime`, `Plume`, `RuntimeShader`, `AGSL`) | PASS | Sin entradas de error en toda la sesión (solo ruido INFO de uiautomator) |

## Medición C (1×DPAD_RIGHT tras `gfxinfo reset`, ventana 1 s, regla: idle = 0 frames en ambos casos)
| Estado | Frames |
|---|---|
| Escalas globales = 0, `force_app_anim` OFF | **30** |
| Escalas globales = 0, `force_app_anim` ON | **62** |
| Escalas globales = 1, `force_app_anim` OFF (final) | **62** (p50 19 ms) |

Lectura: el toggle obliga las animaciones de Plume aun con el sistema a 0 (62 = mismo nivel que con
escalas=1) y no toca los ajustes globales, tal como promete su propia ayuda en pantalla. Con OFF,
sin embargo, siguen renderizándose ~30 frames por movimiento (p. ej. glint/etiqueta/lente por
choreographer propio no escalado): la reducción es parcial, no un salto inmediato.

## Bugs / hallazgos (sin fix: no hay fuente en esta máquina)
1. **[FAIL] Glass Off + tema Light: icono invisible al enfocar.** Repro: Style → Glass=Off,
   Theme=Light, enfocar cualquier tile → tile blanco sólido sin glifo; al mover el foco, el tile
   blanco sigue al foco y el anterior recupera su icono (s44 → s45). Sospecha: en foco sin cristal,
   el relleno "lit" claro (Light) y el glifo mono usan luminancia incompatible (blanco sobre blanco).
   No ocurre con Material Glass (s38) ni en Dark.
2. **[FAIL/no observable] `glass_quality_tier` nunca aparece en `home.xml`** pese a navegar >10 s y
   en múltiples arranques. Si el diseño espera persistencia del tier, este build no la cumple o la
   escribe solo al degradar desde FLUID (nunca ocurrió: rendimiento estable en GPU host).
3. **[Observación] BACK desde la raíz de Ajustes sale de Plume** al launcher del TV (Google TV):
   Plume aún no es la HOME por defecto (el propio panel lo avisa: "Home still opens the TV's own
   home screen"). No es un crash; comportamiento Android esperado sin ser launcher por defecto.
4. **[Observación] C2 parcial:** con `force_app_anim` OFF y escalas a 0 persisten ~30 frames por
   movimiento de foco (ver tabla). Si la intención de accesibilidad es salto inmediato, falta
   suprimir esas animaciones propias.

## Estado restaurado al terminar (verificado)
- Prefs de la app: `theme=dark`, `theme_pack=classic`, `glass_style=material`, `force_app_anim=false`,
  wallpaper `res:Alpine Dusk` (sin cambios); Home final correcto (s46).
- Globales del sistema: `animator_duration_scale=window_animation_scale=transition_animation_scale=1`.
- Durante un desvío de navegación se tocó por error *Thread network* en Ajustes de Android del
  emulador; fue restaurado a ON de inmediato (s26). Sin impacto fuera del guest del emulador.
- Repo viejo de Downloads: no modificado (solo lectura; el junction temporal `C:\plume-src` se eliminó).
- Emulador apagado (`adb emu kill` → OK). Siguiente arranque:
  `emulator -avd plume_tv_33 -gpu host -no-snapshot-save`
