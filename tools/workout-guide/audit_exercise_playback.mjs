#!/usr/bin/env node
/** Render every bundled pose offline. Emit one CSV row per sequence and fail on playback regressions. */
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { createRequire } from 'node:module';
import { decode } from './motion/compile.mjs';
import { motions, stills } from './motion/catalog.mjs';

const sharp = createRequire(new URL('./authoring/package.json', import.meta.url))('sharp');
const assets = new URL('../../app/src/main/assets/', import.meta.url);
const read = async (name) => JSON.parse(await readFile(new URL(name, assets), 'utf8'));
const variants = (await read('exercise-illustrations/index.json')).exercises;
const originals = (await read('workout-guide/catalog.json')).exercises;
const playback = await read('exercise-playback.json');
const sequences = [];
assert.deepEqual([...motions.keys(), ...stills].sort(), Object.keys(variants).sort());
for (const [id, sets] of Object.entries(variants)) {
  for (const variant of ['female', 'male']) {
    const dir = 'exercise-illustrations/' + variant + '/' + id;
    assert.deepEqual(
      sets[variant],
      [1, 2, 3].map((i) => dir + '/frame-' + i + '.svg'),
    );
    sequences.push({ id, variant, dir });
  }
}
for (const { id, sourceSlug } of originals) {
  sequences.push({ id, variant: 'original', dir: 'workout-guide/assets/' + sourceSlug });
}
const directories = new Set(sequences.map((s) => s.dir));
for (const dir of Object.keys(playback)) assert(directories.has(dir), 'Unknown playback entry ' + dir);

// Only use the bottom edge where a foot, a hand or a fixed base stays on the floor.
// Jumps, hanging exercises and floor work have different landmarks.
const grounded = new Set(
  `
  ab-wheel hack-squat glute-bridge walking-lunge standing-band-external-rotation-at-side-zero-to-forty-five
  seated-anchored-band-ankle-dorsiflexion seated-anchored-band-ankle-inversion seated-anchored-band-ankle-eversion
  arm-circles arnold-press band-pull-apart banded-face-pull banded-row banded-squat
  banded-standing-hip-abduction banded-woodchop barbell-back-squat barbell-bicep-curl
  barbell-deadlift barbell-row bent-over-rear-delt-raise bicep-curl bodyweight-squat
  cable-fly cable-front-raise cable-lateral-raise cable-rear-delt-fly cable-triceps-pushdown
  cable-woodchop cross-body-shoulder-stretch drag-curl dumbbell-bent-over-row dumbbell-lateral-raise
  dumbbell-overhead-tricep-extension dumbbell-romanian-deadlift dumbbell-shrug dumbbell-side-bend
  dumbbell-sumo-deadlift dumbbell-sumo-squat front-raise front-squat goblet-squat good-morning
  hammer-curl handstand-push-up heel-elevated-goblet-squat kettlebell-romanian-deadlift
  kettlebell-swing meadows-row overhead-press pendlay-row plate-front-raise push-press rack-pull
  rear-delt-fly reverse-curl romanian-deadlift rope-hammer-curl rope-tricep-pushdown shrug
  single-arm-dumbbell-tricep-extension smith-machine-bulgarian-split-squat
  smith-machine-romanian-deadlift smith-machine-squat split-squat standing-dumbbell-press
  standing-dumbbell-scaption standing-isometric-gluteal-contraction standing-quad-stretch
  standing-straight-arm-band-shoulder-extension straight-arm-pulldown sumo-deadlift t-bar-row
  toe-touch trap-bar-deadlift tricep-kickback upright-row wall-handstand-push-up
`
    .trim()
    .split(/\s+/),
);
const fixedStance = new Set(
  `
  hack-squat glute-bridge standing-band-external-rotation-at-side-zero-to-forty-five
  arnold-press barbell-back-squat barbell-bicep-curl bicep-curl bodyweight-squat
  dumbbell-lateral-raise dumbbell-shrug dumbbell-side-bend front-squat goblet-squat
  hammer-curl overhead-press push-press shrug standing-dumbbell-press
`
    .trim()
    .split(/\s+/),
);

