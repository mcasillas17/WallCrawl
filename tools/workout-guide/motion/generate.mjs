import { mkdir, writeFile, readFile } from 'node:fs/promises';
import { Pen } from './drawing.mjs';
import { rollout, hack, lunge, bridge } from './side.mjs';
import { jack } from './front.mjs';
import { dorsiflexion, turnFoot, rotation } from './band.mjs';

const root = new URL('../../../app/src/main/assets/exercise-motion/', import.meta.url);
const sequences = [
  ['ab-wheel', rollout, 7],
  ['hack-squat', hack, 5],
  ['walking-lunge', lunge, 16],
  ['seal-jack', jack, 9],
  ['glute-bridge', bridge, 5],
  ['seated-anchored-band-ankle-dorsiflexion', dorsiflexion, 5],
  ['seated-anchored-band-ankle-inversion', (p, f, t) => turnFoot(p, f, t, true), 5],
  ['seated-anchored-band-ankle-eversion', (p, f, t) => turnFoot(p, f, t, false), 5],
  ['standing-band-external-rotation-at-side-zero-to-forty-five', rotation, 5],
];
for (const [id, draw, count] of sequences)
  for (const variant of ['male', 'female']) {
    const folder = new URL(variant + '/' + id + '/', root);
    if (!process.argv.includes('--check')) await mkdir(folder, { recursive: true });
    let topology;
    for (let i = 0; i < count; i++) {
      const pen = new Pen();
      draw(pen, variant === 'female', draw === lunge ? i : i / (count - 1));
      const signature = pen.layers.map(({d, fill, color, width}) =>
        [fill, color, width, d.replace(/-?[\d.]+/g, '#')].join(':')
      ).join(',');
      if (pen.svg().includes('NaN')) throw Error('Invalid coordinates for ' + id);
      if (topology && signature !== topology) throw Error('Incompatible poses ' + id + ' ' + i);
      topology = signature;
      const path = new URL('frame-' + (i + 1) + '.svg', folder);
      if (process.argv.includes('--check')) {
        if ((await readFile(path, 'utf8')) !== pen.svg()) throw Error('Stale ' + path);
      } else await writeFile(path, pen.svg());
    }
  }
