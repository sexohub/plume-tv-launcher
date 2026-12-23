export type GlassStyleId = 'material' | 'frosted' | 'clear' | 'off';
export type ThemeMode = 'dark' | 'light';
export type AppNamesMode = 'focus' | 'always' | 'never';

export interface WallpaperOption {
  id: string;
  label: string;
  src: string;
  meanHex: string;
  description: string;
}

export interface LauncherApp {
  id: string;
  name: string;
  shortLabel: string;
  brandColor: string;
  category: string;
}

export interface ContinueShow {
  id: string;
  title: string;
  meta: string;
  progress: number;
  poster?: string;
  fallbackGradient: string;
  app: string;
}

export interface GlassShapeRect {
  x: number;
  y: number;
  w: number;
  h: number;
  radius: number;
  focused: boolean;
  /** Continuous animated focus amount (0..1) for smooth rim/tint spring transitions. */
  focusAmt?: number;
  /** Optional override alpha for soft transitions (0..1). */
  alpha?: number;
}

export interface LiquidMergeState {
  pairA: number;
  pairB: number;
  mergeDp: number;
}

export interface OpticalParams {
  strengthDp: number;
  aberrationDp: number;
  lightAngleDeg: number;
  fresnelPower: number;
  rimStrengthRest: number;
  rimStrengthLit: number;
}

export const DEFAULT_OPTICAL_PARAMS: OpticalParams = {
  strengthDp: 18,
  aberrationDp: 3.0,
  lightAngleDeg: 45,
  fresnelPower: 1.35,
  rimStrengthRest: 0.62,
  rimStrengthLit: 0.92,
};

export const WALLPAPERS: WallpaperOption[] = [
  {
    id: 'rockies',
    label: 'Rockies',
    src: '/src/assets/images/tv_wall_rockies_1798052950154.jpg',
    meanHex: '#355A6B',
    description: 'Lago alpino y picos iluminados al atardecer',
  },
  {
    id: 'coast',
    label: 'Big Sur',
    src: '/src/assets/images/tv_wall_coast_1798052949759.jpg',
    meanHex: '#3E555E',
    description: 'Acantilados costeros y espuma marina al anochecer',
  },
  {
    id: 'dunes',
    label: 'Dunas',
    src: '/src/assets/images/tv_wall_dunes_1798052950353.jpg',
    meanHex: '#8E7F74',
    description: 'Cresta de dunas entre luz cálida y sombra fría',
  },
];

export const GLASS_STYLES: Array<{
  id: GlassStyleId;
  label: string;
  shortDesc: string;
  tintRest: number;
  tintLit: number;
  blurPx: number;
  lens: number;
  grain: boolean;
}> = [
  {
    id: 'material',
    label: 'Material Glass',
    shortDesc: 'Cristal biselado con refracción, aberración RGB y borde Fresnel',
    tintRest: 0x26 / 255,
    tintLit: 0x42 / 255,
    blurPx: 3,
    lens: 1.06,
    grain: false,
  },
  {
    id: 'frosted',
    label: 'Esmerilado',
    shortDesc: 'Desenfoque amplio con grano fino y tinte suave del fondo',
    tintRest: 0x38 / 255,
    tintLit: 0x6b / 255,
    blurPx: 14,
    lens: 1.0,
    grain: true,
  },
  {
    id: 'clear',
    label: 'Transparente',
    shortDesc: 'Fondo casi nítido, leve aumento y tinte mínimo',
    tintRest: 0x0d / 255,
    tintLit: 0x20 / 255,
    blurPx: 1.5,
    lens: 1.1,
    grain: false,
  },
  {
    id: 'off',
    label: 'Desactivado',
    shortDesc: 'Tarjetas sólidas opacas sin transparencia ni refracción',
    tintRest: 0.9,
    tintLit: 0.95,
    blurPx: 0,
    lens: 1.0,
    grain: false,
  },
];

export const LAUNCHER_APPS: LauncherApp[] = [
  { id: 'netflix', name: 'Netflix', shortLabel: 'N', brandColor: '#E50914', category: 'Cine y series' },
  { id: 'youtube', name: 'YouTube', shortLabel: 'YT', brandColor: '#FF2D2D', category: 'Vídeo' },
  { id: 'prime', name: 'Prime Video', shortLabel: 'prime', brandColor: '#00A8E1', category: 'Streaming' },
  { id: 'disney', name: 'Disney+', shortLabel: 'D+', brandColor: '#1E66F5', category: 'Familia' },
  { id: 'spotify', name: 'Spotify', shortLabel: 'S', brandColor: '#1DB954', category: 'Música' },
  { id: 'plex', name: 'Plex', shortLabel: 'plex', brandColor: '#E5A00D', category: 'Biblioteca' },
  { id: 'vlc', name: 'VLC', shortLabel: 'VLC', brandColor: '#FF8800', category: 'Reproductor' },
];

export const CONTINUE_SHOWS: ContinueShow[] = [
  {
    id: 'alpine',
    title: 'Alpine Drift',
    meta: 'T1 · E4 · 28 min restantes',
    progress: 0.62,
    poster: '/src/assets/images/show_poster_alpine_1798052952547.jpg',
    fallbackGradient: 'from-[#2A3A4A] via-[#1C2733] to-[#111821]',
    app: 'Plex',
  },
  {
    id: 'ocean',
    title: 'Deep Current',
    meta: 'Documental · 41 min restantes',
    progress: 0.34,
    poster: '/src/assets/images/show_poster_ocean_1798052951266.jpg',
    fallbackGradient: 'from-[#0F3F5C] via-[#0B2A40] to-[#081A28]',
    app: 'Disney+',
  },
  {
    id: 'night-horizon',
    title: 'Horizonte Nocturno',
    meta: 'T2 · E1 · 12 min restantes',
    progress: 0.81,
    fallbackGradient: 'from-[#232734] via-[#161924] to-[#0C0E14]',
    app: 'Netflix',
  },
];