const size = 512;
async function measure(input, label) {
  const alpha = await sharp(input).resize(size, size).ensureAlpha().extractChannel(3).raw().toBuffer();
  let left = size,
    right = 0,
    top = size,
    bottom = 0;
  for (let p = 0; p < alpha.length; p++) {
    if (alpha[p] <= 12) continue;
    const x = p % size,
      y = Math.floor(p / size);
    left = Math.min(left, x);
    right = Math.max(right, x + 1);
    top = Math.min(top, y);
    bottom = y + 1;
  }
  assert(bottom > top, 'Blank artwork ' + label);
  let min = size,
    max = 0;
  for (let p = Math.max(0, bottom - 52) * size; p < bottom * size; p++) {
    if (alpha[p] <= 12) continue;
    min = Math.min(min, p % size);
    max = Math.max(max, (p % size) + 1);
  }
  return { left, right, top, bottom, stance: (min + max) / 2 };
}

const spread = (values) => Math.max(...values) - Math.min(...values);

function between(a, b) {
  const paths = [...b.matchAll(/ d="([^"]+)"/g)];
  let index = 0;
  return a.replace(/ d="([^"]+)"/g, (path) => {
    const xy = paths[index++][1].match(/-?[\d.]+/g).map(Number);
    let at = 0;
    return path.replace(/-?[\d.]+/g, (x) => String((Number(x) + xy[at++]) / 2));
  });
}

let vertical = 0,
  horizontal = 0,
  samples = 0;
console.log('id,variant,poses,samples,floorDriftPx,stanceDriftPx');
for (const { id, variant, dir } of sequences) {
  // Exercise the archived SVGs separately, including the pinned upstream originals.
  await Promise.all(
    [1, 2, 3].map(async (i) => {
      const file = dir + '/frame-' + i + '.svg';
      return measure(await readFile(new URL(file, assets)), file);
    }),
  );
  if (variant === 'original') continue;
  const spec = motions.get(id);
  if (!spec) {
    assert(stills.has(id));
    console.log([id, variant, 1, 1, '', ''].join(','));
    samples++;
    continue;
  }
  const file = 'exercise-motion/' + variant + '/' + id + '.svg';
  const frames = decode(await readFile(new URL(file, assets), 'utf8'), spec.n);
  const poses = [];
  for (const [i, frame] of frames.entries()) {
    poses.push(frame);
    if (spec.loop || i + 1 < frames.length) {
      const next = frames[(i + 1) % frames.length];
      assert(frame !== next, 'Duplicate pose ' + file + ' ' + i);
      poses.push(between(frame, next));
    }
  }
  const boxes = await Promise.all(
    poses.map(async (svg, i) => {
      const box = await measure(Buffer.from(svg), file + ' ' + i);
      const { left, top, right, bottom } = box;
      assert(left > 0 && top > 0 && right < size && bottom < size, 'Clipping ' + file + ' ' + i);
      return box;
    }),
  );
  samples += boxes.length;
  function drift(landmark, limit) {
    const value = spread(boxes.map((b) => b[landmark]));
    if (value > limit) {
      console.error(file, landmark, 'drift', value, 'px');
      process.exitCode = 1;
    }
    return value;
  }
  if (grounded.has(id)) vertical++;
  if (fixedStance.has(id)) horizontal++;
  console.log(
    [
      id,
      variant,
      frames.length,
      boxes.length,
      grounded.has(id) ? drift('bottom', 3) : '',
      fixedStance.has(id) ? drift('stance', 5) : '',
    ].join(','),
  );
}
console.error(samples + ' playback samples, ' + vertical + ' floor checks, ' + horizontal + ' stance checks');
