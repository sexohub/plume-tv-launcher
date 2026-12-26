import { useEffect, useRef, useState, type MutableRefObject } from 'react';
import type {
  GlassShapeRect,
  GlassStyleId,
  LiquidMergeState,
  OpticalParams,
  ThemeMode,
} from '../types/preview';
import { coverCropUv, glassTintRgb, materialGlassMetrics } from '../utils/glassMath';

const VERT_SRC = `
  attribute vec2 aPos;
  varying vec2 vUv;
  void main() {
    vUv = vec2(aPos.x * 0.5 + 0.5, 0.5 - aPos.y * 0.5);
    gl_Position = vec4(aPos, 0.0, 1.0);
  }
`;

// Faithful GLSL port of MATERIAL_GLASS_AGSL from Plume Launcher's Glass.kt,
// extended with polynomial smooth-union (smin) for liquid travel merging between shapes.
const FRAG_SRC = `
  precision __FRAG_FLOAT_PRECISION__ float;

  varying vec2 vUv;

  uniform sampler2D uTex;
  uniform sampler2D uBlurTex;
  uniform vec2 uResolution;
  uniform vec4 uCrop; // scaleX, scaleY, offsetX, offsetY
  uniform int uMode; // 0=material, 1=frosted, 2=clear, 3=off
  uniform vec3 uTint;
  uniform float uTintRest;
  uniform float uTintLit;
  uniform float uLens;
  uniform float uOnePx; // px per TV dp
  uniform float uDark; // 1.0 dark, 0.0 light

  uniform float uStrengthDp;
  uniform float uAberrationDp;
  uniform float uLightAngle;
  uniform float uFresnelPower;
  uniform float uRimRest;
  uniform float uRimLit;

  const int MAX_SHAPES = 10;
  uniform int uShapeCount;
  uniform vec4 uRects[MAX_SHAPES]; // cx, cy, halfW, halfH (in px, top-left origin)
  uniform vec4 uMeta[MAX_SHAPES];  // cornerRadius, bevelPx, extrusionPx, focusAmt(0..1)
  uniform float uAlphas[MAX_SHAPES];

  // Liquid travel merge state (strictly 0 at rest)
  uniform float uMergePx;
  uniform int uMergeA;
  uniform int uMergeB;

  float sdRoundedRect(vec2 p, vec2 hs, float r) {
    float cr = clamp(r, 0.0, min(hs.x, hs.y));
    vec2 q = abs(p) - hs + cr;
    return -(length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - cr);
  }

  // Smooth max for positive-inside SDFs (exact equivalent of -smin(-a, -b, k))
  float smax(float a, float b, float k) {
    float h = max(k - abs(a - b), 0.0) / max(k, 0.0001);
    return max(a, b) + h * h * k * 0.25;
  }

  float heightFromDist(float d, float bevelW, float extr) {
    float t = clamp(d / max(bevelW, 1.0), 0.0, 1.0);
    return extr * sqrt(max(0.0, 1.0 - (1.0 - t) * (1.0 - t)));
  }

  float heightAtSingle(vec2 point, vec2 center, vec2 hs, float r, float bevelW, float extr) {
    return heightFromDist(sdRoundedRect(point - center, hs, r), bevelW, extr);
  }

  vec3 normalAtSingle(vec2 point, vec2 center, vec2 hs, float r, float bevelW, float extr) {
    float eps = max(1.5, 2.0 * uOnePx);
    float hL = heightAtSingle(point - vec2(eps, 0.0), center, hs, r, bevelW, extr);
    float hR = heightAtSingle(point + vec2(eps, 0.0), center, hs, r, bevelW, extr);
    float hD = heightAtSingle(point - vec2(0.0, eps), center, hs, r, bevelW, extr);
    float hU = heightAtSingle(point + vec2(0.0, eps), center, hs, r, bevelW, extr);
    return normalize(vec3(hL - hR, hD - hU, 2.0 * eps));
  }

  float sdPair(vec2 point, vec4 rA, vec4 mA, vec4 rB, vec4 mB, float k) {
    float dA = sdRoundedRect(point - rA.xy, rA.zw, mA.x);
    float dB = sdRoundedRect(point - rB.xy, rB.zw, mB.x);
    return smax(dA, dB, k);
  }

  vec3 normalAtPair(vec2 point, vec4 rA, vec4 mA, vec4 rB, vec4 mB, float k, float bevelW, float extr) {
    float eps = max(1.5, 2.0 * uOnePx);
    float hL = heightFromDist(sdPair(point - vec2(eps, 0.0), rA, mA, rB, mB, k), bevelW, extr);
    float hR = heightFromDist(sdPair(point + vec2(eps, 0.0), rA, mA, rB, mB, k), bevelW, extr);
    float hD = heightFromDist(sdPair(point - vec2(0.0, eps), rA, mA, rB, mB, k), bevelW, extr);
    float hU = heightFromDist(sdPair(point + vec2(0.0, eps), rA, mA, rB, mB, k), bevelW, extr);
    return normalize(vec3(hL - hR, hD - hU, 2.0 * eps));
  }

  vec2 toTexUv(vec2 pxPos) {
    vec2 norm = clamp(pxPos / uResolution, 0.0, 1.0);
    return vec2(norm.x * uCrop.x + uCrop.z, norm.y * uCrop.y + uCrop.w);
  }

  vec3 sampleBg(vec2 pxPos, bool blurred) {
    vec2 uv = toTexUv(pxPos);
    return blurred ? texture2D(uBlurTex, uv).rgb : texture2D(uTex, uv).rgb;
  }

  float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
  }

  vec3 shadeSurface(
    vec2 point,
    vec2 center,
    vec2 hs,
    float bevelW,
    float focused,
    float d,
    vec3 n
  ) {
    vec2 zoomedPoint = center + (point - center) / uLens;
    float tintA = mix(uTintRest, uTintLit, focused);

    if (uMode == 3) {
      float yGrad = clamp((point.y - (center.y - hs.y)) / max(hs.y * 2.0, 1.0), 0.0, 1.0);
      vec3 topC = uDark > 0.5
        ? mix(vec3(0.043), vec3(0.078), focused)
        : mix(vec3(0.886, 0.898, 0.914), vec3(1.0), focused);
      vec3 botC = uDark > 0.5
        ? mix(vec3(0.016), vec3(0.027), focused)
        : mix(vec3(0.847, 0.863, 0.882), vec3(1.0), focused);
      vec3 solid = mix(topC, botC, yGrad);
      float edge = smoothstep(2.0 * uOnePx, 0.0, d);
      return solid + vec3(edge * (uDark > 0.5 ? mix(0.08, 0.18, focused) : 0.0));
    }

    if (uMode == 1) {
      vec3 seen = sampleBg(zoomedPoint, true);
      vec3 toned = mix(seen, uTint, tintA);
      float grain = (hash12(point * 0.75) - 0.5) * 0.032;
      float topSheen = clamp(1.0 - (point.y - (center.y - hs.y)) / max(hs.y * 1.15, 1.0), 0.0, 1.0);
      float rim = smoothstep(2.0 * uOnePx, 0.0, d);
      float rimAmt = mix(0.18, 0.38, focused);
      return clamp(toned + grain + topSheen * mix(0.06, 0.12, focused) + vec3(rim * rimAmt), 0.0, 1.0);
    }

    if (uMode == 2) {
      vec3 seen = sampleBg(zoomedPoint, false);
      if (d <= bevelW * 0.7) {
        vec3 refr = refract(vec3(0.0, 0.0, 1.0), n, 1.0 / 1.32);
        seen = sampleBg(zoomedPoint + refr.xy * (12.0 * uOnePx), false);
      }
      vec3 tinted = mix(seen, uTint, tintA);
      float rim = smoothstep(2.2 * uOnePx, 0.0, d);
      float rimAmt = mix(0.26, 0.48, focused);
      return clamp(tinted + vec3(rim * rimAmt), 0.0, 1.0);
    }

    // Mode 0: Material Glass
    float eps = max(1.5, 2.0 * uOnePx);
    float innerA = uDark > 0.5 ? mix(0.24, 0.34, focused) : mix(0.30, 0.42, focused);
    if (d > bevelW + eps) {
      vec3 seen = sampleBg(zoomedPoint, false);
      vec3 softSeen = mix(seen, sampleBg(zoomedPoint, true), uDark > 0.5 ? 0.38 : 0.28);
      vec3 flatCol = mix(softSeen, uTint, innerA);
      float topSheen = clamp(1.0 - (point.y - (center.y - hs.y)) / max(hs.y * 1.35, 1.0), 0.0, 1.0);
      return clamp(flatCol + topSheen * mix(0.05, 0.12, focused), 0.0, 1.0);
    }

    vec3 viewDir = vec3(0.0, 0.0, 1.0);
    vec3 refracted = refract(viewDir, n, 1.0 / 1.45);
    float str = mix(uStrengthDp, uStrengthDp * 1.28, focused) * uOnePx;
    float ab = mix(uAberrationDp, uAberrationDp * 1.3, focused) * uOnePx;
    vec2 offset = refracted.xy * str;
    vec2 abOffset = refracted.xy * ab;

    vec2 pR = zoomedPoint + offset + abOffset;
    vec2 pG = zoomedPoint + offset;
    vec2 pB = zoomedPoint + offset - abOffset;

    float cr = mix(sampleBg(pR, false).r, sampleBg(pR, true).r, 0.42);
    float cg = mix(sampleBg(pG, false).g, sampleBg(pG, true).g, 0.42);
    float cb = mix(sampleBg(pB, false).b, sampleBg(pB, true).b, 0.42);
    vec3 tinted = mix(vec3(cr, cg, cb), uTint, innerA * 0.9);

    float fresnel = pow(max(0.0, 1.0 - dot(n, viewDir)), uFresnelPower);
    vec2 lightDir = vec2(cos(uLightAngle), sin(uLightAngle));
    vec2 rimDir = normalize(n.xy + vec2(1e-5, 0.0));
    float directional = pow(abs(dot(rimDir, lightDir)), 3.2);
    float rimFloor = mix(0.16, 0.28, focused);
    float rimStrength = mix(uRimRest, uRimLit, focused);
    float rim = fresnel * (rimFloor + (1.0 - rimFloor) * directional) * rimStrength * 0.85;

    float kiss = smoothstep(1.8 * uOnePx, 0.0, d) * mix(0.24, 0.46, focused);
    float topSheen = clamp(1.0 - (point.y - (center.y - hs.y)) / max(hs.y * 1.25, 1.0), 0.0, 1.0);
    return clamp(tinted + vec3(rim + kiss) + topSheen * mix(0.05, 0.13, focused), 0.0, 1.0);
  }

  void main() {
    vec2 point = vUv * uResolution;
    vec3 col = sampleBg(point, false);

    float topScrim = (1.0 - smoothstep(0.0, 0.34, vUv.y)) * (uDark > 0.5 ? 0.34 : 0.06);
    float botScrim = smoothstep(0.56, 1.0, vUv.y) * (uDark > 0.5 ? 0.32 : 0.05);
    col *= (1.0 - max(topScrim, botScrim));

    bool hasMerge = uMergePx > 0.5 && uMergeA >= 0 && uMergeB >= 0 && uMergeA < uShapeCount && uMergeB < uShapeCount && uMergeA != uMergeB;
    vec4 pairRA = vec4(0.0), pairMA = vec4(0.0), pairRB = vec4(0.0), pairMB = vec4(0.0);
    float pairAlpha = 1.0;

    if (hasMerge) {
      for (int i = 0; i < MAX_SHAPES; i++) {
        if (i == uMergeA) { pairRA = uRects[i]; pairMA = uMeta[i]; pairAlpha = min(pairAlpha, uAlphas[i]); }
        if (i == uMergeB) { pairRB = uRects[i]; pairMB = uMeta[i]; pairAlpha = min(pairAlpha, uAlphas[i]); }
      }
    }

    for (int i = 0; i < MAX_SHAPES; i++) {
      if (i >= uShapeCount) break;
      if (hasMerge && (i == uMergeA || i == uMergeB)) continue;

      vec2 center = uRects[i].xy;
      vec2 hs = uRects[i].zw;
      float r = uMeta[i].x;
      float bevelW = uMeta[i].y;
      float extr = uMeta[i].z;
      float focused = uMeta[i].w;
      float alpha = uAlphas[i];

      float d = sdRoundedRect(point - center, hs, r);
      if (d < 0.0 && d > -18.0 * uOnePx) {
        float sh = exp(d / (mix(6.5, 10.5, focused) * uOnePx)) * mix(0.22, 0.38, focused) * alpha;
        col *= (1.0 - sh);
      }

      float mask = smoothstep(-0.8 * uOnePx, 0.8 * uOnePx, d) * alpha;
      if (mask > 0.001) {
        vec3 n = (uMode == 3 || uMode == 1 || d > bevelW + max(1.5, 2.0 * uOnePx))
          ? vec3(0.0, 0.0, 1.0)
          : normalAtSingle(point, center, hs, r, bevelW, extr);
        vec3 glassCol = shadeSurface(point, center, hs, bevelW, focused, d, n);
        col = mix(col, glassCol, mask);
      }
    }

    // Draw the liquid smooth-merged traveling pair as ONE unified glass SDF surface
    if (hasMerge) {
      float d = sdPair(point, pairRA, pairMA, pairRB, pairMB, uMergePx);
      float dA = sdRoundedRect(point - pairRA.xy, pairRA.zw, pairMA.x);
      float dB = sdRoundedRect(point - pairRB.xy, pairRB.zw, pairMB.x);
      float wB = clamp(0.5 + (dB - dA) / max(uMergePx * 1.6, 1.0), 0.0, 1.0);
      float bevelW = mix(pairMA.y, pairMB.y, wB);
      float extr = mix(pairMA.z, pairMB.z, wB);
      float focused = max(pairMA.w, pairMB.w) * 0.85 + mix(pairMA.w, pairMB.w, wB) * 0.15;
      vec2 center = mix(pairRA.xy, pairRB.xy, wB);
      vec2 hs = mix(pairRA.zw, pairRB.zw, wB);

      if (d < 0.0 && d > -20.0 * uOnePx) {
        float sh = exp(d / (mix(7.0, 11.0, focused) * uOnePx)) * mix(0.24, 0.40, focused) * pairAlpha;
        col *= (1.0 - sh);
      }

      float mask = smoothstep(-0.8 * uOnePx, 0.8 * uOnePx, d) * pairAlpha;
      if (mask > 0.001) {
        vec3 n = (uMode == 3 || uMode == 1 || d > bevelW + max(1.5, 2.0 * uOnePx))
          ? vec3(0.0, 0.0, 1.0)
          : normalAtPair(point, pairRA, pairMA, pairRB, pairMB, uMergePx, bevelW, extr);
        vec3 glassCol = shadeSurface(point, center, hs, bevelW, focused, d, n);
        col = mix(col, glassCol, mask);
      }
    }

    gl_FragColor = vec4(col, 1.0);
  }
`;

