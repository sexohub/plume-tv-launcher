import { useCallback, useEffect, useRef, useState } from 'react';
import {
  Bookmark,
  Film,
  Heart,
  Home,
  LayoutGrid,
  Music,
  Play,
  Plus,
  Search,
  Share2,
  Star,
  Tv,
  Zap,
} from 'lucide-react';
import type {
  GlassShapeRect,
  LiquidMergeState,
  OpticalParams,
  ThemeMode,
  WallpaperOption,
} from '../types/preview';
import {
  ACTOR_SPRING,
  COLLAPSE_SPRING,
  CORNER_SPRING,
  EXPAND_SPRING,
  MOTION,
  REACTOR_SPRING,
  choreographExpansion,
  stepSpring,
  travelMergeDp,
  type SpringState,
} from '../utils/springPhysics';
import { MaterialGlassCanvas, type GlassCanvasController } from './MaterialGlassCanvas';

interface MotionDemoProps {
  wallpaper: WallpaperOption;
  theme: ThemeMode;
  optical: OpticalParams;
}

const DEMO_CARD_HEIGHT = 'aspect-[16/10] w-full';

function textClass(theme: ThemeMode, muted = false): string {
  if (theme === 'dark') return muted ? 'text-white/75' : 'text-white';
  return muted ? 'text-[#111214]/70' : 'text-[#111214]';
}

function textShadow(theme: ThemeMode): string {
  return theme === 'dark'
    ? '0 1px 8px rgba(0,0,0,0.65)'
    : '0 1px 8px rgba(255,255,255,0.85)';
}

function DemoShell({
  title,
  spec,
  description,
  hint,
  onReplay,
  children,
}: {
  title: string;
  spec: string;
  description: string;
  hint: string;
  onReplay?: () => void;
  children: React.ReactNode;
}) {
  return (
    <article className="flex flex-col overflow-hidden rounded-2xl bg-[#111317] ring-1 ring-white/10">
      <div className="relative overflow-hidden">{children}</div>
      <div className="flex flex-1 flex-col justify-between px-4 py-4">
        <div>
          <div className="flex items-baseline justify-between gap-2">
            <h3 className="font-display text-sm font-semibold text-[#F4F5F7]">{title}</h3>
            <span className="shrink-0 font-mono text-[10px] text-[#8C93A0]">{spec}</span>
          </div>
          <p className="mt-1.5 text-xs leading-relaxed text-[#9CA3AF]">{description}</p>
        </div>
        <div className="mt-3.5 flex items-center justify-between gap-2 border-t border-white/[0.07] pt-3">
          <span className="text-[11px] text-[#7D8594]">{hint}</span>
          {onReplay && (
            <button
              type="button"
              onClick={onReplay}
              className="inline-flex shrink-0 items-center gap-1 rounded-md bg-white/[0.08] px-2.5 py-1 text-[11px] font-medium text-[#E5E7EB] transition-colors hover:bg-white/[0.15]"
            >
              <Play className="h-2.5 w-2.5" />
              Probar
            </button>
          )}
        </div>
      </div>
    </article>
  );
}

