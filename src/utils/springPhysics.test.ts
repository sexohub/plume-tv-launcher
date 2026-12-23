import assert from 'node:assert/strict';
import test from 'node:test';
import {
  ACTOR_SPRING,
  REACTOR_SPRING,
  choreographExpansion,
  materialPressedCornerDp,
  stepSpring,
  travelMergeDp,
  type SpringState,
} from './springPhysics.ts';

test('actor spring converges crisply while reactor spring overshoots', () => {
  const actor: SpringState = { value: 0, velocity: 0 };
  const reactor: SpringState = { value: 0, velocity: 0 };
  let reactorPeak = 0;

  for (let i = 0; i < 180; i++) {
    stepSpring(actor, 1, ACTOR_SPRING, 1 / 60);
    stepSpring(reactor, 1, REACTOR_SPRING, 1 / 60);
    if (reactor.value > reactorPeak) reactorPeak = reactor.value;
  }

  assert.equal(actor.value, 1);
  assert.equal(reactor.value, 1);
  assert.ok(reactorPeak > 1.1, `expected bouncy reactor overshoot, got ${reactorPeak}`);
});

test('travelMergeDp is strictly zero at rest and peaks mid-flight', () => {
  assert.equal(travelMergeDp(0, 60), 0);
  assert.equal(travelMergeDp(1, 60), 0);
  assert.equal(travelMergeDp(0.5, 60), 60);
  assert.equal(travelMergeDp(-0.2, 60), 0);
  assert.equal(travelMergeDp(1.4, 60), 0);
});

test('choreographExpansion keeps content fade, widen, shrink, and travel synced', () => {
  const rest = choreographExpansion(0);
  assert.equal(rest.contentAlpha, 0);
  assert.equal(rest.widen, 0);
  assert.equal(rest.shrink, 1);
  assert.equal(rest.travel, 0);

  const mid = choreographExpansion(0.5);
  assert.equal(mid.contentAlpha, 0);
  assert.equal(mid.travel, 1);

  const open = choreographExpansion(1);
  assert.equal(open.contentAlpha, 1);
  assert.equal(open.widen, 1);
  assert.equal(open.shrink, 0);
  assert.equal(open.travel, 0);
});

test('materialPressedCornerDp interpolates and clamps all anchors', () => {
  assert.equal(materialPressedCornerDp(16), 8);
  assert.equal(materialPressedCornerDp(32), 8);
  assert.equal(materialPressedCornerDp(40), 12);
  assert.equal(materialPressedCornerDp(56), 16);
  assert.equal(materialPressedCornerDp(96), 20);
  assert.equal(materialPressedCornerDp(136), 24);
  assert.equal(materialPressedCornerDp(300), 24);
  assert.equal(materialPressedCornerDp(48), 14);
});
