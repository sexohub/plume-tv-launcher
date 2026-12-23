/**
 * Pure Material Glass fluid motion physics ported from MaterialGlass-main/docs/motion.md.
 * Zero framework dependencies so both the 60 fps web preview and unit tests share one solver.
 */
export const MOTION = {
  /** Uniform press/focus growth (1.12x from center). */
  pressScale: 1.12,
  /** Actor (active piece): responsive spatial spring. */
  actorStiffness: 220,
  actorDamping: 0.72,
  /** Reactor (neighboring pieces): softer, bouncier spring so gaps squeeze then shove clear. */
  reactorStiffness: 60,
  reactorDamping: 0.45,
  /** Fast spatial spring for corner-radius morphing. */
  cornerStiffness: 380,
  cornerDamping: 0.8,
  /** Expansion spring going out (low bounce, calm slow stiffness). */
  expandStiffness: 140,
  expandDamping: 0.62,
  /** Collapse spring coming in (no bounce, calm slow stiffness). */
  collapseStiffness: 165,
  collapseDamping: 0.96,
  /** Maximum liquid travel merge radius in dp (peaks mid-flight, strictly 0 at rest). */
  travelMergeMaxDp: 36,
  /** Quick taps wait until 75% into the press before releasing back. */
  pressReleaseThreshold: 0.75,
  /** Stagger delay between siblings in ms. */
  staggerMs: 40,
} as const;

export interface SpringState {
  value: number;
  velocity: number;
}

export interface SpringConfig {
  stiffness: number;
  damping: number;
  epsilon?: number;
}

export const ACTOR_SPRING: SpringConfig = {
  stiffness: MOTION.actorStiffness,
  damping: MOTION.actorDamping,
  epsilon: 0.0005,
};

export const REACTOR_SPRING: SpringConfig = {
  stiffness: MOTION.reactorStiffness,
  damping: MOTION.reactorDamping,
  epsilon: 0.0005,
};

export const CORNER_SPRING: SpringConfig = {
  stiffness: MOTION.cornerStiffness,
  damping: MOTION.cornerDamping,
  epsilon: 0.01,
};

export const EXPAND_SPRING: SpringConfig = {
  stiffness: MOTION.expandStiffness,
  damping: MOTION.expandDamping,
  epsilon: 0.0005,
};

export const COLLAPSE_SPRING: SpringConfig = {
  stiffness: MOTION.collapseStiffness,
  damping: MOTION.collapseDamping,
  epsilon: 0.0005,
};

/** Semi-implicit Euler damped harmonic oscillator with clamped substepping for 60–144 fps stability. */
export function stepSpring(
  state: SpringState,
  target: number,
  config: SpringConfig,
  dtSeconds: number,
): boolean {
  const eps = config.epsilon ?? 0.001;
  const clampedDt = Math.max(0, Math.min(dtSeconds, 0.05));
  if (clampedDt === 0) {
    return Math.abs(target - state.value) > eps || Math.abs(state.velocity) > eps;
  }

  // Two substeps guarantee stability even on very stiff corner morph springs at 60 Hz.
  const subSteps = 2;
  const h = clampedDt / subSteps;
  const c = 2 * config.damping * Math.sqrt(config.stiffness);

  for (let i = 0; i < subSteps; i++) {
    const force = (target - state.value) * config.stiffness - state.velocity * c;
    state.velocity += force * h;
    state.value += state.velocity * h;
  }

  const settled = Math.abs(target - state.value) <= eps && Math.abs(state.velocity) <= eps;
  if (settled) {
    state.value = target;
    state.velocity = 0;
    return false;
  }
  return true;
}

/**
 * Gooey in motion, crisp at rest:
 * merge = maxMergeDp * 4t(1 - t), peaking at t = 0.5 and strictly 0 at both ends.
 */
export function travelMergeDp(progress: number, maxMergeDp: number = MOTION.travelMergeMaxDp): number {
  const t = Math.max(0, Math.min(1, progress));
  return maxMergeDp * 4 * t * (1 - t);
}

/**
 * Choreographs all sub-phases of an expanding glass piece (such as Cue) from ONE spring driver.
 * Content fades out in the first 20% of collapse (and back in only after shapes pinch off).
 */
export function choreographExpansion(expansion: number): {
  contentAlpha: number;
  widen: number;
  shrink: number;
  travel: number;
} {
  const e = Math.max(0, Math.min(1, expansion));
  const collapse = 1 - e;
  return {
    contentAlpha: Math.max(0, Math.min(1, 1 - collapse / 0.2)),
    widen: Math.max(0, Math.min(1, (e - 0.6) / 0.4)),
    shrink: Math.max(0, Math.min(1, (collapse - 0.35) / 0.65)),
    travel: Math.max(0, Math.min(1, 4 * e * collapse)),
  };
}

const CORNER_ANCHORS: ReadonlyArray<[heightDp: number, cornerDp: number]> = [
  [32, 8],
  [40, 12],
  [56, 16],
  [96, 20],
  [136, 24],
];

/** Pressed corner radius in dp matching Material Glass's motion spec (32→8, 40→12, 56→16, 96→20, 136→24). */
export function materialPressedCornerDp(heightDp: number): number {
  if (heightDp <= CORNER_ANCHORS[0][0]) return CORNER_ANCHORS[0][1];
  const last = CORNER_ANCHORS[CORNER_ANCHORS.length - 1];
  if (heightDp >= last[0]) return last[1];
  for (let i = 0; i < CORNER_ANCHORS.length - 1; i++) {
    const lo = CORNER_ANCHORS[i];
    const hi = CORNER_ANCHORS[i + 1];
    if (heightDp <= hi[0]) {
      const t = (heightDp - lo[0]) / (hi[0] - lo[0]);
      return lo[1] + (hi[1] - lo[1]) * t;
    }
  }
  return last[1];
}
