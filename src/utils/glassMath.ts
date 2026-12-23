/**
 * Pure optical helpers ported directly from Plume Launcher's Glass.kt so the
 * browser preview matches the Android AGSL shader math and metrics.
 */
export interface MaterialMetrics {
  bevelDp: number;
  extrusionDp: number;
}

const ANCHORS: ReadonlyArray<[height: number, bevel: number, extrusion: number]> = [
  [32, 6, 2.5],
  [40, 8, 3],
  [56, 12, 4],
  [96, 20, 6],
];

export function materialGlassMetrics(heightDp: number): MaterialMetrics {
  if (heightDp <= ANCHORS[0][0]) {
    return { bevelDp: ANCHORS[0][1], extrusionDp: ANCHORS[0][2] };
  }
  const last = ANCHORS[ANCHORS.length - 1];
  if (heightDp >= last[0]) {
    return { bevelDp: last[1], extrusionDp: last[2] };
  }
  let lo = ANCHORS[0];
  let hi = ANCHORS[1];
  for (let i = 0; i < ANCHORS.length - 1; i++) {
    if (heightDp <= ANCHORS[i + 1][0]) {
      lo = ANCHORS[i];
      hi = ANCHORS[i + 1];
      break;
    }
  }
  const t = (heightDp - lo[0]) / (hi[0] - lo[0]);
  return {
    bevelDp: lo[1] + (hi[1] - lo[1]) * t,
    extrusionDp: lo[2] + (hi[2] - lo[2]) * t,
  };
}

export function hexToRgbNorm(hex: string): [number, number, number] {
  const clean = hex.replace('#', '');
  const n = parseInt(clean, 16);
  return [((n >> 16) & 255) / 255, ((n >> 8) & 255) / 255, (n & 255) / 255];
}

/** Port of Glass.kt's glassHue(): deep tinted charcoal for dark mode, soft tinted white for light mode. */
export function glassTintRgb(meanHex: string, dark: boolean): [number, number, number] {
  const [r, g, b] = hexToRgbNorm(meanHex);
  const grey = r * 0.299 + g * 0.587 + b * 0.114;
  const target = dark ? 28 / 255 : 244 / 255;
  const mixSat = dark ? 0.28 : 0.2;
  const clamp = (v: number) => Math.max(0, Math.min(1, v));
  return [
    clamp(target + (r - grey) * mixSat),
    clamp(target + (g - grey) * mixSat),
    clamp(target + (b - grey) * mixSat),
  ];
}

/** Computes cover crop transform mapping an image (imgW×imgH) into a target canvas (dstW×dstH). */
export function coverCropUv(
  imgW: number,
  imgH: number,
  dstW: number,
  dstH: number,
): { scaleX: number; scaleY: number; offsetX: number; offsetY: number } {
  if (imgW <= 0 || imgH <= 0 || dstW <= 0 || dstH <= 0) {
    return { scaleX: 1, scaleY: 1, offsetX: 0, offsetY: 0 };
  }
  const imgAspect = imgW / imgH;
  const dstAspect = dstW / dstH;
  if (imgAspect > dstAspect) {
    const scaleX = dstAspect / imgAspect;
    return { scaleX, scaleY: 1, offsetX: (1 - scaleX) / 2, offsetY: 0 };
  }
  const scaleY = imgAspect / dstAspect;
  return { scaleX: 1, scaleY, offsetX: 0, offsetY: (1 - scaleY) / 2 };
}