/* -------------------------------------------------------------------------- */
/* 1. Grupo conectado (GlassButtonGroup): constant axis width, actor/reactor  */
/* -------------------------------------------------------------------------- */
function ConnectedGroupDemo({ wallpaper, theme, optical }: MotionDemoProps) {
  const ctrlRef = useRef<GlassCanvasController | null>(null);
  const labelRefs = useRef<(HTMLButtonElement | null)[]>([null, null, null]);
  const rafRef = useRef<number | null>(null);
  const lastTsRef = useRef<number | null>(null);
  const activeRef = useRef(-1);
  const pressingRef = useRef(-1);
  const pendingRelRef = useRef(-1);

  const pressSprings = useRef<SpringState[]>([
    { value: 0, velocity: 0 },
    { value: 0, velocity: 0 },
    { value: 0, velocity: 0 },
  ]);
  const reactSprings = useRef<SpringState[]>([
    { value: 0, velocity: 0 },
    { value: 0, velocity: 0 },
    { value: 0, velocity: 0 },
  ]);
  const cornerSprings = useRef<SpringState[]>([
    { value: 18, velocity: 0 },
    { value: 18, velocity: 0 },
    { value: 18, velocity: 0 },
  ]);

  const items = [
    { label: 'Inicio', icon: Home },
    { label: 'Buscar', icon: Search },
    { label: 'Favoritos', icon: Heart },
  ];

  const render = useCallback((ts: number) => {
    const dt = lastTsRef.current === null ? 1 / 60 : Math.min(0.05, (ts - lastTsRef.current) / 1000);
    lastTsRef.current = ts;
    let moving = false;

    const pS = pressSprings.current;
    const rS = reactSprings.current;
    const cS = cornerSprings.current;
    const active = activeRef.current;

    for (let i = 0; i < 3; i++) {
      if (pendingRelRef.current === i && pS[i].value >= MOTION.pressReleaseThreshold) {
        pendingRelRef.current = -1;
        pressingRef.current = -1;
        activeRef.current = -1;
      }
      const targetP = pressingRef.current === i || pendingRelRef.current === i ? 1 : 0;
      const targetR = active >= 0 && active !== i ? (Math.abs(active - i) === 1 ? 1 : 0.45) : 0;
      const targetC = targetP > 0.5 ? 10 : 28;
      if (stepSpring(pS[i], targetP, ACTOR_SPRING, dt)) moving = true;
      if (stepSpring(rS[i], targetR, REACTOR_SPRING, dt)) moving = true;
      if (stepSpring(cS[i], targetC, CORNER_SPRING, dt)) moving = true;
    }

    // Constant total row width: actor expands and neighbors give way along X only.
    const totalW = 0.84;
    const gap = 0.022;
    const usable = totalW - gap * 2;
    const weights = [0, 1, 2].map((i) => 1 + 0.34 * Math.max(0, pS[i].value) - 0.17 * rS[i].value);
    const sumWeights = weights[0] + weights[1] + weights[2];
    const startX = (1 - totalW) * 0.5;
    const baseH = 0.38;

    let cursorX = startX;
    const shapes: GlassShapeRect[] = [];
    for (let i = 0; i < 3; i++) {
      const w = (weights[i] / sumWeights) * usable;
      const h = baseH * (1 + 0.12 * Math.max(0, pS[i].value));
      const y = 0.5 - h * 0.5;
      const x = cursorX;
      cursorX += w + gap;
      shapes.push({
        x,
        y,
        w,
        h,
        radius: Math.max(8, cS[i].value),
        focused: Math.max(0, pS[i].value) > 0.15,
        focusAmt: Math.max(0, Math.min(1, pS[i].value)),
      });
      const el = labelRefs.current[i];
      if (el) {
        el.style.left = `${(x * 100).toFixed(2)}%`;
        el.style.top = `${(y * 100).toFixed(2)}%`;
        el.style.width = `${(w * 100).toFixed(2)}%`;
        el.style.height = `${(h * 100).toFixed(2)}%`;
      }
    }

    ctrlRef.current?.renderFrame(shapes, null);
    if (moving) {
      rafRef.current = requestAnimationFrame(render);
    } else {
      rafRef.current = null;
      lastTsRef.current = null;
    }
  }, []);

  const wake = useCallback(() => {
    if (rafRef.current === null) {
      lastTsRef.current = null;
      rafRef.current = requestAnimationFrame(render);
    }
  }, [render]);

  const replayTimerRef = useRef<number | null>(null);

  useEffect(() => {
    wake();
    return () => {
      if (rafRef.current !== null) cancelAnimationFrame(rafRef.current);
      if (replayTimerRef.current !== null) {
        window.clearTimeout(replayTimerRef.current);
        replayTimerRef.current = null;
      }
    };
  }, [wake, wallpaper, theme, optical]);

  const replay = useCallback(() => {
    activeRef.current = 1;
    pressingRef.current = 1;
    pendingRelRef.current = -1;
    wake();
    if (replayTimerRef.current !== null) window.clearTimeout(replayTimerRef.current);
    replayTimerRef.current = window.setTimeout(() => {
      replayTimerRef.current = null;
      pendingRelRef.current = 1;
      wake();
    }, 90);
  }, [wake]);

  return (
    <DemoShell
      title="1. Grupo conectado"
      spec="actor 1.12× · reactor 60/0.45"
      description="Al pulsar, la pieza crece y redondea sus esquinas mientras sus vecinas se comprimen y ceden espacio sin cambiar el ancho total."
      hint="Mantén pulsado o haz clic rápido"
      onReplay={replay}
    >
      <div className={`relative ${DEMO_CARD_HEIGHT} select-none`}>
        <MaterialGlassCanvas
          wallpaperSrc={wallpaper.src}
          meanHex={wallpaper.meanHex}
          glassStyle="material"
          theme={theme}
          shapes={[]}
          optical={optical}
          controllerRef={ctrlRef}
          className="absolute inset-0 h-full w-full"
        />
        {items.map(({ label, icon: Icon }, idx) => (
          <button
            key={label}
            ref={(el) => {
              labelRefs.current[idx] = el;
            }}
            type="button"
            onPointerDown={() => {
              activeRef.current = idx;
              pressingRef.current = idx;
              pendingRelRef.current = -1;
              wake();
            }}
            onPointerUp={() => {
              if (pressingRef.current === idx) {
                pendingRelRef.current = idx;
                wake();
              }
            }}
            onPointerLeave={() => {
              if (pressingRef.current === idx) {
                pendingRelRef.current = idx;
                wake();
              }
            }}
            onPointerCancel={() => {
              if (pressingRef.current === idx) {
                pendingRelRef.current = idx;
                wake();
              }
            }}
            style={{ textShadow: textShadow(theme) }}
            className={`absolute z-10 flex flex-col items-center justify-center gap-1 text-xs font-medium focus:outline-none ${textClass(theme)}`}
          >
            <Icon className="h-4 w-4" strokeWidth={1.9} />
            <span className="truncate px-1">{label}</span>
          </button>
        ))}
      </div>
    </DemoShell>
  );
}

