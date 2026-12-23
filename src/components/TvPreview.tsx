import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react';
import {
  ChevronLeft,
  ChevronRight,
  CloudSun,
  Grid2x2,
  Pause,
  Play,
  Settings,
  SlidersHorizontal,
  Wifi,
  X,
} from 'lucide-react';
import {
  CONTINUE_SHOWS,
  GLASS_STYLES,
  LAUNCHER_APPS,
  WALLPAPERS,
  type AppNamesMode,
  type GlassShapeRect,
  type GlassStyleId,
  type OpticalParams,
  type ThemeMode,
  type WallpaperOption,
} from '../types/preview';
import {
  ACTOR_SPRING,
  COLLAPSE_SPRING,
  CORNER_SPRING,
  EXPAND_SPRING,
  MOTION,
  choreographExpansion,
  materialPressedCornerDp,
  stepSpring,
  type SpringState,
} from '../utils/springPhysics';
import { MaterialGlassCanvas, type GlassCanvasController } from './MaterialGlassCanvas';

interface TvPreviewProps {
  glassStyle: GlassStyleId;
  onGlassStyleChange: (s: GlassStyleId) => void;
  theme: ThemeMode;
  onThemeChange: (t: ThemeMode) => void;
  wallpaper: WallpaperOption;
  onWallpaperChange: (w: WallpaperOption) => void;
  appNames: AppNamesMode;
  onAppNamesChange: (m: AppNamesMode) => void;
  settingsOpen: boolean;
  onSettingsOpenChange: (open: boolean) => void;
  optical: OpticalParams;
}

type FocusZone = 'top' | 'cue' | 'apps' | 'shows';

interface BoxNorm {
  x: number;
  y: number;
  w: number;
  h: number;
}

interface AppSpringRig {
  scale: SpringState;
  riseDp: SpringState;
  cornerDp: SpringState;
  focusAmt: SpringState;
}

function makeAppRig(initialFocused: boolean): AppSpringRig {
  return {
    scale: { value: initialFocused ? 1.06 : 1, velocity: 0 },
    riseDp: { value: initialFocused ? 4 : 0, velocity: 0 },
    cornerDp: { value: 10, velocity: 0 },
    focusAmt: { value: initialFocused ? 1 : 0, velocity: 0 },
  };
}

function AppMark({ id, className = '' }: { id: string; className?: string }) {
  switch (id) {
    case 'netflix':
      return (
        <svg viewBox="0 0 24 24" className={className} fill="currentColor" aria-hidden="true">
          <path d="M5 3h3.4l5.2 12.2V3H17v18h-3.3L8.4 8.5V21H5V3Z" />
        </svg>
      );
    case 'youtube':
      return (
        <svg viewBox="0 0 28 20" className={className} fill="currentColor" aria-hidden="true">
          <path d="M26.4 3.1a3.2 3.2 0 0 0-2.2-2.2C22.2.4 14 .4 14 .4S5.8.4 3.8.9A3.2 3.2 0 0 0 1.6 3.1C1.1 5.1 1.1 10 1.1 10s0 4.9.5 6.9a3.2 3.2 0 0 0 2.2 2.2c2 .5 10.2.5 10.2.5s8.2 0 10.2-.5a3.2 3.2 0 0 0 2.2-2.2c.5-2 .5-6.9.5-6.9s0-4.9-.5-6.9ZM11.4 14.1V5.9l6.7 4.1-6.7 4.1Z" />
        </svg>
      );
    case 'prime':
      return (
        <span className={`font-display text-[13px] sm:text-[15px] font-semibold tracking-tight ${className}`}>
          prime
        </span>
      );
    case 'disney':
      return (
        <span className={`font-display text-[17px] sm:text-[21px] font-bold tracking-tight ${className}`}>
          D+
        </span>
      );
    case 'spotify':
      return (
        <svg viewBox="0 0 24 24" className={className} fill="currentColor" aria-hidden="true">
          <path d="M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20Zm4.6 14.4a.75.75 0 0 1-1.03.24c-2.82-1.72-6.37-2.11-10.55-1.15a.75.75 0 1 1-.34-1.46c4.57-1.05 8.49-.6 11.68 1.34a.75.75 0 0 1 .24 1.03Zm1.22-2.72a.94.94 0 0 1-1.29.3c-3.23-1.98-8.15-2.55-11.96-1.4a.94.94 0 1 1-.54-1.8c4.36-1.32 9.78-.68 13.49 1.6a.94.94 0 0 1 .3 1.3Zm.1-2.84C14.05 8.54 7.67 8.33 3.98 9.45a1.12 1.12 0 0 1-.65-2.15c4.24-1.28 11.29-1.04 15.74 1.6a1.12 1.12 0 1 1-1.15 1.94Z" />
        </svg>
      );
    case 'plex':
      return (
        <svg viewBox="0 0 24 24" className={className} fill="currentColor" aria-hidden="true">
          <path d="M8 4h4.4l5.6 8-5.6 8H8l5.6-8L8 4Z" />
        </svg>
      );
    default:
      return (
        <svg viewBox="0 0 24 24" className={className} fill="currentColor" aria-hidden="true">
          <path d="M12 3 9.4 10h5.2L12 3ZM8.4 12.6 7 16.5h10l-1.4-3.9H8.4ZM5.6 18.8 4 21h16l-1.6-2.2H5.6Z" />
        </svg>
      );
  }
}

