import { RotateCcw } from 'lucide-react';
import {
  DEFAULT_OPTICAL_PARAMS,
  GLASS_STYLES,
  type GlassShapeRect,
  type GlassStyleId,
  type OpticalParams,
  type ThemeMode,
  type WallpaperOption,
} from '../types/preview';
import { MaterialGlassCanvas } from './MaterialGlassCanvas';

interface ComparisonSectionProps {
  wallpaper: WallpaperOption;
  theme: ThemeMode;
  activeStyle: GlassStyleId;
  onSelectStyle: (s: GlassStyleId) => void;
  optical: OpticalParams;
  onOpticalChange: (next: OpticalParams) => void;
}

const LOUPE_SHAPES: GlassShapeRect[] = [
  { x: 0.14, y: 0.17, w: 0.72, h: 0.66, radius: 34, focused: true },
];

export function ComparisonSection({
  wallpaper,
  theme,
  activeStyle,
  onSelectStyle,
  optical,
  onOpticalChange,
}: ComparisonSectionProps) {
  const isModified =
    optical.strengthDp !== DEFAULT_OPTICAL_PARAMS.strengthDp ||
    optical.aberrationDp !== DEFAULT_OPTICAL_PARAMS.aberrationDp ||
    optical.lightAngleDeg !== DEFAULT_OPTICAL_PARAMS.lightAngleDeg ||
    optical.fresnelPower !== DEFAULT_OPTICAL_PARAMS.fresnelPower;

  return (
    <section id="comparativa" className="mx-auto w-full max-w-[1200px] scroll-mt-16 space-y-12 py-14">
      <div className="flex flex-col gap-2 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h2 className="font-display text-2xl font-semibold tracking-tight text-[#F4F5F7] sm:text-3xl">
            Comparativa de estilos de cristal
          </h2>
          <p className="mt-1 max-w-2xl text-sm text-[#A1A7B3]">
            Mismo fondo y mismo recuadro enfocado en los cuatro modos disponibles de Plume Launcher. Haz clic en
            cualquiera para aplicarlo arriba.
          </p>
        </div>
      </div>

      <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-4">
        {GLASS_STYLES.map((style) => {
          const selected = activeStyle === style.id;
          return (
            <button
              key={style.id}
              type="button"
              onClick={() => onSelectStyle(style.id)}
              className={`group overflow-hidden rounded-2xl text-left transition-transform duration-150 focus:outline-none focus-visible:ring-2 focus-visible:ring-white/60 ${
                selected ? 'ring-1 ring-white/45' : 'ring-1 ring-white/10 hover:ring-white/25'
              }`}
            >
              <div className="relative aspect-[4/3] w-full overflow-hidden">
                <MaterialGlassCanvas
                  wallpaperSrc={wallpaper.src}
                  meanHex={wallpaper.meanHex}
                  glassStyle={style.id}
                  theme={theme}
                  shapes={LOUPE_SHAPES}
                  optical={optical}
                  className="absolute inset-0 h-full w-full"
                />
                <div className="relative z-10 flex h-full flex-col items-center justify-center p-4">
                  <span
                    className={`font-display text-base font-semibold ${
                      theme === 'dark' ? 'text-white' : 'text-[#111214]'
                    }`}
                    style={{
                      textShadow:
                        theme === 'dark'
                          ? '0 1px 10px rgba(0,0,0,0.72), 0 0 2px rgba(0,0,0,0.6)'
                          : '0 1px 10px rgba(255,255,255,0.85)',
                    }}
                  >
                    {style.label}
                  </span>
                  <span
                    className={`mt-1 text-xs tabular-nums ${
                      theme === 'dark' ? 'text-white/90' : 'text-[#111214]/80'
                    }`}
                    style={{
                      textShadow:
                        theme === 'dark'
                          ? '0 1px 8px rgba(0,0,0,0.75)'
                          : '0 1px 8px rgba(255,255,255,0.85)',
                    }}
                  >
                    {style.id === 'off' ? 'Opaco' : `Lente ${style.lens.toFixed(2)}×`}
                  </span>
                </div>
              </div>
              <div className="bg-[#111317] px-4 py-3.5">
                <div className="flex items-center justify-between gap-2 text-sm font-medium text-[#F4F5F7]">
                  <span>{style.label}</span>
                  {selected && <span className="text-xs text-[#9CA3AF]">Activo</span>}
                </div>
                <p className="mt-1 text-xs leading-relaxed text-[#8C93A0]">{style.shortDesc}</p>
              </div>
            </button>
          );
        })}
      </div>

      {/* Interactive Optical Tuning Lab */}
      <div id="optica" className="grid grid-cols-1 items-stretch gap-8 border-t border-white/10 pt-12 lg:grid-cols-12">
        <div className="flex flex-col justify-between lg:col-span-5">
          <div>
            <h2 className="font-display text-2xl font-semibold tracking-tight text-[#F4F5F7]">
              Ajuste óptico en vivo
            </h2>
            <p className="mt-1.5 text-sm leading-relaxed text-[#A1A7B3]">
              Prueba la refracción biselada, la dispersión cromática RGB y el ángulo de luz Fresnel que usa el
              shader AGSL de Material Glass en Plume Launcher.
            </p>

            <div className="mt-7 space-y-5">
              <div>
                <div className="mb-1.5 flex items-center justify-between text-xs text-[#D1D5DB]">
                  <label htmlFor="opt-strength">Fuerza de refracción</label>
                  <span className="font-mono tabular-nums text-[#F4F5F7]">{optical.strengthDp.toFixed(0)} dp</span>
                </div>
                <input
                  id="opt-strength"
                  type="range"
                  min={0}
                  max={48}
                  step={1}
                  value={optical.strengthDp}
                  onChange={(e) => onOpticalChange({ ...optical, strengthDp: Number(e.target.value) })}
                  className="h-1.5 w-full cursor-pointer appearance-none rounded-full bg-white/15 accent-white"
                />
              </div>

              <div>
                <div className="mb-1.5 flex items-center justify-between text-xs text-[#D1D5DB]">
                  <label htmlFor="opt-aberration">Aberración cromática RGB</label>
                  <span className="font-mono tabular-nums text-[#F4F5F7]">{optical.aberrationDp.toFixed(1)} dp</span>
                </div>
                <input
                  id="opt-aberration"
                  type="range"
                  min={0}
                  max={14}
                  step={0.5}
                  value={optical.aberrationDp}
                  onChange={(e) => onOpticalChange({ ...optical, aberrationDp: Number(e.target.value) })}
                  className="h-1.5 w-full cursor-pointer appearance-none rounded-full bg-white/15 accent-white"
                />
              </div>

              <div>
                <div className="mb-1.5 flex items-center justify-between text-xs text-[#D1D5DB]">
                  <label htmlFor="opt-angle">Ángulo de luz Fresnel</label>
                  <span className="font-mono tabular-nums text-[#F4F5F7]">{optical.lightAngleDeg}°</span>
                </div>
                <input
                  id="opt-angle"
                  type="range"
                  min={0}
                  max={180}
                  step={1}
                  value={optical.lightAngleDeg}
                  onChange={(e) => onOpticalChange({ ...optical, lightAngleDeg: Number(e.target.value) })}
                  className="h-1.5 w-full cursor-pointer appearance-none rounded-full bg-white/15 accent-white"
                />
              </div>

              <div>
                <div className="mb-1.5 flex items-center justify-between text-xs text-[#D1D5DB]">
                  <label htmlFor="opt-fresnel">Exponente Fresnel</label>
                  <span className="font-mono tabular-nums text-[#F4F5F7]">{optical.fresnelPower.toFixed(2)}</span>
                </div>
                <input
                  id="opt-fresnel"
                  type="range"
                  min={0.6}
                  max={3.0}
                  step={0.05}
                  value={optical.fresnelPower}
                  onChange={(e) => onOpticalChange({ ...optical, fresnelPower: Number(e.target.value) })}
                  className="h-1.5 w-full cursor-pointer appearance-none rounded-full bg-white/15 accent-white"
                />
              </div>
            </div>
          </div>

          <div className="mt-8 flex items-center justify-between border-t border-white/10 pt-5">
            <span className="text-xs text-[#8C93A0]">
              Base calibrada: 18 dp · 3.0 dp · 45°
            </span>
            <button
              type="button"
              disabled={!isModified}
              onClick={() => onOpticalChange(DEFAULT_OPTICAL_PARAMS)}
              className="inline-flex items-center gap-1.5 rounded-lg bg-white/10 px-3 py-1.5 text-xs font-medium text-white transition-colors hover:bg-white/18 disabled:cursor-not-allowed disabled:opacity-40 whitespace-nowrap"
            >
              <RotateCcw className="h-3.5 w-3.5" />
              Restablecer
            </button>
          </div>
        </div>

        <div className="relative min-h-[280px] overflow-hidden rounded-2xl ring-1 ring-white/12 lg:col-span-7">
          <MaterialGlassCanvas
            wallpaperSrc={wallpaper.src}
            meanHex={wallpaper.meanHex}
            glassStyle="material"
            theme={theme}
            shapes={[{ x: 0.2, y: 0.2, w: 0.6, h: 0.6, radius: 42, focused: true }]}
            optical={optical}
            className="absolute inset-0 h-full w-full"
          />
          <div className="relative z-10 flex h-full flex-col items-center justify-center p-8 text-center">
            <div
              className={`font-display text-2xl font-semibold tracking-tight ${
                theme === 'dark' ? 'text-white' : 'text-[#111214]'
              }`}
            >
              Bisel óptico Material Glass
            </div>
            <p
              className={`mt-2 max-w-xs text-xs ${
                theme === 'dark' ? 'text-white/75' : 'text-[#111214]/70'
              }`}
            >
              Observa la curvatura de la luz y la separación RGB en los bordes del recuadro
            </p>
          </div>
        </div>
      </div>
    </section>
  );
}