/* -------------------------------------------------------------------------- */
/* 2. Barrido entre hermanos (Sweep Press): sticky hit-testing across gaps    */
/* -------------------------------------------------------------------------- */
function SweepPressDemo({ wallpaper, theme, optical }: MotionDemoProps) {
  const ctrlRef = useRef<GlassCanvasController | null>(null);
  const trackRef = useRef<HTMLDivElement | null>(null);
  const iconRefs = useRef<(HTMLSpanElement | null)[]>([]);
  const rafRef = useRef<number | null>(null);
  const lastTsRef = useRef<number | null>(null);
  const activeIdxRef = useRef(2);
  const sweepingRef = useRef(false);
  const sweepTimerRef = useRef<number | null>(null);

  const count = 5;
  const pressSprings = useRef<SpringState[]>(Array.from({ length: count }, () => ({ value: 0, velocity: 0 })));
  const shoveSprings = useRef<SpringState[]>(Array.from({ length: count }, () => ({ value: 0, velocity: 0 })));
  const pillCorner = useRef<SpringState>({ value: 32, velocity: 0 });
  const pillX = useRef<SpringState>({ value: 2, velocity: 0 });

  const icons = [Home, Film, Music, Bookmark, Star];

  const render = useCallback((ts: number) => {
    const dt = lastTsRef.current === null ? 1 / 60 : Math.min(0.05, (ts - lastTsRef.current) / 1000);
    lastTsRef.current = ts;
    let moving = false;

    const active = activeIdxRef.current;
    if (stepSpring(pillX.current, active, ACTOR_SPRING, dt)) moving = true;

    const rowW = 0.86;
    const startX = (1 - rowW) * 0.5;
    const slotW = rowW / count;
    const barH = 0.36;
    const barY = 0.5 - barH * 0.5;

    // Shape 0: outer resting toolbar glass container
    const shapes: GlassShapeRect[] = [
      { x: startX - 0.025, y: barY - 0.05, w: rowW + 0.05, h: barH + 0.1, radius: 42, focused: false, focusAmt: 0 },
    ];

    // Shape 1: sliding sticky active glass pill inside the bar
    if (stepSpring(pillCorner.current, sweepingRef.current ? 14 : 32, CORNER_SPRING, dt)) moving = true;
    const pW = slotW * 0.92;
    const pH = barH * (sweepingRef.current ? 1.02 : 0.9);
    const pX = startX + pillX.current.value * slotW + (slotW - pW) * 0.5;
    shapes.push({
      x: pX,
      y: 0.5 - pH * 0.5,
      w: pW,
      h: pH,
      radius: Math.max(12, Math.min(34, pillCorner.current.value)),
      focused: true,
      focusAmt: sweepingRef.current ? 1 : 0.78,
    });

    for (let i = 0; i < count; i++) {
      const isActive = i === active;
      const dist = i - active;
      const targetPress = isActive && sweepingRef.current ? 1 : isActive ? 0.35 : 0;
      const targetShove = dist === -1 ? -0.012 : dist === 1 ? 0.012 : 0;
      if (stepSpring(pressSprings.current[i], targetPress, ACTOR_SPRING, dt)) moving = true;
      if (stepSpring(shoveSprings.current[i], targetShove, REACTOR_SPRING, dt)) moving = true;

      const el = iconRefs.current[i];
      if (el) {
        const s = 1 + 0.14 * pressSprings.current[i].value;
        el.style.transform = `translate3d(${(shoveSprings.current[i].value * 360).toFixed(2)}px, 0, 0) scale(${s.toFixed(3)})`;
        el.style.opacity = isActive ? '1' : '0.68';
      }
    }

    ctrlRef.current?.renderFrame(shapes, null);
    if (moving) {
      rafRef.current = requestAnimationFrame(render);
    } else {
      rafRef.current = null;
      lastTsRef.current = null;
    }
  }, []);

  const wake = useCallback(() => {
    if (rafRef.current === null) {
      lastTsRef.current = null;
      rafRef.current = requestAnimationFrame(render);
    }
  }, [render]);

  useEffect(() => {
    wake();
    return () => {
      if (rafRef.current !== null) cancelAnimationFrame(rafRef.current);
      if (sweepTimerRef.current !== null) window.clearInterval(sweepTimerRef.current);
    };
  }, [wake, wallpaper, theme, optical]);

  const updateFromClientX = useCallback(
    (clientX: number) => {
      const rect = trackRef.current?.getBoundingClientRect();
      if (!rect) return;
      const t = Math.max(0, Math.min(0.999, (clientX - rect.left) / rect.width));
      const idx = Math.floor(t * count);
      if (idx !== activeIdxRef.current) {
        activeIdxRef.current = idx;
        wake();
      }
    },
    [wake],
  );

  const replay = useCallback(() => {
    if (sweepTimerRef.current !== null) window.clearInterval(sweepTimerRef.current);
    const seq = [0, 1, 2, 3, 4, 2];
    let step = 0;
    sweepingRef.current = true;
    activeIdxRef.current = seq[0];
    wake();
    sweepTimerRef.current = window.setInterval(() => {
      step += 1;
      if (step >= seq.length) {
        sweepingRef.current = false;
        wake();
        if (sweepTimerRef.current !== null) window.clearInterval(sweepTimerRef.current);
        sweepTimerRef.current = null;
        return;
      }
      activeIdxRef.current = seq[step];
      wake();
    }, 240);
  }, [wake]);

  return (
    <DemoShell
      title="2. Barrido entre hermanos"
      spec="sweep · sticky hit-test"
      description="Al deslizar de un ítem a otro, la cápsula de foco fluye por el carril sin parpadear en los huecos y empuja levemente a los adyacentes."
      hint="Arrastra o mueve el cursor encima"
      onReplay={replay}
    >
      <div
        className={`relative ${DEMO_CARD_HEIGHT} cursor-ew-resize select-none touch-none`}
        onPointerDown={(e) => {
          sweepingRef.current = true;
          e.currentTarget.setPointerCapture(e.pointerId);
          updateFromClientX(e.clientX);
          wake();
        }}
        onPointerMove={(e) => {
          if (sweepingRef.current || e.buttons === 0) {
            updateFromClientX(e.clientX);
          }
        }}
        onPointerUp={() => {
          sweepingRef.current = false;
          wake();
        }}
        onPointerLeave={() => {
          if (sweepingRef.current) {
            sweepingRef.current = false;
            wake();
          }
        }}
        onPointerCancel={() => {
          if (sweepingRef.current) {
            sweepingRef.current = false;
            wake();
          }
        }}
      >
        <MaterialGlassCanvas
          wallpaperSrc={wallpaper.src}
          meanHex={wallpaper.meanHex}
          glassStyle="material"
          theme={theme}
          shapes={[]}
          optical={optical}
          controllerRef={ctrlRef}
          className="absolute inset-0 h-full w-full"
        />
        <div
          ref={trackRef}
          className="absolute left-[7%] right-[7%] top-[32%] bottom-[32%] z-10 grid grid-cols-5 items-center"
        >
          {icons.map((Icon, i) => (
            <span
              key={i}
              ref={(el) => {
                iconRefs.current[i] = el;
              }}
              style={{ textShadow: textShadow(theme) }}
              className={`flex items-center justify-center transition-opacity ${textClass(theme)}`}
            >
              <Icon className="h-4 w-4 sm:h-5 sm:w-5" strokeWidth={1.9} />
            </span>
          ))}
        </div>
      </div>
    </DemoShell>
  );
}

