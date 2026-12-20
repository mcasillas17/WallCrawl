import { rollout, hack, lunge, bridge } from './side.mjs';
import { jack } from './front.mjs';
import { dorsiflexion, turnFoot, rotation } from './band.mjs';
import { legs } from './legs.mjs';
import { strength } from './strength.mjs';
import { standing } from './standing.mjs';
import { floor } from './floor.mjs';
import { core } from './core.mjs';
import { cardio } from './cardio.mjs';
import { register } from './rig.mjs';

export const motions = new Map();
register(motions, 'ab-wheel', rollout, 7, 3600);
register(motions, 'hack-squat', hack, 5);
register(motions, 'walking-lunge', (p, f, t) => lunge(p, f, t * 16), 16, 4400, true);
register(motions, 'seal-jack', jack, 9, 1500);
register(motions, 'glute-bridge', bridge, 5, 3000);
register(motions, 'seated-anchored-band-ankle-dorsiflexion', dorsiflexion, 5);
register(motions, 'seated-anchored-band-ankle-inversion', (p, f, t) => turnFoot(p, f, t, true), 5);
register(motions, 'seated-anchored-band-ankle-eversion', (p, f, t) => turnFoot(p, f, t, false), 5);
register(motions, 'standing-band-external-rotation-at-side-zero-to-forty-five', rotation, 5);
for (const spec of motions.values()) spec.original = true;
for (const registerFamily of [legs, strength, standing, floor, core, cardio]) registerFamily(motions);

// Holds and the numbered sequence chart deliberately reuse a single existing
// illustration. There is no motion payload, duplicate asset or animation clock.
export const stills = new Set(
  `
active-hang bear-plank butterfly-stretch cable-pallof-hold childs-pose copenhagen-plank
cross-body-shoulder-stretch dead-hang doorway-chest-stretch hamstring-stretch hollow-body-hold
kneeling-hip-flexor-stretch l-sit-hold plank seated-forward-fold-stretch side-plank standing-quad-stretch
superman-hold wall-calf-stretch wall-sit supine-wall-supported-piriformis-stretch
pht-single-leg-calf-supported-isometric-hamstring-bridge seated-hand-resisted-cervical-rotation-isometric
seated-short-foot-arch-hold-no-toe-flexion seated-hand-assisted-plantar-fascia-stretch
wrist-extensor-stretch side-lying-isometric-hip-abduction-hold lying-piriformis-stretch tendon-gliding-sequence
`
    .trim()
    .split(/\s+/),
);