export interface GlassCanvasController {
  renderFrame: (shapes: GlassShapeRect[], merge?: LiquidMergeState | null) => void;
}

/* -------------------------------------------------------------------------- */
/* Shared wallpaper cache (decoded & blurred once per URL across all cards)   */
/* -------------------------------------------------------------------------- */
interface LoadedWallpaper {
  img: HTMLImageElement;
  blurCanvas: HTMLCanvasElement;
}

const wallpaperCache = new Map<string, Promise<LoadedWallpaper>>();

function makeBlurredCanvas(img: HTMLImageElement, blurAmount = 18): HTMLCanvasElement {
  const c = document.createElement('canvas');
  c.width = 480;
  c.height = 270;
  const ctx = c.getContext('2d');
  if (ctx) {
    if ('filter' in ctx) {
      ctx.filter = `blur(${blurAmount}px) saturate(1.22)`;
    }
    ctx.drawImage(img, -20, -20, c.width + 40, c.height + 40);
  }
  return c;
}

function loadWallpaper(src: string): Promise<LoadedWallpaper> {
  const cached = wallpaperCache.get(src);
  if (cached) return cached;
  const promise = new Promise<LoadedWallpaper>((resolve, reject) => {
    const img = new Image();
    img.crossOrigin = 'anonymous';
    img.referrerPolicy = 'no-referrer';
    img.onload = () => resolve({ img, blurCanvas: makeBlurredCanvas(img, 18) });
    img.onerror = (err) => {
      wallpaperCache.delete(src);
      reject(err);
    };
    img.src = src;
  });
  wallpaperCache.set(src, promise);
  return promise;
}