/* -------------------------------------------------------------------------- */
/* 3. Viaje líquido (Travel Merge): 4t(1 - t) bell curve, crisp at rest       */
/* -------------------------------------------------------------------------- */
function TravelMergeDemo({ wallpaper, theme, optical }: MotionDemoProps) {
  const ctrlRef = useRef<GlassCanvasController | null>(null);
  const rafRef = useRef<number | null>(null);
  const lastTsRef = useRef<number | null>(null);
  const fromRef = useRef(0);
  const toRef = useRef(0);
  const travel = useRef<SpringState>({ value: 1, velocity: 0 });
  const mergeBadgeRef = useRef<HTMLSpanElement | null>(null);

  const slots = [0.22, 0.5, 0.78];

  const render = useCallback((ts: number) => {
    const dt = lastTsRef.current === null ? 1 / 60 : Math.min(0.05, (ts - lastTsRef.current) / 1000);
    lastTsRef.current = ts;
    const moving = stepSpring(travel.current, 1, EXPAND_SPRING, dt);

    const t = Math.max(0, Math.min(1, travel.current.value));
    const mergeDp = travelMergeDp(t, 44);
    const originCx = slots[fromRef.current];
    const targetCx = slots[toRef.current];
    const beadCx = originCx + (targetCx - originCx) * travel.current.value;

    const anchorW = 0.2;
    const anchorH = 0.34;
    const beadW = 0.16;
    const beadH = 0.28;

    const shapes: GlassShapeRect[] = [
      {
        x: originCx - anchorW * 0.5,
        y: 0.5 - anchorH * 0.5,
        w: anchorW,
        h: anchorH,
        radius: 40,
        focused: false,
        focusAmt: 0.15,
      },
      {
        x: beadCx - beadW * 0.5,
        y: 0.5 - beadH * 0.5,
        w: beadW,
        h: beadH,
        radius: 40,
        focused: true,
        focusAmt: 1,
      },
    ];

    const merge: LiquidMergeState | null =
      fromRef.current !== toRef.current && mergeDp > 0.35
        ? { pairA: 0, pairB: 1, mergeDp }
        : null;

    if (mergeBadgeRef.current) {
      mergeBadgeRef.current.textContent = `merge: ${mergeDp.toFixed(0)} dp`;
    }

    ctrlRef.current?.renderFrame(shapes, merge);
    if (moving) {
      rafRef.current = requestAnimationFrame(render);
    } else {
      rafRef.current = null;
      lastTsRef.current = null;
    }
  }, []);

  const wake = useCallback(() => {
    if (rafRef.current === null) {
      lastTsRef.current = null;
      rafRef.current = requestAnimationFrame(render);
    }
  }, [render]);

  useEffect(() => {
    wake();
    return () => {
      if (rafRef.current !== null) cancelAnimationFrame(rafRef.current);
    };
  }, [wake, wallpaper, theme, optical]);

  const jumpTo = useCallback(
    (nextSlot: number) => {
      fromRef.current = toRef.current;
      toRef.current = nextSlot;
      travel.current = { value: 0, velocity: 0 };
      wake();
    },
    [wake],
  );

  const replay = useCallback(() => {
    const next = (toRef.current + 1) % slots.length;
    jumpTo(next);
  }, [jumpTo]);

  return (
    <DemoShell
      title="3. Viaje líquido (4t(1 − t))"
      spec="merge = 0 en reposo"
      description="Las dos piezas solo se funden mediante smooth-union durante el trayecto, alcanzando su punto máximo a mitad del viaje y quedando nítidas al reposar."
      hint="Pulsa en cualquier punto del carril"
      onReplay={replay}
    >
      <div className={`relative ${DEMO_CARD_HEIGHT} select-none`}>
        <MaterialGlassCanvas
          wallpaperSrc={wallpaper.src}
          meanHex={wallpaper.meanHex}
          glassStyle="material"
          theme={theme}
          shapes={[]}
          optical={optical}
          controllerRef={ctrlRef}
          className="absolute inset-0 h-full w-full"
        />
        <span
          ref={mergeBadgeRef}
          className="pointer-events-none absolute right-3 top-3 z-10 font-mono text-[10px] text-white/80"
          style={{ textShadow: '0 1px 6px rgba(0,0,0,0.75)' }}
        >
          merge: 0 dp
        </span>
        <div className="absolute inset-0 z-10 grid grid-cols-3">
          {['Izq.', 'Centro', 'Der.'].map((label, i) => (
            <button
              key={label}
              type="button"
              onClick={() => jumpTo(i)}
              className="flex h-full items-end justify-center pb-3 text-[11px] font-medium text-white/90 transition-colors hover:text-white focus:outline-none"
              style={{ textShadow: '0 1px 10px rgba(0,0,0,0.9), 0 0 3px rgba(0,0,0,0.75)' }}
            >
              {label}
            </button>
          ))}
        </div>
      </div>
    </DemoShell>
  );
}

