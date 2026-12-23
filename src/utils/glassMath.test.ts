import assert from 'node:assert/strict';
import test from 'node:test';
import { coverCropUv, glassTintRgb, materialGlassMetrics } from './glassMath.ts';

test('materialGlassMetrics matches Plume SizedAnchors and clamps', () => {
  assert.deepEqual(materialGlassMetrics(16), { bevelDp: 6, extrusionDp: 2.5 });
  assert.deepEqual(materialGlassMetrics(32), { bevelDp: 6, extrusionDp: 2.5 });
  assert.deepEqual(materialGlassMetrics(56), { bevelDp: 12, extrusionDp: 4 });
  assert.deepEqual(materialGlassMetrics(96), { bevelDp: 20, extrusionDp: 6 });
  assert.deepEqual(materialGlassMetrics(200), { bevelDp: 20, extrusionDp: 6 });
  const mid = materialGlassMetrics(48);
  assert.equal(mid.bevelDp, 10);
  assert.equal(mid.extrusionDp, 3.5);
});

test('glassTintRgb produces deep charcoal in dark mode and near-white in light mode', () => {
  const dark = glassTintRgb('#28A03C', true);
  const light = glassTintRgb('#28A03C', false);
  assert.ok(dark[1] > dark[0] && dark[1] > dark[2], 'keeps green hue in dark mode');
  assert.ok(dark[0] < 0.25 && dark[1] < 0.25, 'dark mode stays deep charcoal');
  assert.ok(light[1] > light[0] && light[1] > light[2], 'keeps green hue in light mode');
  assert.ok(light[0] > 0.85 && light[1] > 0.9, 'light mode stays near white');
});

test('coverCropUv centres mismatched aspects and guards zeros', () => {
  assert.deepEqual(coverCropUv(0, 0, 1280, 720), { scaleX: 1, scaleY: 1, offsetX: 0, offsetY: 0 });
  const wide = coverCropUv(3200, 1000, 1600, 900);
  assert.ok(wide.scaleX < 1 && wide.scaleY === 1);
  assert.ok(Math.abs(wide.offsetX * 2 + wide.scaleX - 1) < 1e-6);
  const tall = coverCropUv(900, 1600, 1600, 900);
  assert.ok(tall.scaleY < 1 && tall.scaleX === 1);
  assert.ok(Math.abs(tall.offsetY * 2 + tall.scaleY - 1) < 1e-6);
});