/* -------------------------------------------------------------------------- */
/* Global WebGL context pool (prevents exceeding mobile browser limits)       */
/* -------------------------------------------------------------------------- */
interface PoolEntry {
  id: number;
  visible: boolean;
  lastUsed: number;
  evict: () => void;
}

let nextEntryId = 1;
const activePool = new Map<number, PoolEntry>();

function isMobileLikeViewport(): boolean {
  if (typeof window === 'undefined') return false;
  return (
    window.matchMedia?.('(pointer: coarse)').matches ||
    Math.min(window.innerWidth, window.innerHeight) < 768
  );
}

function maxActiveContexts(): number {
  // Mobile browsers (Chrome Android, Safari iOS) evict active WebGL contexts at ~8.
  // Keeping the cap well below that avoids sad-face / blank white lost-context canvases.
  return isMobileLikeViewport() ? 4 : 8;
}

function acquirePoolSlot(id: number, visible: boolean, evict: () => void): void {
  const existing = activePool.get(id);
  if (existing) {
    existing.visible = visible;
    existing.lastUsed = performance.now();
    existing.evict = evict;
    return;
  }

  const limit = maxActiveContexts();
  while (activePool.size >= limit) {
    let victim: PoolEntry | null = null;
    for (const entry of activePool.values()) {
      if (!victim) {
        victim = entry;
      } else if (victim.visible && !entry.visible) {
        victim = entry;
      } else if (victim.visible === entry.visible && entry.lastUsed < victim.lastUsed) {
        victim = entry;
      }
    }
    if (!victim) break;
    activePool.delete(victim.id);
    victim.evict();
  }

  activePool.set(id, { id, visible, lastUsed: performance.now(), evict });
}