/* -------------------------------------------------------------------------- */
/* 4. Expansión coreografiada (GlassFabMenu): single driver + 40 ms stagger   */
/* -------------------------------------------------------------------------- */
function ChoreographedFabDemo({ wallpaper, theme, optical }: MotionDemoProps) {
  const ctrlRef = useRef<GlassCanvasController | null>(null);
  const rafRef = useRef<number | null>(null);
  const lastTsRef = useRef<number | null>(null);
  const openRef = useRef(false);
  const openTimeRef = useRef(0);
  const [isOpen, setIsOpen] = useState(false);

  const plusRef = useRef<SVGSVGElement | null>(null);
  const itemRefs = useRef<(HTMLSpanElement | null)[]>([]);
  const expSprings = useRef<SpringState[]>([
    { value: 0, velocity: 0 },
    { value: 0, velocity: 0 },
    { value: 0, velocity: 0 },
  ]);

  const actions = [
    { label: 'Ajustes', icon: Zap },
    { label: 'Compartir', icon: Share2 },
    { label: 'Apps', icon: LayoutGrid },
  ];

  const render = useCallback((ts: number) => {
    const dt = lastTsRef.current === null ? 1 / 60 : Math.min(0.05, (ts - lastTsRef.current) / 1000);
    lastTsRef.current = ts;
    const elapsedMs = ts - openTimeRef.current;
    let moving = false;

    const anchorCx = 0.24;
    const anchorCy = 0.5;
    const anchorH = 0.28;
    const anchorW = anchorH * (10 / 16);

    const shapes: GlassShapeRect[] = [
      {
        x: anchorCx - anchorW * 0.5,
        y: anchorCy - anchorH * 0.5,
        w: anchorW,
        h: anchorH,
        radius: 40,
        focused: true,
        focusAmt: openRef.current ? 1 : 0.72,
      },
    ];

    let maxMerge = 0;
    let mergeIdx = -1;
    const targetYs = [0.23, 0.5, 0.77];

    for (let i = 0; i < 3; i++) {
      // Stagger: nearest out first, farthest back first (40 ms spacing)
      const order = openRef.current ? i : 2 - i;
      const delay = order * MOTION.staggerMs;
      const spring = expSprings.current[i];
      const alreadyMoving =
        Math.abs(spring.velocity) > 0.01 || (spring.value > 0.02 && spring.value < 0.98);
      const ready = alreadyMoving || elapsedMs >= delay;

      if (ready) {
        const cfg = openRef.current ? EXPAND_SPRING : COLLAPSE_SPRING;
        if (stepSpring(spring, openRef.current ? 1 : 0, cfg, dt)) moving = true;
      } else {
        moving = true;
      }

      const phases = choreographExpansion(spring.value);
      const itemH = 0.19;
      const beadW = itemH * (10 / 16);
      const fullW = 0.38;
      const curW = beadW + (fullW - beadW) * phases.widen;
      const curCx = anchorCx + (0.60 - anchorCx) * Math.max(0, spring.value);
      const curCy = anchorCy + (targetYs[i] - anchorCy) * Math.max(0, spring.value);
      const x = curCx - curW * 0.5;
      const y = curCy - itemH * 0.5;
      const scaleAlpha = Math.max(0, Math.min(1, 1 - phases.shrink));

      shapes.push({
        x,
        y,
        w: curW,
        h: itemH,
        radius: 36,
        focused: spring.value > 0.4,
        focusAmt: Math.max(0, Math.min(1, spring.value)),
        alpha: scaleAlpha,
      });

      const m = phases.travel * 30;
      if (m > maxMerge && scaleAlpha > 0.08) {
        maxMerge = m;
        mergeIdx = i + 1;
      }

      const el = itemRefs.current[i];
      if (el) {
        el.style.left = `${(x * 100).toFixed(2)}%`;
        el.style.top = `${(y * 100).toFixed(2)}%`;
        el.style.width = `${(curW * 100).toFixed(2)}%`;
        el.style.height = `${(itemH * 100).toFixed(2)}%`;
        el.style.opacity = phases.contentAlpha.toFixed(3);
      }
    }

    if (plusRef.current) {
      const rot = Math.max(0, expSprings.current[0].value) * 45;
      plusRef.current.style.transform = `rotate(${rot.toFixed(1)}deg)`;
    }

    const merge: LiquidMergeState | null =
      mergeIdx >= 1 && maxMerge > 0.5 ? { pairA: 0, pairB: mergeIdx, mergeDp: maxMerge } : null;
    ctrlRef.current?.renderFrame(shapes, merge);

    if (moving) {
      rafRef.current = requestAnimationFrame(render);
    } else {
      rafRef.current = null;
      lastTsRef.current = null;
    }
  }, []);

  const wake = useCallback(() => {
    if (rafRef.current === null) {
      lastTsRef.current = null;
      rafRef.current = requestAnimationFrame(render);
    }
  }, [render]);

  useEffect(() => {
    wake();
    return () => {
      if (rafRef.current !== null) cancelAnimationFrame(rafRef.current);
    };
  }, [wake, wallpaper, theme, optical]);

  const toggle = useCallback(() => {
    openRef.current = !openRef.current;
    openTimeRef.current = performance.now();
    setIsOpen(openRef.current);
    wake();
  }, [wake]);

  return (
    <DemoShell
      title="4. Expansión coreografiada"
      spec="1 driver · 40 ms stagger"
      description="Al abrir, las piezas salen compactas, se despegan con rebote suave y se ensanchan después; al cerrar, el texto desaparece primero y regresan sin rebote."
      hint={isOpen ? 'Pulsa × para contraer en calma' : 'Pulsa + para desplegar'}
      onReplay={toggle}
    >
      <div className={`relative ${DEMO_CARD_HEIGHT} select-none`}>
        <MaterialGlassCanvas
          wallpaperSrc={wallpaper.src}
          meanHex={wallpaper.meanHex}
          glassStyle="material"
          theme={theme}
          shapes={[]}
          optical={optical}
          controllerRef={ctrlRef}
          className="absolute inset-0 h-full w-full"
        />

        <button
          type="button"
          onClick={toggle}
          aria-label={isOpen ? 'Cerrar menú FAB' : 'Abrir menú FAB'}
          style={{ textShadow: textShadow(theme) }}
          className={`absolute left-[15.25%] top-[36%] z-20 flex h-[28%] w-[17.5%] items-center justify-center rounded-full focus:outline-none ${textClass(theme)}`}
        >
          <Plus ref={plusRef} className="h-5 w-5" strokeWidth={2.2} />
        </button>

        {actions.map(({ label, icon: Icon }, i) => (
          <span
            key={label}
            ref={(el) => {
              itemRefs.current[i] = el;
            }}
            style={{ opacity: 0, textShadow: textShadow(theme) }}
            className={`pointer-events-none absolute z-10 flex items-center justify-center gap-1.5 overflow-hidden text-[11px] font-medium whitespace-nowrap ${textClass(theme)}`}
          >
            <Icon className="h-3.5 w-3.5 shrink-0" strokeWidth={1.9} />
            <span>{label}</span>
          </span>
        ))}
      </div>
    </DemoShell>
  );
}