export function TvPreview({
  glassStyle,
  onGlassStyleChange,
  theme,
  onThemeChange,
  wallpaper,
  onWallpaperChange,
  appNames,
  onAppNamesChange,
  settingsOpen,
  onSettingsOpenChange,
  optical,
}: TvPreviewProps) {
  const frameRef = useRef<HTMLDivElement | null>(null);
  const cueRef = useRef<HTMLButtonElement | null>(null);
  const cueDetailsRef = useRef<HTMLDivElement | null>(null);
  const settingsScrimRef = useRef<HTMLDivElement | null>(null);
  const settingsPanelRef = useRef<HTMLDivElement | null>(null);
  const settingsContentRef = useRef<HTMLDivElement | null>(null);
  const topRefs = useRef<Array<HTMLButtonElement | null>>([]);
  const appRefs = useRef<Array<HTMLButtonElement | null>>([]);
  const glassCtrlRef = useRef<GlassCanvasController | null>(null);

  const [zone, setZone] = useState<FocusZone>('apps');
  const [focusedApp, setFocusedApp] = useState(0);
  const [focusedTop, setFocusedTop] = useState(3);
  const [focusedShow, setFocusedShow] = useState(0);
  const [cueOpen, setCueOpen] = useState(false);
  const [settingsMounted, setSettingsMounted] = useState(settingsOpen);
  const settingsMountedRef = useRef(settingsOpen);
  settingsMountedRef.current = settingsMounted;
  const [playing, setPlaying] = useState(true);
  const [glintKey, setGlintKey] = useState(0);

  // Live 60 fps spring physics refs (zero React re-renders per frame)
  const rigsRef = useRef<AppSpringRig[]>(LAUNCHER_APPS.map((_, i) => makeAppRig(i === 0)));
  const topFocusSpringRef = useRef<SpringState>({ value: 0, velocity: 0 });
  const topPosSpringRef = useRef<SpringState>({ value: 3, velocity: 0 });
  const cueExpSpringRef = useRef<SpringState>({ value: 0, velocity: 0 });
  const settingsExpSpringRef = useRef<SpringState>({ value: settingsOpen ? 1 : 0, velocity: 0 });

  // Single traveling liquid lens state for the central TV apps row (Material Glass mode)
  const lensFromRef = useRef(0);
  const lensToRef = useRef(0);
  const lensTravelRef = useRef<SpringState>({ value: 1, velocity: 0 });
  const lensAlphaRef = useRef<SpringState>({ value: 1, velocity: 0 });
  const lensPressRef = useRef<SpringState>({ value: 0, velocity: 0 });
  const pressingAppRef = useRef(-1);
  const pendingReleaseRef = useRef(-1);

  const restBoxesRef = useRef<{
    frameW: number;
    frameH: number;
    cue: BoxNorm | null;
    tops: Array<BoxNorm | null>;
    apps: Array<BoxNorm | null>;
  }>({ frameW: 0, frameH: 0, cue: null, tops: [], apps: [] });

  const latestRef = useRef({ zone, focusedApp, focusedTop, cueOpen, settingsOpen, glassStyle });
  latestRef.current = { zone, focusedApp, focusedTop, cueOpen, settingsOpen, glassStyle };

  const rafRef = useRef<number | null>(null);
  const lastTsRef = useRef<number | null>(null);
  const reducedMotionRef = useRef(false);

  useEffect(() => {
    reducedMotionRef.current = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? false;
  }, []);

  // Measures untransformed resting boxes relative to the TV frame
  const measureRestBoxes = useCallback(() => {
    const frame = frameRef.current;
    if (!frame) return;
    const fRect = frame.getBoundingClientRect();
    if (fRect.width <= 0 || fRect.height <= 0) return;

    const toBox = (el: HTMLElement | null): BoxNorm | null => {
      if (!el) return null;
      let x = 0;
      let y = 0;
      let cur: HTMLElement | null = el;
      while (cur && cur !== frame) {
        x += cur.offsetLeft;
        y += cur.offsetTop;
        cur = cur.offsetParent as HTMLElement | null;
      }
      return {
        x: x / fRect.width,
        y: y / fRect.height,
        w: el.offsetWidth / fRect.width,
        h: el.offsetHeight / fRect.height,
      };
    };

    const prevCue = restBoxesRef.current.cue;
    // Audit fix: never overwrite resting Cue box while it is mid-expansion or open
    const nextCue = cueExpSpringRef.current.value <= 0.02 || !prevCue ? toBox(cueRef.current) : prevCue;

    restBoxesRef.current = {
      frameW: fRect.width,
      frameH: fRect.height,
      cue: nextCue,
      tops: topRefs.current.map((el) => toBox(el)),
      apps: appRefs.current.map((el) => toBox(el)),
    };
  }, []);

  const stepFrame = useCallback((now: number) => {
    const dt = lastTsRef.current === null ? 1 / 60 : (now - lastTsRef.current) / 1000;
    lastTsRef.current = now;

    const {
      zone: z,
      focusedApp: fa,
      focusedTop: ft,
      cueOpen: co,
      settingsOpen: so,
      glassStyle: gs,
    } = latestRef.current;
    const rest = restBoxesRef.current;
    const onePx = rest.frameW > 0 ? rest.frameW / 960 : 1;
    const instant = reducedMotionRef.current;
    const useMaterial = gs === 'material';
    let moving = false;

    const shapes: GlassShapeRect[] = [];

    // 1. Cue pill (one spring driver choreographing expand/collapse + content fade)
    const cueTarget = co ? 1 : 0;
    const cueSpringCfg = co ? EXPAND_SPRING : COLLAPSE_SPRING;
    if (instant) {
      cueExpSpringRef.current.value = cueTarget;
      cueExpSpringRef.current.velocity = 0;
    } else if (stepSpring(cueExpSpringRef.current, cueTarget, cueSpringCfg, dt)) {
      moving = true;
    }
    const e = Math.max(0, Math.min(1.08, cueExpSpringRef.current.value));
    const phase = choreographExpansion(e);
    const cueEl = cueRef.current;
    if (rest.cue && cueEl) {
      const restW = rest.cue.w;
      const restH = rest.cue.h;
      const openW = Math.min(0.32, Math.max(restW, 250 / 960));
      const openH = Math.max(restH, 86 / 540);
      const curW = restW + (openW - restW) * (0.25 * e + 0.75 * phase.widen);
      const curH = restH + (openH - restH) * Math.max(0, e);
      // Anchor right edge of Cue pill so it expands leftward gracefully without bumping top icons
      const curX = rest.cue.x + restW - curW;
      const curY = rest.cue.y;
      const restRadDp = (restH * rest.frameH) / (2 * onePx);
      const openRadDp = 16;
      const cueRadDp = restRadDp + (openRadDp - restRadDp) * Math.min(1, e);

      shapes.push({
        x: curX,
        y: curY,
        w: curW,
        h: curH,
        radius: cueRadDp,
        focused: z === 'cue' || co,
        focusAmt: Math.max(z === 'cue' ? 1 : 0, Math.min(1, e)),
      });

      cueEl.style.borderRadius = `${cueRadDp * onePx}px`;
      cueEl.style.width = `${curW * rest.frameW}px`;
      cueEl.style.height = `${curH * rest.frameH}px`;
      if (cueDetailsRef.current) {
        cueDetailsRef.current.style.opacity = `${co || e > 0.15 ? phase.contentAlpha : 0}`;
        cueDetailsRef.current.style.pointerEvents = e > 0.85 ? 'auto' : 'none';
      }
    }

    // 1b. Choreographed top-right Settings panel expansion (single spring driver, bouncy out / calm in)
    const setTarget = so ? 1 : 0;
    const setCfg = so ? EXPAND_SPRING : COLLAPSE_SPRING;
    if (instant) {
      settingsExpSpringRef.current.value = setTarget;
      settingsExpSpringRef.current.velocity = 0;
    } else if (stepSpring(settingsExpSpringRef.current, setTarget, setCfg, dt)) {
      moving = true;
    }
    const se = Math.max(0, Math.min(1.06, settingsExpSpringRef.current.value));
    const sPhase = choreographExpansion(se);
    if (settingsScrimRef.current) {
      settingsScrimRef.current.style.backgroundColor = `rgba(0,0,0,${(0.46 * Math.min(1, se)).toFixed(3)})`;
      settingsScrimRef.current.style.pointerEvents = so || se > 0.2 ? 'auto' : 'none';
    }
    if (settingsPanelRef.current && rest.frameW > 0 && rest.frameH > 0) {
      const openW = Math.min(rest.frameW * 0.42, 396);
      const openH = rest.frameH - 28;
      const beadSize = Math.max(36, Math.min(46, rest.frameW * 0.04));
      const curW = beadSize + (openW - beadSize) * (0.18 * Math.min(1, se) + 0.82 * sPhase.widen);
      const curH = beadSize + (openH - beadSize) * Math.max(0, se);
      const curRadius = 22 + (18 - 22) * Math.min(1, se);
      const shrinkScale = 1 - 0.14 * sPhase.shrink;
      const panelAlpha = Math.max(0, Math.min(1, se * 2.2));
      settingsPanelRef.current.style.width = `${curW.toFixed(1)}px`;
      settingsPanelRef.current.style.height = `${curH.toFixed(1)}px`;
      settingsPanelRef.current.style.borderRadius = `${(se < 0.25 ? Math.max(curRadius, curH * 0.5) : curRadius).toFixed(1)}px`;
      settingsPanelRef.current.style.transform = `translate3d(0, 0, 0) scale(${shrinkScale.toFixed(4)})`;
      settingsPanelRef.current.style.opacity = panelAlpha.toFixed(3);
    }
    if (settingsContentRef.current) {
      settingsContentRef.current.style.opacity = sPhase.contentAlpha.toFixed(3);
      settingsContentRef.current.style.pointerEvents = se > 0.85 ? 'auto' : 'none';
    }
    if (!so && se <= 0.004 && settingsExpSpringRef.current.velocity === 0 && settingsMountedRef.current) {
      settingsMountedRef.current = false;
      setSettingsMounted(false);
    }

    // 2. Active top-bar circular glass disc (tracks smoothly between icons!)
    const topTarget = z === 'top' ? 1 : 0;
    if (instant) {
      topFocusSpringRef.current.value = topTarget;
      topPosSpringRef.current.value = ft;
    } else {
      if (stepSpring(topFocusSpringRef.current, topTarget, ACTOR_SPRING, dt)) moving = true;
      if (stepSpring(topPosSpringRef.current, ft, ACTOR_SPRING, dt)) moving = true;
    }
    const topIdxA = Math.max(0, Math.min(3, Math.floor(topPosSpringRef.current.value)));
    const topIdxB = Math.max(0, Math.min(3, Math.ceil(topPosSpringRef.current.value)));
    const topFrac = topPosSpringRef.current.value - topIdxA;
    const boxA = rest.tops[topIdxA];
    const boxB = rest.tops[topIdxB];
    const topAlpha = Math.max(0, Math.min(1, topFocusSpringRef.current.value));
    if (boxA && boxB && topAlpha > 0.01) {
      const tx = boxA.x + (boxB.x - boxA.x) * topFrac;
      const ty = boxA.y + (boxB.y - boxA.y) * topFrac;
      const tw = boxA.w;
      const th = boxA.h;
      const discRadDp = (Math.min(tw * rest.frameW, th * rest.frameH)) / (2 * onePx);
      shapes.push({
        x: tx,
        y: ty,
        w: tw,
        h: th,
        radius: discRadDp,
        focused: true,
        focusAmt: topAlpha,
        alpha: topAlpha,
      });
    }

    // 3. Central TV Apps Row:
    //    - Material Glass mode: Lente líquida viajera (single traveling glass lens behind calm icons)
    //    - Frosted / Clear / Off: individual glass cards with Plume's classic focus lift
    const rigs = rigsRef.current;

    if (useMaterial) {
      if (instant) {
        lensTravelRef.current.value = 1;
        lensTravelRef.current.velocity = 0;
        lensAlphaRef.current.value = z === 'apps' ? 1 : 0;
        lensPressRef.current.value = 0;
      } else {
        if (stepSpring(lensTravelRef.current, 1, EXPAND_SPRING, dt)) moving = true;
        if (stepSpring(lensAlphaRef.current, z === 'apps' ? 1 : 0, ACTOR_SPRING, dt)) moving = true;

        // Full-bump 0.75 press rule on the traveling lens
        const isPressing = pressingAppRef.current >= 0;
        let pressTarget = isPressing ? 1 : 0;
        if (pendingReleaseRef.current >= 0) {
          if (lensPressRef.current.value < MOTION.pressReleaseThreshold) {
            pressTarget = 1;
          } else {
            pendingReleaseRef.current = -1;
            pressTarget = 0;
          }
        }
        if (stepSpring(lensPressRef.current, pressTarget, CORNER_SPRING, dt)) moving = true;
      }

      const fromPos = Math.max(0, Math.min(LAUNCHER_APPS.length - 1, lensFromRef.current));
      const fLo = Math.floor(fromPos);
      const fHi = Math.ceil(fromPos);
      const fFrac = fromPos - fLo;
      const fromBoxLo = rest.apps[fLo] ?? rest.apps[fa];
      const fromBoxHi = rest.apps[fHi] ?? fromBoxLo;
      const toBox = rest.apps[lensToRef.current] ?? rest.apps[fa];
      const lensAlpha = Math.max(0, Math.min(1, lensAlphaRef.current.value));

      if (fromBoxLo && fromBoxHi && toBox && lensAlpha > 0.01) {
        const rawT = lensTravelRef.current.value;
        const clampedT = Math.max(0, Math.min(1, rawT));
        const stretch = Math.sin(clampedT * Math.PI); // widens mid-flight, crisp exact box at rest
        const pressAmt = Math.max(0, lensPressRef.current.value);
        const heightDp = (toBox.h * rest.frameH) / onePx;
        const restRadDp = Math.min(16, materialPressedCornerDp(heightDp));
        const pressedRadDp = Math.max(10, restRadDp - 4);
        const curRadDp = restRadDp + (pressedRadDp - restRadDp) * pressAmt + 8 * stretch;

        const cxFrom =
          (fromBoxLo.x + fromBoxLo.w * 0.5) * (1 - fFrac) +
          (fromBoxHi.x + fromBoxHi.w * 0.5) * fFrac;
        const cyFrom =
          (fromBoxLo.y + fromBoxLo.h * 0.5) * (1 - fFrac) +
          (fromBoxHi.y + fromBoxHi.h * 0.5) * fFrac;
        const cxTo = toBox.x + toBox.w * 0.5;
        const cyTo = toBox.y + toBox.h * 0.5;
        const cx = cxFrom + (cxTo - cxFrom) * rawT;
        const cy = cyFrom + (cyTo - cyFrom) * rawT;

        const lensW = toBox.w * (1 + 0.3 * stretch + 0.08 * pressAmt);
        const lensH = toBox.h * (1 - 0.07 * stretch + 0.06 * pressAmt);

        shapes.push({
          x: cx - lensW * 0.5,
          y: cy - lensH * 0.5,
          w: lensW,
          h: lensH,
          radius: curRadDp,
          focused: true,
          focusAmt: lensAlpha,
          alpha: lensAlpha,
        });

        // Keep app icons calm & grounded in place — only softly brighten near the lens
        for (let i = 0; i < LAUNCHER_APPS.length; i++) {
          const box = rest.apps[i];
          const el = appRefs.current[i];
          if (!box || !el) continue;
          const icx = box.x + box.w * 0.5;
          const proximity = z === 'apps' ? Math.max(0, 1 - Math.abs(icx - cx) / (box.w * 1.15)) : 0;
          el.style.transform = 'translate3d(0, 0, 0) scale(1)';
          el.style.borderRadius = `${(restRadDp * onePx).toFixed(1)}px`;
          el.style.opacity = (0.72 + 0.28 * proximity).toFixed(3);
          el.style.zIndex = proximity > 0.5 ? '10' : '1';
        }
      } else {
        for (let i = 0; i < LAUNCHER_APPS.length; i++) {
          const el = appRefs.current[i];
          if (!el) continue;
          el.style.transform = 'translate3d(0, 0, 0) scale(1)';
          el.style.opacity = '0.72';
          el.style.zIndex = '1';
        }
      }
    } else {
      for (let i = 0; i < LAUNCHER_APPS.length; i++) {
        const rig = rigs[i];
        const box = rest.apps[i];
        const el = appRefs.current[i];
        if (!box) continue;

        const isFocused = z === 'apps' && fa === i;
        const targetScale = isFocused ? 1.07 : 1.0;
        const targetRise = isFocused ? 4 : 0;
        const targetFocus = isFocused ? 1 : 0;

        if (instant) {
          rig.scale.value = targetScale;
          rig.riseDp.value = targetRise;
          rig.focusAmt.value = targetFocus;
        } else {
          if (stepSpring(rig.scale, targetScale, ACTOR_SPRING, dt)) moving = true;
          if (stepSpring(rig.riseDp, targetRise, ACTOR_SPRING, dt)) moving = true;
          if (stepSpring(rig.focusAmt, targetFocus, ACTOR_SPRING, dt)) moving = true;
        }

        const tyPx = -rig.riseDp.value * onePx;
        const curW = box.w * rig.scale.value;
        const curH = box.h * rig.scale.value;
        const curX = box.x + (box.w - curW) * 0.5;
        const curY = box.y + (box.h - curH) * 0.5 + tyPx / rest.frameH;

        shapes.push({
          x: curX,
          y: curY,
          w: curW,
          h: curH,
          radius: 10,
          focused: isFocused,
          focusAmt: Math.max(0, Math.min(1, rig.focusAmt.value)),
        });

        if (el) {
          el.style.transform = `translate3d(0, ${tyPx.toFixed(2)}px, 0) scale(${rig.scale.value.toFixed(4)})`;
          el.style.borderRadius = `${(10 * onePx).toFixed(1)}px`;
          el.style.opacity = isFocused ? '1' : '0.88';
          el.style.zIndex = isFocused ? '10' : '1';
        }
      }
    }

    glassCtrlRef.current?.renderFrame(shapes, null);

    if (moving) {
      rafRef.current = requestAnimationFrame(stepFrame);
    } else {
      rafRef.current = null;
      lastTsRef.current = null;
    }
  }, []);

  const wakeSprings = useCallback(() => {
    if (rafRef.current === null) {
      lastTsRef.current = null;
      rafRef.current = requestAnimationFrame(stepFrame);
    }
  }, [stepFrame]);

  // Move focus between apps while driving the single traveling liquid glass lens
  const selectApp = useCallback(
    (nextIdx: number) => {
      const clamped = Math.max(0, Math.min(LAUNCHER_APPS.length - 1, nextIdx));
      if (clamped !== lensToRef.current) {
        // If already mid-flight, re-anchor from the current visual position smoothly
        const curPos =
          lensFromRef.current +
          (lensToRef.current - lensFromRef.current) * lensTravelRef.current.value;
        lensFromRef.current = Math.max(0, Math.min(LAUNCHER_APPS.length - 1, curPos));
        lensToRef.current = clamped;
        lensTravelRef.current = { value: 0, velocity: 0 };
      }
      setZone('apps');
      setFocusedApp(clamped);
      wakeSprings();
    },
    [wakeSprings],
  );

  // Mount Settings panel immediately on open; unmount cleanly when collapse spring settles
  useEffect(() => {
    if (settingsOpen) setSettingsMounted(true);
    wakeSprings();
  }, [settingsOpen, wakeSprings]);

  // Measure on mount, resize, or layout-affecting setting change
  useLayoutEffect(() => {
    measureRestBoxes();
    wakeSprings();
    const t = window.setTimeout(() => {
      measureRestBoxes();
      wakeSprings();
    }, 60);
    return () => clearTimeout(t);
  }, [measureRestBoxes, wakeSprings, appNames, settingsMounted, glassStyle, theme, wallpaper]);

  useEffect(() => {
    wakeSprings();
  }, [zone, focusedApp, focusedTop, cueOpen, settingsOpen, glassStyle, wakeSprings]);

  useEffect(() => {
    const frame = frameRef.current;
    if (!frame) return;
    const ro = new ResizeObserver(() => {
      measureRestBoxes();
      wakeSprings();
    });
    ro.observe(frame);
    return () => {
      ro.disconnect();
      if (rafRef.current !== null) cancelAnimationFrame(rafRef.current);
    };
  }, [measureRestBoxes, wakeSprings]);

  // One-shot focus glint sweep
  useEffect(() => {
    if (glassStyle !== 'off') setGlintKey((k) => k + 1);
  }, [focusedApp, zone, glassStyle]);

  // Keyboard D-pad navigation
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        if (settingsOpen) {
          onSettingsOpenChange(false);
          return;
        }
        if (cueOpen) {
          setCueOpen(false);
          return;
        }
      }
      if (settingsOpen) return;
      const tag = (e.target as HTMLElement | null)?.tagName;
      if (tag === 'INPUT' || tag === 'SELECT' || tag === 'TEXTAREA') return;

      if (e.key === 'ArrowRight') {
        e.preventDefault();
        if (zone === 'apps') selectApp(focusedApp + 1);
        else if (zone === 'top') setFocusedTop((i) => Math.min(3, i + 1));
        else if (zone === 'shows') setFocusedShow((i) => Math.min(CONTINUE_SHOWS.length - 1, i + 1));
        else if (zone === 'cue') {
          setCueOpen(false);
          setZone('top');
        }
      } else if (e.key === 'ArrowLeft') {
        e.preventDefault();
        if (zone === 'apps') selectApp(focusedApp - 1);
        else if (zone === 'top') {
          if (focusedTop === 0) setZone('cue');
          else setFocusedTop((i) => Math.max(0, i - 1));
        } else if (zone === 'shows') setFocusedShow((i) => Math.max(0, i - 1));
      } else if (e.key === 'ArrowDown') {
        e.preventDefault();
        if (zone === 'top' || zone === 'cue') {
          setCueOpen(false);
          setZone('apps');
        } else if (zone === 'apps') {
          setZone('shows');
        }
      } else if (e.key === 'ArrowUp') {
        e.preventDefault();
        if (zone === 'shows') setZone('apps');
        else if (zone === 'apps') setZone('top');
      } else if ((e.key === 'Enter' || e.key === ' ') && zone === 'apps') {
        e.preventDefault();
        // Audit fix: remove dead double assignment on pressingAppRef
        pressingAppRef.current = -1;
        pendingReleaseRef.current = focusedApp;
        wakeSprings();
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [zone, focusedApp, focusedTop, settingsOpen, cueOpen, onSettingsOpenChange, selectApp, wakeSprings]);

  const isDark = theme === 'dark';
  const isMaterial = glassStyle === 'material';
  const ink = isDark ? '#F5F5F5' : '#111214';
  const subInk = isDark ? 'rgba(245,245,245,0.76)' : 'rgba(17,18,20,0.74)';

  const textShadowStyle =
    glassStyle === 'off'
      ? undefined
      : isDark
        ? '0 1px 6px rgba(0,0,0,0.48)'
        : '0 1px 6px rgba(255,255,255,0.52)';

  const topActions = [
    { label: 'Wi-Fi', icon: Wifi, action: () => setZone('top') },
    { label: 'Apps', icon: Grid2x2, action: () => setZone('apps') },
    { label: 'Sistema', icon: Settings, action: () => onSettingsOpenChange(!settingsOpen) },
    { label: 'Ajustes de Plume', icon: SlidersHorizontal, action: () => onSettingsOpenChange(!settingsOpen) },
  ];

  const activeShow = CONTINUE_SHOWS[focusedShow];

  return (
    <div className="relative mx-auto w-full max-w-[1200px]">
      <div
        ref={frameRef}
        className="relative aspect-video w-full overflow-hidden rounded-[20px] shadow-[0_32px_90px_-24px_rgba(0,0,0,0.85)] ring-1 ring-white/12 select-none"
        role="region"
        aria-label="Vista previa interactiva de Plume Launcher en pantalla de TV 16:9"
      >
        <MaterialGlassCanvas
          wallpaperSrc={wallpaper.src}
          meanHex={wallpaper.meanHex}
          glassStyle={glassStyle}
          theme={theme}
          shapes={[]}
          optical={optical}
          controllerRef={glassCtrlRef}
          className="absolute inset-0 h-full w-full"
        />

        {/* Crisp launcher foreground layer */}
        <div className="relative z-10 flex h-full flex-col justify-between px-[5%] py-[4.6%]">
          {/* TOP BAR */}
          <div className="flex items-start justify-between gap-4">
            <div style={{ color: ink, textShadow: textShadowStyle }}>
              <div className="font-display text-[clamp(2rem,4.6vw,3.9rem)] font-medium leading-[0.98] tracking-[-0.03em] tabular-nums">
                10:42
              </div>
              <div
                className="mt-1.5 flex items-center gap-2 text-[clamp(0.7rem,1.05vw,0.92rem)] font-medium"
                style={{ color: subInk }}
              >
                <span>Miércoles, 23 dic</span>
                <span aria-hidden="true">·</span>
                <span className="inline-flex items-center gap-1">
                  <CloudSun className="h-3.5 w-3.5" aria-hidden="true" />
                  18° Despejado
                </span>
              </div>
            </div>

            <div className="flex items-start gap-2 sm:gap-3">
              {/* Interactive Cue Pill driven by one unified spring */}
              <div className="relative flex justify-end">
                <button
                  ref={cueRef}
                  type="button"
                  onClick={() => {
                    setZone('cue');
                    setCueOpen((o) => !o);
                  }}
                  style={{ color: ink }}
                  className={`relative flex h-[clamp(30px,3.2vw,42px)] flex-col items-start justify-start overflow-hidden rounded-full px-4 text-left focus:outline-none focus-visible:ring-2 focus-visible:ring-white/60 ${
                    cueOpen ? 'pt-[clamp(10px,1.15vw,15px)]' : 'pt-[clamp(7px,0.75vw,10px)]'
                  }`}
                  aria-expanded={cueOpen}
                  aria-label="Cue: reproducción actual"
                >
                  <div className="flex w-full items-center gap-2.5">
                    <span className="flex h-3.5 shrink-0 items-end gap-[2px]" aria-hidden="true">
                      <span
                        className={`h-full w-[2.5px] rounded-full bg-current origin-bottom ${playing ? 'eq-bar-1' : 'scale-y-50'}`}
                      />
                      <span
                        className={`h-full w-[2.5px] rounded-full bg-current origin-bottom ${playing ? 'eq-bar-2' : 'scale-y-35'}`}
                      />
                      <span
                        className={`h-full w-[2.5px] rounded-full bg-current origin-bottom ${playing ? 'eq-bar-3' : 'scale-y-60'}`}
                      />
                      <span
                        className={`h-full w-[2.5px] rounded-full bg-current origin-bottom ${playing ? 'eq-bar-4' : 'scale-y-40'}`}
                      />
                    </span>
                    <span className="truncate text-[clamp(0.68rem,0.95vw,0.84rem)] font-medium whitespace-nowrap">
                      {cueOpen ? 'Midnight Coast · Radio TV' : 'Midnight Coast'}
                    </span>
                  </div>

                  <div
                    ref={cueDetailsRef}
                    className="mt-3.5 w-full space-y-3"
                    style={{ opacity: 0, pointerEvents: 'none' }}
                  >
                    <div className="h-[3px] w-full overflow-hidden rounded-full bg-current/20">
                      <div className="h-full w-[58%] rounded-full bg-current" />
                    </div>
                    <div className="flex items-center justify-between text-[11px] opacity-85">
                      <span className="tabular-nums">2:14 / 3:51</span>
                      <span
                        role="button"
                        tabIndex={0}
                        onClick={(e) => {
                          e.stopPropagation();
                          setPlaying((p) => !p);
                        }}
                        onKeyDown={(e) => {
                          if (e.key === 'Enter' || e.key === ' ') {
                            e.stopPropagation();
                            setPlaying((p) => !p);
                          }
                        }}
                        className="inline-flex h-6 w-6 items-center justify-center rounded-full bg-current/15 hover:bg-current/25"
                        aria-label={playing ? 'Pausar' : 'Reproducir'}
                      >
                        {playing ? <Pause className="h-3 w-3" /> : <Play className="h-3 w-3" />}
                      </span>
                    </div>
                  </div>
                </button>
              </div>

              {/* Top bar circular icon buttons */}
              <div className="flex items-center gap-1 sm:gap-1.5">
                {topActions.map(({ label, icon: Icon, action }, idx) => {
                  const isFocused = zone === 'top' && focusedTop === idx;
                  return (
                    <button
                      key={label}
                      ref={(el) => {
                        topRefs.current[idx] = el;
                      }}
                      type="button"
                      onMouseEnter={() => {
                        setZone('top');
                        setFocusedTop(idx);
                      }}
                      onFocus={() => {
                        setZone('top');
                        setFocusedTop(idx);
                      }}
                      onClick={action}
                      style={{ color: ink }}
                      className={`flex h-[clamp(30px,3.2vw,42px)] w-[clamp(30px,3.2vw,42px)] items-center justify-center rounded-full transition-transform duration-150 focus:outline-none ${
                        isFocused ? 'scale-[1.08]' : 'opacity-85 hover:opacity-100'
                      }`}
                      aria-label={label}
                      title={label}
                    >
                      <Icon className="h-[44%] w-[44%]" strokeWidth={1.85} />
                    </button>
                  );
                })}
              </div>
            </div>
          </div>

          {/* BOTTOM HALF: Apps Row + Continue Watching */}
          <div className="mt-auto flex flex-col gap-[clamp(14px,2.2vw,28px)]">
            {/* Apps Row */}
            <div>
              <div
                className="mb-[clamp(14px,1.8vw,22px)] flex items-baseline justify-between"
                style={{ color: subInk, textShadow: textShadowStyle }}
              >
                <span className="text-[clamp(0.7rem,0.98vw,0.88rem)] font-medium tracking-[0.01em]">
                  Apps
                </span>
                <span className="hidden text-[11px] opacity-75 sm:inline">
                  {LAUNCHER_APPS[focusedApp].name} · {LAUNCHER_APPS[focusedApp].category}
                </span>
              </div>

              <div className="grid grid-cols-7 gap-[clamp(8px,1.5vw,20px)]">
                {LAUNCHER_APPS.map((app, idx) => {
                  const isFocused = zone === 'apps' && focusedApp === idx;
                  const showLabel = appNames === 'always' || (appNames === 'focus' && isFocused);
                  return (
                    <button
                      key={app.id}
                      ref={(el) => {
                        appRefs.current[idx] = el;
                      }}
                      type="button"
                      onMouseEnter={() => selectApp(idx)}
                      onFocus={() => selectApp(idx)}
                      onPointerDown={() => {
                        selectApp(idx);
                        pressingAppRef.current = idx;
                        pendingReleaseRef.current = -1;
                        wakeSprings();
                      }}
                      onPointerUp={() => {
                        if (pressingAppRef.current === idx) {
                          pressingAppRef.current = -1;
                          pendingReleaseRef.current = idx;
                          wakeSprings();
                        }
                      }}
                      onPointerLeave={() => {
                        if (pressingAppRef.current === idx) {
                          pressingAppRef.current = -1;
                          pendingReleaseRef.current = idx;
                          wakeSprings();
                        }
                      }}
                      style={{ color: ink, willChange: 'transform' }}
                      className="group relative flex aspect-[1.22/1] flex-col items-center justify-center overflow-hidden rounded-[10px] focus:outline-none"
                      aria-label={app.name}
                    >
                      {isFocused && glassStyle !== 'off' && (
                        <span
                          key={glintKey}
                          className="plume-glint-sweep pointer-events-none absolute inset-y-0 left-0 w-1/2 bg-gradient-to-r from-transparent via-white/30 to-transparent"
                          aria-hidden="true"
                        />
                      )}

                      <span
                        className={`flex items-center justify-center transition-opacity duration-150 ${
                          isFocused ? 'opacity-100' : isDark ? 'opacity-80' : 'opacity-88'
                        }`}
                      >
                        <AppMark
                          id={app.id}
                          className={
                            app.id === 'prime' || app.id === 'disney'
                              ? ''
                              : 'h-[clamp(18px,2.7vw,34px)] w-[clamp(18px,2.7vw,34px)]'
                          }
                        />
                      </span>

                      {showLabel && (
                        <span
                          className="absolute bottom-[8%] max-w-[88%] truncate text-[clamp(0.56rem,0.8vw,0.74rem)] font-medium tracking-[0.01em]"
                          style={{ color: ink, textShadow: textShadowStyle }}
                        >
                          {app.name}
                        </span>
                      )}
                    </button>
                  );
                })}
              </div>
            </div>

            {/* Continue Watching row */}
            <div>
              <div
                className="mb-[clamp(6px,0.9vw,12px)] flex items-baseline justify-between"
                style={{ color: subInk, textShadow: textShadowStyle }}
              >
                <span className="text-[clamp(0.7rem,0.98vw,0.88rem)] font-medium tracking-[0.01em]">
                  Seguir viendo
                </span>
                <span className="hidden text-[11px] opacity-80 sm:inline">
                  {activeShow.title} · {activeShow.app}
                </span>
              </div>

              <div className="grid grid-cols-3 gap-[clamp(10px,1.5vw,20px)]">
                {CONTINUE_SHOWS.map((show, idx) => {
                  const isFocused = zone === 'shows' && focusedShow === idx;
                  return (
                    <button
                      key={show.id}
                      type="button"
                      onMouseEnter={() => {
                        setZone('shows');
                        setFocusedShow(idx);
                      }}
                      onClick={() => {
                        setZone('shows');
                        setFocusedShow(idx);
                      }}
                      className={`group relative aspect-[16/8.2] overflow-hidden rounded-[10px] bg-gradient-to-br ${show.fallbackGradient} text-left transition-transform duration-180 ease-[cubic-bezier(0.16,1,0.3,1)] focus:outline-none ${
                        isFocused
                          ? 'scale-[1.03] -translate-y-[3px] ring-1 ring-white/55 shadow-[0_14px_30px_rgba(0,0,0,0.45)]'
                          : 'ring-1 ring-white/15 opacity-92 hover:opacity-100'
                      }`}
                    >
                      {show.poster && (
                        <img
                          src={show.poster}
                          alt={show.title}
                          referrerPolicy="no-referrer"
                          className="absolute inset-0 h-full w-full object-cover transition-transform duration-300 group-hover:scale-[1.03]"
                        />
                      )}
                      <div className="absolute inset-0 bg-gradient-to-t from-black/82 via-black/32 to-transparent" />
                      <div className="absolute inset-x-0 bottom-0 p-[clamp(8px,1.2vw,16px)]">
                        <div className="truncate font-display text-[clamp(0.72rem,1.02vw,0.92rem)] font-semibold text-white">
                          {show.title}
                        </div>
                        <div className="mt-0.5 truncate text-[clamp(0.58rem,0.78vw,0.72rem)] text-white/75">
                          {show.meta}
                        </div>
                        <div className="mt-2 h-[3px] w-full overflow-hidden rounded-full bg-white/25">
                          <div
                            className="h-full rounded-full bg-white"
                            style={{ width: `${Math.round(show.progress * 100)}%` }}
                          />
                        </div>
                      </div>
                    </button>
                  );
                })}
              </div>
            </div>
          </div>
        </div>

        {/* Choreographed top-right Plume Settings Glass Panel */}
        {settingsMounted && (
          <div
            ref={settingsScrimRef}
            onClick={(e) => {
              if (e.target === e.currentTarget) onSettingsOpenChange(false);
            }}
            className="absolute inset-0 z-20 flex items-start justify-end p-3.5"
            style={{ backgroundColor: 'rgba(0,0,0,0)' }}
          >
            <div
              ref={settingsPanelRef}
              className="flex origin-top-right flex-col overflow-hidden border border-white/25 backdrop-blur-2xl will-change-transform"
              style={{
                background:
                  glassStyle === 'off'
                    ? isDark
                      ? '#0A0B0D'
                      : '#F3F5F7'
                    : isDark
                      ? 'linear-gradient(155deg, rgba(28,33,40,0.78) 0%, rgba(14,17,22,0.74) 100%)'
                      : 'linear-gradient(155deg, rgba(255,255,255,0.86) 0%, rgba(235,239,245,0.80) 100%)',
                boxShadow: isMaterial
                  ? 'inset 1px 1px 0 rgba(255,255,255,0.42), inset -1px -1px 0 rgba(255,230,196,0.18), 0 24px 60px rgba(0,0,0,0.48)'
                  : '0 24px 60px rgba(0,0,0,0.42)',
                color: ink,
                width: '44px',
                height: '44px',
                borderRadius: '22px',
                opacity: 0,
              }}
              role="dialog"
              aria-label="Ajustes de Plume"
            >
              <div
                ref={settingsContentRef}
                className="flex h-full w-full min-w-[260px] flex-col p-4 sm:p-6"
                style={{ opacity: 0, pointerEvents: 'none' }}
              >
              <div className="flex items-start justify-between">
                <div>
                  <div className="text-[11px] opacity-65">Plume Launcher</div>
                  <h3 className="font-display text-lg font-semibold tracking-tight">Ajustes</h3>
                </div>
                <button
                  type="button"
                  onClick={() => onSettingsOpenChange(false)}
                  className="flex h-8 w-8 items-center justify-center rounded-full bg-current/10 transition-colors hover:bg-current/20"
                  aria-label="Cerrar ajustes"
                >
                  <X className="h-4 w-4" />
                </button>
              </div>

              <div className="mt-4 space-y-2.5 overflow-y-auto pr-0.5 text-sm">
                <div className="rounded-xl bg-current/[0.06] p-2.5">
                  <div className="mb-1.5 flex items-center justify-between text-xs opacity-75">
                    <span>Cristal</span>
                    <span className="font-medium opacity-100">
                      {GLASS_STYLES.find((g) => g.id === glassStyle)?.label}
                    </span>
                  </div>
                  <div className="grid grid-cols-2 gap-1.5">
                    {GLASS_STYLES.map((g) => (
                      <button
                        key={g.id}
                        type="button"
                        onClick={() => onGlassStyleChange(g.id)}
                        className={`rounded-lg px-2.5 py-1.5 text-left text-xs font-medium transition-colors whitespace-nowrap truncate ${
                          glassStyle === g.id
                            ? isDark
                              ? 'bg-white text-[#0B0C0E]'
                              : 'bg-[#111214] text-white'
                            : 'bg-current/[0.06] opacity-80 hover:opacity-100'
                        }`}
                      >
                        {g.label}
                      </button>
                    ))}
                  </div>
                </div>

                <div className="flex items-center justify-between rounded-xl bg-current/[0.06] px-3 py-2">
                  <span className="text-xs font-medium">Tema</span>
                  <div className="flex items-center gap-1">
                    {(['dark', 'light'] as ThemeMode[]).map((t) => (
                      <button
                        key={t}
                        type="button"
                        onClick={() => onThemeChange(t)}
                        className={`rounded-md px-2.5 py-1 text-xs font-medium transition-colors ${
                          theme === t
                            ? isDark
                              ? 'bg-white text-[#0B0C0E]'
                              : 'bg-[#111214] text-white'
                            : 'opacity-70 hover:opacity-100'
                        }`}
                      >
                        {t === 'dark' ? 'Oscuro' : 'Claro'}
                      </button>
                    ))}
                  </div>
                </div>

                <div className="flex items-center justify-between rounded-xl bg-current/[0.06] px-3 py-2">
                  <span className="text-xs font-medium">Fondo</span>
                  <div className="flex items-center gap-1.5">
                    <button
                      type="button"
                      onClick={() => {
                        const i = WALLPAPERS.findIndex((w) => w.id === wallpaper.id);
                        onWallpaperChange(WALLPAPERS[(i - 1 + WALLPAPERS.length) % WALLPAPERS.length]);
                      }}
                      className="rounded-md p-1 hover:bg-current/15"
                      aria-label="Fondo anterior"
                    >
                      <ChevronLeft className="h-3.5 w-3.5" />
                    </button>
                    <span className="min-w-[54px] text-center text-xs font-medium">{wallpaper.label}</span>
                    <button
                      type="button"
                      onClick={() => {
                        const i = WALLPAPERS.findIndex((w) => w.id === wallpaper.id);
                        onWallpaperChange(WALLPAPERS[(i + 1) % WALLPAPERS.length]);
                      }}
                      className="rounded-md p-1 hover:bg-current/15"
                      aria-label="Siguiente fondo"
                    >
                      <ChevronRight className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>

                <div className="rounded-xl bg-current/[0.06] p-2.5">
                  <div className="mb-1.5 text-xs font-medium opacity-75">Nombres de apps</div>
                  <div className="grid grid-cols-3 gap-1">
                    {[
                      { id: 'focus' as const, label: 'Al enfocar' },
                      { id: 'always' as const, label: 'Siempre' },
                      { id: 'never' as const, label: 'Nunca' },
                    ].map((opt) => (
                      <button
                        key={opt.id}
                        type="button"
                        onClick={() => onAppNamesChange(opt.id)}
                        className={`rounded-md px-2 py-1 text-[11px] font-medium transition-colors whitespace-nowrap ${
                          appNames === opt.id
                            ? isDark
                              ? 'bg-white text-[#0B0C0E]'
                              : 'bg-[#111214] text-white'
                            : 'bg-current/[0.06] opacity-75 hover:opacity-100'
                        }`}
                      >
                        {opt.label}
                      </button>
                    ))}
                  </div>
                </div>
              </div>

              <p className="mt-auto pt-3 text-[11px] leading-relaxed opacity-75">
                {GLASS_STYLES.find((g) => g.id === glassStyle)?.shortDesc}.
              </p>
              </div>
            </div>
          </div>
        )}
      </div>

      <div className="mt-3 flex flex-wrap items-center justify-between gap-2 px-1 text-xs text-[#9CA3AF]">
        <span>
          Fondo: {wallpaper.label} · {wallpaper.description}
        </span>
        <span>Mueve con ← ↑ ↓ → o pulsa sobre las apps y Cue para ver el resorte líquido a 60 fps</span>
      </div>
    </div>
  );
}