function releasePoolSlot(id: number): void {
  activePool.delete(id);
}

function updatePoolVisibility(id: number, visible: boolean): void {
  const entry = activePool.get(id);
  if (entry) {
    entry.visible = visible;
    if (visible) entry.lastUsed = performance.now();
  }
}

function compileShader(gl: WebGLRenderingContext, type: number, source: string): WebGLShader | null {
  const s = gl.createShader(type);
  if (!s) return null;
  gl.shaderSource(s, source);
  gl.compileShader(s);
  if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) {
    gl.deleteShader(s);
    return null;
  }
  return s;
}

function applyCssFallbackShapes(
  layer: HTMLDivElement | null,
  containerW: number,
  shapes: GlassShapeRect[],
  glassStyle: GlassStyleId,
  theme: ThemeMode,
  meanHex: string,
): void {
  if (!layer) return;
  const count = Math.min(shapes.length, 10);
  while (layer.children.length > count) {
    layer.lastElementChild?.remove();
  }
  while (layer.children.length < count) {
    const el = document.createElement('div');
    el.style.position = 'absolute';
    el.style.pointerEvents = 'none';
    el.style.boxSizing = 'border-box';
    layer.appendChild(el);
  }

  const [tr, tg, tb] = glassTintRgb(meanHex, theme === 'dark');
  const r255 = Math.round(tr * 255);
  const g255 = Math.round(tg * 255);
  const b255 = Math.round(tb * 255);
  const onePx = containerW > 0 ? containerW / 960 : 1;

  for (let i = 0; i < count; i++) {
    const s = shapes[i];
    const el = layer.children[i] as HTMLDivElement;
    const focus = s.focusAmt !== undefined ? s.focusAmt : s.focused ? 1 : 0;
    const alpha = s.alpha ?? 1;
    const baseBg =
      glassStyle === 'off'
        ? theme === 'dark'
          ? `rgba(18, 20, 24, ${0.88 + 0.08 * focus})`
          : `rgba(232, 236, 240, ${0.9 + 0.08 * focus})`
        : glassStyle === 'clear'
          ? `rgba(${r255}, ${g255}, ${b255}, ${(0.08 + 0.08 * focus).toFixed(3)})`
          : glassStyle === 'frosted'
            ? `rgba(${r255}, ${g255}, ${b255}, ${(0.34 + 0.14 * focus).toFixed(3)})`
            : `rgba(${r255}, ${g255}, ${b255}, ${(0.22 + 0.14 * focus).toFixed(3)})`;

    const blur =
      glassStyle === 'off' ? 'none' : glassStyle === 'clear' ? 'blur(2px)' : glassStyle === 'frosted' ? 'blur(14px)' : 'blur(10px) saturate(1.25)';

    el.style.left = `${(s.x * 100).toFixed(2)}%`;
    el.style.top = `${(s.y * 100).toFixed(2)}%`;
    el.style.width = `${(s.w * 100).toFixed(2)}%`;
    el.style.height = `${(s.h * 100).toFixed(2)}%`;
    el.style.borderRadius = `${Math.max(4, s.radius * onePx).toFixed(1)}px`;
    el.style.background = baseBg;
    el.style.backdropFilter = blur;
    (el.style as CSSStyleDeclaration & { webkitBackdropFilter?: string }).webkitBackdropFilter = blur;
    el.style.border = `1px solid rgba(255, 255, 255, ${(0.18 + 0.28 * focus).toFixed(2)})`;
    el.style.boxShadow =
      focus > 0.25
        ? 'inset 0 1px 0 rgba(255,255,255,0.42), 0 10px 24px rgba(0,0,0,0.32)'
        : 'inset 0 1px 0 rgba(255,255,255,0.22), 0 4px 14px rgba(0,0,0,0.22)';
    el.style.opacity = alpha.toFixed(3);
  }
}