/* -------------------------------------------------------------------------- */
/* 5. Pulsación completa (Full Bump 0.75): fast tap comparison                */
/* -------------------------------------------------------------------------- */
function FullBumpDemo({ wallpaper, theme, optical }: MotionDemoProps) {
  const ctrlRef = useRef<GlassCanvasController | null>(null);
  const rafRef = useRef<number | null>(null);
  const lastTsRef = useRef<number | null>(null);
  const leftBarRef = useRef<HTMLDivElement | null>(null);
  const rightBarRef = useRef<HTMLDivElement | null>(null);
  const leftLabelRef = useRef<HTMLButtonElement | null>(null);
  const rightLabelRef = useRef<HTMLButtonElement | null>(null);

  const normalPress = useRef<SpringState>({ value: 0, velocity: 0 });
  const materialPress = useRef<SpringState>({ value: 0, velocity: 0 });
  const normalDown = useRef(false);
  const materialDown = useRef(false);
  const waitRelease = useRef(false);

  const render = useCallback((ts: number) => {
    const dt = lastTsRef.current === null ? 1 / 60 : Math.min(0.05, (ts - lastTsRef.current) / 1000);
    lastTsRef.current = ts;
    let moving = false;

    if (waitRelease.current && materialPress.current.value >= MOTION.pressReleaseThreshold) {
      waitRelease.current = false;
      materialDown.current = false;
    }

    const nTarget = normalDown.current ? 1 : 0;
    const mTarget = materialDown.current || waitRelease.current ? 1 : 0;
    if (stepSpring(normalPress.current, nTarget, ACTOR_SPRING, dt)) moving = true;
    if (stepSpring(materialPress.current, mTarget, ACTOR_SPRING, dt)) moving = true;

    const baseW = 0.34;
    const baseH = 0.34;
    const lScale = 1 + 0.12 * Math.max(0, normalPress.current.value);
    const rScale = 1 + 0.12 * Math.max(0, materialPress.current.value);

    const shapes: GlassShapeRect[] = [
      {
        x: 0.28 - (baseW * lScale) * 0.5,
        y: 0.45 - (baseH * lScale) * 0.5,
        w: baseW * lScale,
        h: baseH * lScale,
        radius: 30 - 16 * Math.max(0, normalPress.current.value),
        focused: normalPress.current.value > 0.15,
        focusAmt: Math.max(0, Math.min(1, normalPress.current.value)),
      },
      {
        x: 0.72 - (baseW * rScale) * 0.5,
        y: 0.45 - (baseH * rScale) * 0.5,
        w: baseW * rScale,
        h: baseH * rScale,
        radius: 30 - 16 * Math.max(0, materialPress.current.value),
        focused: materialPress.current.value > 0.15,
        focusAmt: Math.max(0, Math.min(1, materialPress.current.value)),
      },
    ];

    if (leftBarRef.current) {
      leftBarRef.current.style.width = `${(Math.max(0, Math.min(1, normalPress.current.value)) * 100).toFixed(1)}%`;
    }
    if (rightBarRef.current) {
      rightBarRef.current.style.width = `${(Math.max(0, Math.min(1, materialPress.current.value)) * 100).toFixed(1)}%`;
    }
    if (leftLabelRef.current) {
      leftLabelRef.current.style.transform = `scale(${lScale.toFixed(3)})`;
    }
    if (rightLabelRef.current) {
      rightLabelRef.current.style.transform = `scale(${rScale.toFixed(3)})`;
    }

    ctrlRef.current?.renderFrame(shapes, null);
    if (moving) {
      rafRef.current = requestAnimationFrame(render);
    } else {
      rafRef.current = null;
      lastTsRef.current = null;
    }
  }, []);

  const wake = useCallback(() => {
    if (rafRef.current === null) {
      lastTsRef.current = null;
      rafRef.current = requestAnimationFrame(render);
    }
  }, [render]);

  const tapTimersRef = useRef<number[]>([]);

  const scheduleTapTimeout = useCallback((fn: () => void, ms: number) => {
    const id = window.setTimeout(() => {
      tapTimersRef.current = tapTimersRef.current.filter((t) => t !== id);
      fn();
    }, ms);
    tapTimersRef.current.push(id);
  }, []);

  useEffect(() => {
    wake();
    return () => {
      if (rafRef.current !== null) cancelAnimationFrame(rafRef.current);
      tapTimersRef.current.forEach((id) => window.clearTimeout(id));
      tapTimersRef.current = [];
    };
  }, [wake, wallpaper, theme, optical]);

  const simulateFastTap = useCallback(() => {
    normalDown.current = true;
    materialDown.current = true;
    waitRelease.current = false;
    wake();
    scheduleTapTimeout(() => {
      normalDown.current = false;
      waitRelease.current = true;
      wake();
    }, 35);
  }, [wake, scheduleTapTimeout]);

  return (
    <DemoShell
      title="5. Pulsación completa (75 %)"
      spec="umbral = 0.75"
      description="Un toque rápido de 35 ms corta la animación en un botón normal, pero Material Glass completa al menos el 75 % de la presión antes de volver."
      hint="Haz clic rápido en Probar"
      onReplay={simulateFastTap}
    >
      <div className={`relative ${DEMO_CARD_HEIGHT} select-none`}>
        <MaterialGlassCanvas
          wallpaperSrc={wallpaper.src}
          meanHex={wallpaper.meanHex}
          glassStyle="material"
          theme={theme}
          shapes={[]}
          optical={optical}
          controllerRef={ctrlRef}
          className="absolute inset-0 h-full w-full"
        />

        <button
          ref={leftLabelRef}
          type="button"
          onClick={() => {
            normalDown.current = true;
            wake();
            scheduleTapTimeout(() => {
              normalDown.current = false;
              wake();
            }, 35);
          }}
          style={{ textShadow: textShadow(theme) }}
          className={`absolute left-[11%] top-[28%] z-10 flex h-[34%] w-[34%] items-center justify-center text-xs font-medium focus:outline-none ${textClass(theme)}`}
        >
          Sin umbral
        </button>

        <button
          ref={rightLabelRef}
          type="button"
          onClick={() => {
            materialDown.current = true;
            waitRelease.current = false;
            wake();
            scheduleTapTimeout(() => {
              waitRelease.current = true;
              wake();
            }, 35);
          }}
          style={{ textShadow: textShadow(theme) }}
          className={`absolute left-[55%] top-[28%] z-10 flex h-[34%] w-[34%] items-center justify-center text-xs font-semibold focus:outline-none ${textClass(theme)}`}
        >
          Umbral 75 %
        </button>

        <div className="pointer-events-none absolute bottom-4 left-[11%] z-10 w-[34%] space-y-1">
          <div className="h-1 w-full overflow-hidden rounded-full bg-white/20">
            <div ref={leftBarRef} className="h-full w-0 rounded-full bg-white/65" />
          </div>
        </div>
        <div className="pointer-events-none absolute bottom-4 left-[55%] z-10 w-[34%] space-y-1">
          <div className="relative h-1 w-full overflow-hidden rounded-full bg-white/20">
            <span className="absolute left-[75%] top-0 h-full w-[1.5px] bg-white/60" />
            <div ref={rightBarRef} className="h-full w-0 rounded-full bg-white" />
          </div>
        </div>
      </div>
    </DemoShell>
  );
}

