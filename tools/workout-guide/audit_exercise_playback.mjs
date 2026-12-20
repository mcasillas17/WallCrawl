#!/usr/bin/env node
/** Render every bundled pose offline. Emit one CSV row per sequence and fail on playback regressions. */
import assert from 'node:assert/strict';
import { readFile, readdir } from 'node:fs/promises';
import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';

const sharp = createRequire(new URL('./authoring/package.json', import.meta.url))('sharp');
const assets = new URL('../../app/src/main/assets/', import.meta.url);
const read = async name => JSON.parse(await readFile(new URL(name, assets), 'utf8'));
const variants = (await read('exercise-illustrations/index.json')).exercises;
const originals = (await read('workout-guide/catalog.json')).exercises;
const playback = await read('exercise-playback.json');
const sequences = [];
const motion = new Map();
for (const variant of ['female', 'male']) {
  const folder = 'exercise-motion/' + variant + '/';
  for (const id of await readdir(new URL(folder, assets))) {
    const dir = folder + id;
    assert(variants[id], 'No catalog entry for ' + dir);
    const count = (await readdir(new URL(dir + '/', assets))).length;
    assert(count > 3 && count <= 32, dir);
    const entry = motion.get(id) ?? { count };
    assert.equal(entry.count, count, 'Mismatched demonstrators for ' + id);
    entry[variant] = dir;
    motion.set(id, entry);
  }
}
for (const { male, female } of motion.values()) assert(male && female);

for (const [id, sets] of Object.entries(variants)) {
  for (const variant of ['female', 'male']) {
    const dir = 'exercise-illustrations/' + variant + '/' + id;
    assert.deepEqual(sets[variant], [1, 2, 3].map(i => dir + '/frame-' + i + '.svg'));
    sequences.push({ id, variant, dir });
  }
}
for (const { id, sourceSlug } of originals) {
  sequences.push({ id, variant: 'original', dir: 'workout-guide/assets/' + sourceSlug });
}
const directories = new Set(sequences.map(s => s.dir));
for (const dir of Object.keys(playback)) assert(directories.has(dir), 'Unknown playback entry ' + dir);

// Only use the bottom edge where a foot, a hand or a fixed base stays on the floor.
// Jumps, hanging exercises and floor work have different landmarks.
const grounded = new Set(`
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
`.trim().split(/\s+/));
const fixedStance = new Set(`
  hack-squat glute-bridge standing-band-external-rotation-at-side-zero-to-forty-five
  arnold-press barbell-back-squat barbell-bicep-curl bicep-curl bodyweight-squat
  dumbbell-lateral-raise dumbbell-shrug dumbbell-side-bend front-squat goblet-squat
  hammer-curl overhead-press push-press shrug standing-dumbbell-press
`.trim().split(/\s+/));

const size = 512;
async function measure(path) {
  const alpha = await sharp(fileURLToPath(new URL(path, assets))).resize(size, size)
    .ensureAlpha().extractChannel(3).raw().toBuffer();
  let left = size, right = 0, top = size, bottom = 0;
  for (let p = 0; p < alpha.length; p++) {
    if (alpha[p] <= 12) continue;
    const x = p % size, y = Math.floor(p / size);
    left = Math.min(left, x);
    right = Math.max(right, x + 1);
    top = Math.min(top, y);
    bottom = y + 1;
  }
  assert(bottom > top, 'Blank artwork ' + path);
  let min = size, max = 0;
  for (let p = Math.max(0, bottom - 52) * size; p < bottom * size; p++) {
    if (alpha[p] <= 12) continue;
    min = Math.min(min, p % size);
    max = Math.max(max, p % size + 1);
  }
  return { left, right, top, bottom, stance: (min + max) / 2 };
}

const spread = values => Math.max(...values) - Math.min(...values);
const errors = [];
let vertical = 0, horizontal = 0;
console.log('id,variant,frames,adjusted,floorBeforePx,floorAfterPx,stanceBeforePx,stanceAfterPx');
for (const { id, variant, dir } of sequences) {
  // Decode historical sources too, even where a new drawing replaces their playback.
  let source = await Promise.all([1, 2, 3].map(i => measure(dir + '/frame-' + i + '.svg')));
  const replacement = motion.get(id);
  if (replacement) {
    assert(!playback[dir], 'Stale playback entry ' + dir);
    const folder = replacement[variant === 'original' ? 'male' : variant];
    source = await Promise.all(Array.from({ length: replacement.count }, (_, i) =>
      measure(folder + '/frame-' + (i + 1) + '.svg')));
    for (const { left, top, right, bottom } of source) {
      assert(left > 0 && top > 0 && right < size && bottom < size, 'Clipped motion ' + folder);
    }
  }
  const poses = playback[dir] ?? source.map((_, i) => ({ frame: i + 1 }));
  assert(poses.length >= 1 && poses.length <= source.length, dir);
  assert.equal(new Set(poses.map(p => p.frame)).size, poses.length, dir);
  const corrected = poses.map(({ frame, x = 0, y = 0, scale = 1, opacity = 1, ...extra }) => {
    assert(Object.keys(extra).length === 0 && Number.isInteger(frame) && source[frame - 1], dir);
    assert([x, y, scale, opacity].every(Number.isFinite), dir);
    assert(Math.abs(x) <= .4 && Math.abs(y) <= .4 && scale >= .5 && scale <= 1.5, dir);
    assert(opacity >= .25 && opacity <= 1, dir);
    const { left, top, right, bottom, stance } = source[frame - 1];
    const project = (value, offset) => (value - size / 2) * scale + size * (.5 + offset);
    if (project(left, x) < 0 || project(top, y) < 0 ||
        project(right, x) > size || project(bottom, y) > size) errors.push(dir + ' clips frame ' + frame);
    return { bottom: project(bottom, y), stance: project(stance, x) };
  });
  function drift(landmark, limit) {
    const before = spread(source.map(p => p[landmark]));
    const after = spread(corrected.map(p => p[landmark]));
    if (after > limit) errors.push(dir + ' ' + landmark + ' drift ' + after.toFixed(2) + 'px');
    return [before, after.toFixed(2)];
  }
  const checkFloor = grounded.has(id) && poses.length > 1;
  const checkStance = fixedStance.has(id) && poses.length > 1;
  if (checkFloor) vertical++;
  if (checkStance) horizontal++;
  console.log([id, variant, poses.map(p => p.frame).join('-'), !!playback[dir],
    ...(checkFloor ? drift('bottom', 3) : ['', '']),
    ...(checkStance ? drift('stance', 5) : ['', ''])].join(','));
}
console.error(sequences.length + ' sequences, ' + vertical + ' floor checks, ' + horizontal + ' stance checks');
if (errors.length) {
  console.error(errors.join('\n'));
  process.exitCode = 1;
}