interface MaterialGlassCanvasProps {
  wallpaperSrc: string;
  meanHex: string;
  glassStyle: GlassStyleId;
  theme: ThemeMode;
  shapes: GlassShapeRect[];
  optical: OpticalParams;
  merge?: LiquidMergeState | null;
  controllerRef?: MutableRefObject<GlassCanvasController | null>;
  className?: string;
}

export function MaterialGlassCanvas({
  wallpaperSrc,
  meanHex,
  glassStyle,
  theme,
  shapes,
  optical,
  merge = null,
  controllerRef,
  className = '',
}: MaterialGlassCanvasProps) {
  const entryIdRef = useRef<number>(0);
  if (entryIdRef.current === 0) entryIdRef.current = nextEntryId++;

  const containerRef = useRef<HTMLDivElement | null>(null);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const fallbackLayerRef = useRef<HTMLDivElement | null>(null);

  const [inView, setInView] = useState(false);
  const [webglEnabled, setWebglEnabled] = useState(false);
  const [webglPainted, setWebglPainted] = useState(false);
  const [webglBlocked, setWebglBlocked] = useState(false);
  const [restoreTick, setRestoreTick] = useState(0);

  const lastFrameRef = useRef<{ shapes: GlassShapeRect[]; merge: LiquidMergeState | null }>({
    shapes,
    merge,
  });

  const stateRef = useRef<{
    gl: WebGLRenderingContext;
    prog: WebGLProgram;
    tex: WebGLTexture;
    blurTex: WebGLTexture;
    locs: Record<string, WebGLUniformLocation | null>;
    imgW: number;
    imgH: number;
  } | null>(null);

  const propsRef = useRef({ glassStyle, theme, meanHex, optical });
  propsRef.current = { glassStyle, theme, meanHex, optical };

  const paintedRef = useRef(false);
  const drawRef = useRef<(s: GlassShapeRect[], m: LiquidMergeState | null) => void>(() => {});

  drawRef.current = (frameShapes, frameMerge) => {
    lastFrameRef.current = { shapes: frameShapes, merge: frameMerge };
    const { glassStyle: gs, theme: th, meanHex: mh, optical: opt } = propsRef.current;

    const canvas = canvasRef.current;
    const st = stateRef.current;
    if (!canvas || !st || st.imgW === 0) {
      applyCssFallbackShapes(
        fallbackLayerRef.current,
        containerRef.current?.clientWidth ?? 0,
        frameShapes,
        gs,
        th,
        mh,
      );
      return;
    }

    const dprLimit = isMobileLikeViewport() ? 1.5 : 2;
    const dpr = Math.min(window.devicePixelRatio || 1, dprLimit);
    const cssW = canvas.clientWidth;
    const cssH = canvas.clientHeight;
    if (cssW <= 0 || cssH <= 0) return;

    const targetW = Math.round(cssW * dpr);
    const targetH = Math.round(cssH * dpr);
    if (canvas.width !== targetW || canvas.height !== targetH) {
      canvas.width = targetW;
      canvas.height = targetH;
    }

    const { gl, prog, locs } = st;
    if (gl.isContextLost()) {
      applyCssFallbackShapes(fallbackLayerRef.current, cssW, frameShapes, gs, th, mh);
      return;
    }

    gl.viewport(0, 0, targetW, targetH);
    gl.useProgram(prog);

    const crop = coverCropUv(st.imgW, st.imgH, targetW, targetH);
    gl.uniform2f(locs.uResolution, targetW, targetH);
    gl.uniform4f(locs.uCrop, crop.scaleX, crop.scaleY, crop.offsetX, crop.offsetY);

    const modeMap: Record<GlassStyleId, number> = { material: 0, frosted: 1, clear: 2, off: 3 };
    gl.uniform1i(locs.uMode, modeMap[gs]);

    const tint = glassTintRgb(mh, th === 'dark');
    gl.uniform3f(locs.uTint, tint[0], tint[1], tint[2]);

    const restAlpha = gs === 'frosted' ? 0.34 : gs === 'clear' ? 0.08 : 0.2;
    const litAlpha = gs === 'frosted' ? 0.46 : gs === 'clear' ? 0.14 : 0.3;
    gl.uniform1f(locs.uTintRest, restAlpha);
    gl.uniform1f(locs.uTintLit, litAlpha);
    gl.uniform1f(locs.uLens, gs === 'material' ? 1.06 : gs === 'clear' ? 1.1 : 1.0);

    const onePx = targetW / 960;
    gl.uniform1f(locs.uOnePx, onePx);
    gl.uniform1f(locs.uDark, th === 'dark' ? 1.0 : 0.0);
    gl.uniform1f(locs.uStrengthDp, opt.strengthDp);
    gl.uniform1f(locs.uAberrationDp, opt.aberrationDp);
    gl.uniform1f(locs.uLightAngle, (opt.lightAngleDeg * Math.PI) / 180);
    gl.uniform1f(locs.uFresnelPower, opt.fresnelPower);
    gl.uniform1f(locs.uRimRest, opt.rimStrengthRest);
    gl.uniform1f(locs.uRimLit, opt.rimStrengthLit);

    const count = Math.min(frameShapes.length, 10);
    gl.uniform1i(locs.uShapeCount, count);

    const rectsData = new Float32Array(40);
    const metaData = new Float32Array(40);
    const alphaData = new Float32Array(10);

    for (let i = 0; i < count; i++) {
      const s = frameShapes[i];
      const pxX = s.x * targetW;
      const pxY = s.y * targetH;
      const pxW = s.w * targetW;
      const pxH = s.h * targetH;
      const heightDp = Math.min(pxW, pxH) / onePx;
      const { bevelDp, extrusionDp } = materialGlassMetrics(heightDp);

      rectsData[i * 4 + 0] = pxX + pxW * 0.5;
      rectsData[i * 4 + 1] = pxY + pxH * 0.5;
      rectsData[i * 4 + 2] = pxW * 0.5;
      rectsData[i * 4 + 3] = pxH * 0.5;

      metaData[i * 4 + 0] = s.radius * onePx;
      metaData[i * 4 + 1] = bevelDp * onePx;
      metaData[i * 4 + 2] = extrusionDp * onePx;
      metaData[i * 4 + 3] = s.focusAmt !== undefined ? s.focusAmt : s.focused ? 1.0 : 0.0;

      alphaData[i] = s.alpha ?? 1.0;
    }

    gl.uniform4fv(locs.uRects, rectsData);
    gl.uniform4fv(locs.uMeta, metaData);
    gl.uniform1fv(locs.uAlphas, alphaData);

    const mergePx = gs === 'material' && frameMerge ? frameMerge.mergeDp * onePx : 0;
    gl.uniform1f(locs.uMergePx, mergePx);
    gl.uniform1i(locs.uMergeA, frameMerge ? frameMerge.pairA : -1);
    gl.uniform1i(locs.uMergeB, frameMerge ? frameMerge.pairB : -1);

    gl.activeTexture(gl.TEXTURE0);
    gl.bindTexture(gl.TEXTURE_2D, st.tex);
    gl.uniform1i(locs.uTex, 0);

    gl.activeTexture(gl.TEXTURE1);
    gl.bindTexture(gl.TEXTURE_2D, st.blurTex);
    gl.uniform1i(locs.uBlurTex, 1);

    gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);

    if (!paintedRef.current) {
      paintedRef.current = true;
      setWebglPainted(true);
    }
  };

  useEffect(() => {
    if (!controllerRef) return;
    controllerRef.current = {
      renderFrame: (s, m = null) => drawRef.current(s, m),
    };
    return () => {
      controllerRef.current = null;
    };
  }, [controllerRef]);

  // Observe viewport visibility so offscreen cards release their WebGL context on mobile
  useEffect(() => {
    const el = containerRef.current;
    if (!el) return;
    if (typeof IntersectionObserver === 'undefined') {
      setInView(true);
      return;
    }
    const io = new IntersectionObserver(
      (entries) => {
        const visible = entries.some((entry) => entry.isIntersecting);
        setInView(visible);
        updatePoolVisibility(entryIdRef.current, visible);
      },
      { rootMargin: '80px 0px', threshold: 0.01 },
    );
    io.observe(el);
    return () => io.disconnect();
  }, []);

  // Coordinate active WebGL slot with global LRU pool
  useEffect(() => {
    const id = entryIdRef.current;
    if (webglBlocked) {
      releasePoolSlot(id);
      setWebglEnabled(false);
      return;
    }

    if (inView) {
      acquirePoolSlot(id, true, () => {
        paintedRef.current = false;
        setWebglPainted(false);
        setWebglEnabled(false);
      });
      setWebglEnabled(true);
    } else if (isMobileLikeViewport()) {
      releasePoolSlot(id);
      paintedRef.current = false;
      setWebglPainted(false);
      setWebglEnabled(false);
    }
  }, [inView, webglBlocked, restoreTick]);

  // Ensure pool slot is freed on unmount
  useEffect(() => {
    const id = entryIdRef.current;
    return () => {
      releasePoolSlot(id);
    };
  }, []);

  // Init WebGL only while this card holds an active pool slot
  useEffect(() => {
    if (!webglEnabled || webglBlocked) return;
    const canvas = canvasRef.current;
    if (!canvas) return;

    let disposed = false;

    const gl = canvas.getContext('webgl', {
      alpha: false,
      antialias: false,
      depth: false,
      stencil: false,
      preserveDrawingBuffer: false,
      powerPreference: 'default',
    });
    if (!gl) {
      setWebglBlocked(true);
      return;
    }

    const onContextLost = (e: Event) => {
      e.preventDefault();
      if (disposed) return;
      stateRef.current = null;
      paintedRef.current = false;
      setWebglPainted(false);
      setWebglEnabled(false);
      releasePoolSlot(entryIdRef.current);
      applyCssFallbackShapes(
        fallbackLayerRef.current,
        containerRef.current?.clientWidth ?? 0,
        lastFrameRef.current.shapes,
        propsRef.current.glassStyle,
        propsRef.current.theme,
        propsRef.current.meanHex,
      );
    };

    const onContextRestored = () => {
      if (disposed) return;
      setRestoreTick((t) => t + 1);
    };

    canvas.addEventListener('webglcontextlost', onContextLost, false);
    canvas.addEventListener('webglcontextrestored', onContextRestored, false);

    const highPrec = gl.getShaderPrecisionFormat(gl.FRAGMENT_SHADER, gl.HIGH_FLOAT);
    const fragPrecision = highPrec && highPrec.precision > 0 ? 'highp' : 'mediump';
    const fragSource = FRAG_SRC.replace('__FRAG_FLOAT_PRECISION__', fragPrecision);

    const vs = compileShader(gl, gl.VERTEX_SHADER, VERT_SRC);
    const fs = compileShader(gl, gl.FRAGMENT_SHADER, fragSource);
    if (!vs || !fs) {
      if (vs) gl.deleteShader(vs);
      if (fs) gl.deleteShader(fs);
      setWebglBlocked(true);
      return () => {
        disposed = true;
        canvas.removeEventListener('webglcontextlost', onContextLost);
        canvas.removeEventListener('webglcontextrestored', onContextRestored);
      };
    }

    const prog = gl.createProgram();
    if (!prog) {
      gl.deleteShader(vs);
      gl.deleteShader(fs);
      setWebglBlocked(true);
      return () => {
        disposed = true;
        canvas.removeEventListener('webglcontextlost', onContextLost);
        canvas.removeEventListener('webglcontextrestored', onContextRestored);
      };
    }
    gl.attachShader(prog, vs);
    gl.attachShader(prog, fs);
    gl.linkProgram(prog);
    if (!gl.getProgramParameter(prog, gl.LINK_STATUS)) {
      gl.deleteProgram(prog);
      gl.deleteShader(vs);
      gl.deleteShader(fs);
      setWebglBlocked(true);
      return () => {
        disposed = true;
        canvas.removeEventListener('webglcontextlost', onContextLost);
        canvas.removeEventListener('webglcontextrestored', onContextRestored);
      };
    }

    const buf = gl.createBuffer();
    gl.bindBuffer(gl.ARRAY_BUFFER, buf);
    gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 1, -1, -1, 1, 1, 1]), gl.STATIC_DRAW);
    const aPos = gl.getAttribLocation(prog, 'aPos');
    gl.enableVertexAttribArray(aPos);
    gl.vertexAttribPointer(aPos, 2, gl.FLOAT, false, 0, 0);

    const makeTex = () => {
      const t = gl.createTexture()!;
      gl.bindTexture(gl.TEXTURE_2D, t);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
      return t;
    };

    const tex = makeTex();
    const blurTex = makeTex();

    const names = [
      'uTex',
      'uBlurTex',
      'uResolution',
      'uCrop',
      'uMode',
      'uTint',
      'uTintRest',
      'uTintLit',
      'uLens',
      'uOnePx',
      'uDark',
      'uStrengthDp',
      'uAberrationDp',
      'uLightAngle',
      'uFresnelPower',
      'uRimRest',
      'uRimLit',
      'uShapeCount',
      'uRects',
      'uMeta',
      'uAlphas',
      'uMergePx',
      'uMergeA',
      'uMergeB',
    ];
    const locs: Record<string, WebGLUniformLocation | null> = {};
    for (const name of names) locs[name] = gl.getUniformLocation(prog, name);

    stateRef.current = { gl, prog, tex, blurTex, locs, imgW: 0, imgH: 0 };

    const ro = new ResizeObserver(() =>
      drawRef.current(lastFrameRef.current.shapes, lastFrameRef.current.merge),
    );
    ro.observe(canvas);

    return () => {
      disposed = true;
      ro.disconnect();
      canvas.removeEventListener('webglcontextlost', onContextLost);
      canvas.removeEventListener('webglcontextrestored', onContextRestored);
      if (!gl.isContextLost()) {
        gl.deleteTexture(tex);
        gl.deleteTexture(blurTex);
        gl.deleteBuffer(buf);
        gl.deleteProgram(prog);
        gl.deleteShader(vs);
        gl.deleteShader(fs);
        // Immediately return the WebGL context slot to mobile browsers.
        gl.getExtension('WEBGL_lose_context')?.loseContext();
      }
      stateRef.current = null;
      paintedRef.current = false;
    };
  }, [webglEnabled, webglBlocked, restoreTick]);

  // Upload shared cached wallpaper texture whenever WebGL activates or source changes
  useEffect(() => {
    if (!webglEnabled || webglBlocked) return;
    const st = stateRef.current;
    if (!st || st.gl.isContextLost()) return;
    let cancelled = false;
    loadWallpaper(wallpaperSrc)
      .then(({ img, blurCanvas }) => {
        if (cancelled || !stateRef.current || stateRef.current.gl.isContextLost()) return;
        const { gl, tex, blurTex } = stateRef.current;
        stateRef.current.imgW = img.naturalWidth;
        stateRef.current.imgH = img.naturalHeight;

        gl.bindTexture(gl.TEXTURE_2D, tex);
        gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, img);

        gl.bindTexture(gl.TEXTURE_2D, blurTex);
        gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, blurCanvas);

        drawRef.current(lastFrameRef.current.shapes, lastFrameRef.current.merge);
      })
      .catch(() => {
        if (!cancelled) setWebglBlocked(true);
      });
    return () => {
      cancelled = true;
    };
  }, [wallpaperSrc, webglEnabled, webglBlocked, restoreTick]);

  // Re-render on prop changes (and update CSS fallback whenever WebGL isn't painted yet)
  useEffect(() => {
    if (controllerRef) {
      drawRef.current(lastFrameRef.current.shapes, lastFrameRef.current.merge);
    } else {
      drawRef.current(shapes, merge);
    }
  }, [glassStyle, theme, shapes, merge, optical, meanHex, controllerRef, webglEnabled, webglPainted]);

  const showFallback = !webglEnabled || !webglPainted || webglBlocked;
  const scrimBg =
    theme === 'dark'
      ? 'linear-gradient(to bottom, rgba(0,0,0,0.34) 0%, rgba(0,0,0,0) 34%, rgba(0,0,0,0) 56%, rgba(0,0,0,0.32) 100%)'
      : 'linear-gradient(to bottom, rgba(0,0,0,0.06) 0%, rgba(0,0,0,0) 34%, rgba(0,0,0,0) 56%, rgba(0,0,0,0.05) 100%)';

  return (
    <div
      ref={containerRef}
      className={`overflow-hidden bg-[#11151B] ${className}`}
      style={{
        backgroundImage: `url(${wallpaperSrc})`,
        backgroundSize: 'cover',
        backgroundPosition: 'center',
      }}
      aria-hidden="true"
    >
      {webglEnabled && !webglBlocked && (
        <canvas
          ref={canvasRef}
          className={`block h-full w-full transition-opacity duration-200 ${
            webglPainted ? 'opacity-100' : 'opacity-0'
          }`}
        />
      )}
      <div
        className={`pointer-events-none absolute inset-0 ${showFallback ? 'opacity-100' : 'opacity-0'}`}
        style={{ background: scrimBg }}
      >
        <div ref={fallbackLayerRef} className="absolute inset-0" />
      </div>
    </div>
  );
}