/* -------------------------------------------------------------------------- */
/* 6. Indicador líquido para fila de TV (alternativa para Plume Launcher)     */
/* -------------------------------------------------------------------------- */
function TvLiquidLensDemo({ wallpaper, theme, optical }: MotionDemoProps) {
  const ctrlRef = useRef<GlassCanvasController | null>(null);
  const rafRef = useRef<number | null>(null);
  const lastTsRef = useRef<number | null>(null);
  const fromIdx = useRef(0);
  const toIdx = useRef(0);
  const travel = useRef<SpringState>({ value: 1, velocity: 0 });
  const itemRefs = useRef<(HTMLButtonElement | null)[]>([]);

  const tvItems = [
    { label: 'Cine', icon: Film },
    { label: 'TV', icon: Tv },
    { label: 'Música', icon: Music },
    { label: 'Apps', icon: LayoutGrid },
  ];
  const centers = [0.18, 0.393, 0.606, 0.82];

  const render = useCallback((ts: number) => {
    const dt = lastTsRef.current === null ? 1 / 60 : Math.min(0.05, (ts - lastTsRef.current) / 1000);
    lastTsRef.current = ts;
    const moving = stepSpring(travel.current, 1, EXPAND_SPRING, dt);

    const t = Math.max(0, Math.min(1, travel.current.value));
    const stretch = Math.sin(Math.min(1, t) * Math.PI); // stretches cleanly mid-flight, crisp at rest
    const cx = centers[fromIdx.current] + (centers[toIdx.current] - centers[fromIdx.current]) * travel.current.value;

    const tileW = 0.175;
    const tileH = 0.36;
    const lensW = tileW * (1 + 0.32 * stretch);
    const lensH = tileH * (1 - 0.08 * stretch);

    // One liquid Material Glass lens traveling behind static TV icons
    const shapes: GlassShapeRect[] = [
      {
        x: cx - lensW * 0.5,
        y: 0.5 - lensH * 0.5,
        w: lensW,
        h: lensH,
        radius: 28,
        focused: true,
        focusAmt: 1,
      },
    ];

    for (let i = 0; i < tvItems.length; i++) {
      const el = itemRefs.current[i];
      if (!el) continue;
      const proximity = Math.max(0, 1 - Math.abs(centers[i] - cx) / 0.18);
      el.style.opacity = (0.76 + 0.24 * proximity).toFixed(2);
    }

    ctrlRef.current?.renderFrame(shapes, null);
    if (moving) {
      rafRef.current = requestAnimationFrame(render);
    } else {
      rafRef.current = null;
      lastTsRef.current = null;
    }
  }, []);

  const wake = useCallback(() => {
    if (rafRef.current === null) {
      lastTsRef.current = null;
      rafRef.current = requestAnimationFrame(render);
    }
  }, [render]);

  useEffect(() => {
    wake();
    return () => {
      if (rafRef.current !== null) cancelAnimationFrame(rafRef.current);
    };
  }, [wake, wallpaper, theme, optical]);

  const moveTo = useCallback(
    (next: number) => {
      if (next === toIdx.current) return;
      fromIdx.current = toIdx.current;
      toIdx.current = next;
      travel.current = { value: 0, velocity: 0 };
      wake();
    },
    [wake],
  );

  const replay = useCallback(() => {
    const next = (toIdx.current + 1) % tvItems.length;
    moveTo(next);
  }, [moveTo]);

  return (
    <DemoShell
      title="6. Lente líquida viajera (TV)"
      spec="opción para fila de apps"
      description="Las apps se quedan completamente quietas y una sola lente de cristal líquido se estira al viajar y se vuelve nítida al llegar a la app elegida."
      hint="Pasa el cursor o pulsa en un icono"
      onReplay={replay}
    >
      <div className={`relative ${DEMO_CARD_HEIGHT} select-none`}>
        <MaterialGlassCanvas
          wallpaperSrc={wallpaper.src}
          meanHex={wallpaper.meanHex}
          glassStyle="material"
          theme={theme}
          shapes={[]}
          optical={optical}
          controllerRef={ctrlRef}
          className="absolute inset-0 h-full w-full"
        />
        <div className="absolute inset-x-[7.5%] top-[32%] bottom-[32%] z-10 grid grid-cols-4">
          {tvItems.map(({ label, icon: Icon }, i) => (
            <button
              key={label}
              ref={(el) => {
                itemRefs.current[i] = el;
              }}
              type="button"
              onMouseEnter={() => moveTo(i)}
              onFocus={() => moveTo(i)}
              onClick={() => moveTo(i)}
              style={{
                textShadow:
                  theme === 'dark'
                    ? '0 1px 10px rgba(0,0,0,0.88), 0 0 3px rgba(0,0,0,0.72)'
                    : '0 1px 10px rgba(255,255,255,0.92)',
                opacity: i === 0 ? 1 : 0.76,
              }}
              className={`flex flex-col items-center justify-center gap-1 text-[11px] font-medium focus:outline-none ${textClass(theme)}`}
            >
              <Icon className="h-4 w-4 sm:h-5 sm:w-5" strokeWidth={1.9} />
              <span>{label}</span>
            </button>
          ))}
        </div>
      </div>
    </DemoShell>
  );
}

