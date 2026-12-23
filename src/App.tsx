import { useState } from 'react';
import { SlidersHorizontal } from 'lucide-react';
import { ComparisonSection } from './components/ComparisonSection';
import { MaterialMotionGallery } from './components/MaterialMotionGallery';
import { TvPreview } from './components/TvPreview';
import {
  DEFAULT_OPTICAL_PARAMS,
  GLASS_STYLES,
  WALLPAPERS,
  type AppNamesMode,
  type GlassStyleId,
  type OpticalParams,
  type ThemeMode,
} from './types/preview';

export default function App() {
  const [glassStyle, setGlassStyle] = useState<GlassStyleId>('material');
  const [theme, setTheme] = useState<ThemeMode>('dark');
  const [wallpaperId, setWallpaperId] = useState<string>('rockies');
  const [appNames, setAppNames] = useState<AppNamesMode>('focus');
  const [settingsOpen, setSettingsOpen] = useState(false);
  const [optical, setOptical] = useState<OpticalParams>(DEFAULT_OPTICAL_PARAMS);

  const wallpaper = WALLPAPERS.find((w) => w.id === wallpaperId) ?? WALLPAPERS[0];

  return (
    <div className="min-h-screen bg-[#090A0C] text-[#F4F5F7]">
      {/* Clean 3-zone top bar */}
      <header className="sticky top-0 z-30 border-b border-white/[0.08] bg-[#090A0C]/88 backdrop-blur-xl">
        <div className="mx-auto flex max-w-[1200px] items-center justify-between gap-8 px-5 py-3.5 sm:px-8">
          <a
            href="#inicio"
            className="font-display text-lg font-semibold tracking-tight text-white whitespace-nowrap shrink-0"
          >
            Plume Launcher
          </a>

          <nav className="hidden items-center gap-7 text-sm text-[#A1A7B3] md:flex">
            <a href="#inicio" className="transition-colors hover:text-white whitespace-nowrap shrink-0">
              Vista previa
            </a>
            <a href="#animaciones" className="transition-colors hover:text-white whitespace-nowrap shrink-0">
              Animaciones
            </a>
            <a href="#comparativa" className="transition-colors hover:text-white whitespace-nowrap shrink-0">
              Comparativa
            </a>
            <a href="#optica" className="transition-colors hover:text-white whitespace-nowrap shrink-0">
              Óptica
            </a>
          </nav>

          <button
            type="button"
            onClick={() => setSettingsOpen((o) => !o)}
            className="inline-flex items-center gap-2 rounded-lg bg-white px-4 py-2 text-xs font-semibold text-[#0B0C0E] transition-colors hover:bg-white/90 whitespace-nowrap shrink-0"
          >
            <SlidersHorizontal className="h-3.5 w-3.5" />
            {settingsOpen ? 'Cerrar Ajustes' : 'Abrir Ajustes'}
          </button>
        </div>
      </header>

      <main id="inicio" className="px-5 pt-5 pb-14 sm:px-8">
        {/* Focused intro + single-row interactive control strip */}
        <section className="mx-auto max-w-[1200px]">
          <div className="mb-4 flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
            <h1 className="font-display text-2xl font-semibold tracking-tight text-white [text-wrap:balance] sm:text-[1.7rem] whitespace-nowrap">
              Material Glass en Plume Launcher
            </h1>

            <div className="flex flex-wrap items-center gap-2 lg:flex-nowrap">
              <div className="flex items-center gap-0.5 rounded-lg bg-white/[0.06] p-0.5">
                {GLASS_STYLES.map((g) => (
                  <button
                    key={g.id}
                    type="button"
                    onClick={() => setGlassStyle(g.id)}
                    className={`rounded-md px-2.5 py-1.5 text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
                      glassStyle === g.id
                        ? 'bg-white text-[#0B0C0E]'
                        : 'text-[#B5BAC4] hover:text-white'
                    }`}
                  >
                    {g.label}
                  </button>
                ))}
              </div>

              <div className="flex items-center gap-0.5 rounded-lg bg-white/[0.06] p-0.5">
                {(['dark', 'light'] as ThemeMode[]).map((t) => (
                  <button
                    key={t}
                    type="button"
                    onClick={() => setTheme(t)}
                    className={`rounded-md px-2.5 py-1.5 text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
                      theme === t ? 'bg-white text-[#0B0C0E]' : 'text-[#B5BAC4] hover:text-white'
                    }`}
                  >
                    {t === 'dark' ? 'Oscuro' : 'Claro'}
                  </button>
                ))}
              </div>

              <div className="flex items-center gap-0.5 rounded-lg bg-white/[0.06] p-0.5">
                {WALLPAPERS.map((w) => (
                  <button
                    key={w.id}
                    type="button"
                    onClick={() => setWallpaperId(w.id)}
                    className={`rounded-md px-2.5 py-1.5 text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
                      wallpaperId === w.id
                        ? 'bg-white text-[#0B0C0E]'
                        : 'text-[#B5BAC4] hover:text-white'
                    }`}
                  >
                    {w.label}
                  </button>
                ))}
              </div>
            </div>
          </div>

          <TvPreview
            glassStyle={glassStyle}
            onGlassStyleChange={setGlassStyle}
            theme={theme}
            onThemeChange={setTheme}
            wallpaper={wallpaper}
            onWallpaperChange={(w) => setWallpaperId(w.id)}
            appNames={appNames}
            onAppNamesChange={setAppNames}
            settingsOpen={settingsOpen}
            onSettingsOpenChange={setSettingsOpen}
            optical={optical}
          />
        </section>

        <MaterialMotionGallery
          wallpaper={wallpaper}
          theme={theme}
          optical={optical}
        />

        <ComparisonSection
          wallpaper={wallpaper}
          theme={theme}
          activeStyle={glassStyle}
          onSelectStyle={setGlassStyle}
          optical={optical}
          onOpticalChange={setOptical}
        />
      </main>

      <footer className="border-t border-white/[0.08] px-5 py-7 sm:px-8">
        <div className="mx-auto flex max-w-[1200px] flex-col items-start justify-between gap-2 text-xs text-[#8C93A0] sm:flex-row sm:items-center">
          <span>Plume Launcher · Vista previa óptica Material Glass</span>
          <span>Android 13+ AGSL RuntimeShader · Respaldo biselado Canvas en Android 8–12</span>
        </div>
      </footer>
    </div>
  );
}