export function MaterialMotionGallery({ wallpaper, theme, optical }: MotionDemoProps) {
  return (
    <section
      id="animaciones"
      className="mx-auto w-full max-w-[1200px] scroll-mt-16 border-t border-white/10 py-14"
    >
      <div className="mb-8 flex flex-col gap-2 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h2 className="font-display text-2xl font-semibold tracking-tight text-[#F4F5F7] sm:text-3xl">
            Catálogo de animaciones Material Glass
          </h2>
          <p className="mt-1.5 max-w-2xl text-sm text-[#A1A7B3]">
            Cada ejemplo reproduce un comportamiento real de <span className="font-mono text-xs text-[#D1D5DB]">motion.md</span> con
            refracción WebGL en vivo sobre el fondo seleccionado arriba.
          </p>
        </div>
      </div>

      <div className="grid grid-cols-1 gap-5 md:grid-cols-2 lg:grid-cols-3">
        <ConnectedGroupDemo wallpaper={wallpaper} theme={theme} optical={optical} />
        <SweepPressDemo wallpaper={wallpaper} theme={theme} optical={optical} />
        <TravelMergeDemo wallpaper={wallpaper} theme={theme} optical={optical} />
        <ChoreographedFabDemo wallpaper={wallpaper} theme={theme} optical={optical} />
        <FullBumpDemo wallpaper={wallpaper} theme={theme} optical={optical} />
        <TvLiquidLensDemo wallpaper={wallpaper} theme={theme} optical={optical} />
      </div>
    </section>
  );
}
