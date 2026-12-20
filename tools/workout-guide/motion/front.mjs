import { gear, dark, ink, dir, perp } from './drawing.mjs';

export function frontLeg(p, hip, ankle, female) {
  const q = p.bone(hip, ankle, 202);
  q.path(
    'M-21 1Q-25 40 -16 79L-14 97Q-18 121 -12 146Q-7 176 -9 202L8 202Q8 177 15 143Q21 117 13 99L17 83Q34 26 23 1L16 -15L-16 -14Z',
    female ? gear : ink,
  );
  q.line('M-10 42Q-9 70 -4 79 M-7 91Q-1 100 6 92 M8 114Q11 125 6 142 M-8 183Q0 186 9 183');
  frontShoe(p, ankle);
}

export function frontShoe(p, ankle) {
  const shoe = p.at(ankle);
  shoe.path('M-9 -6Q-14 5 -13 16Q-8 23 15 19Q25 19 20 12L11 4L8 -6Q0 -10 -9 -6Z', dark);
  shoe.line('M-13 13Q6 19 20 13 M-6 -1L8 -1 M-4 4L9 4 M-3 8L11 8');
}

export function frontHead(p, y, female) {
  const q = p.at([256, y]);
  q.path('M-13 -30Q-9 -13 -25 -7L0 17L25 -7Q8 -13 13 -30Z');
  if (female) {
    q.oval(0, -67, 14, 12, dark);
    q.line('M-8 -72Q-1 -78 7 -71');
  }
  q.path(
    'M-21 -40Q-31 -47 -22 -29L-17 -27L-8 -16Q0 -10 8 -16L17 -27L22 -29Q31 -47 21 -40L22 -53Q19 -65 0 -65Q-19 -65 -22 -53Z',
  );
  q.path(
    female
      ? 'M-21 -37Q-35 -63 -8 -68Q27 -76 23 -39L17 -47Q10 -56 4 -58Q-14 -55 -21 -37Z'
      : 'M-21 -37Q-28 -46 -22 -59Q-18 -70 -5 -67Q17 -74 23 -59L21 -36L16 -51Q6 -49 -13 -54L-18 -46Z',
    dark,
  );
  q.line(female ? 'M-19 -53Q-16 -60 -6 -62' : 'M-14 -59L-6 -61');
}

export function frontTorso(p, y, female) {
  const q = p.at([256, y]);
  q.path(
    female
      ? 'M-16 -9L-44 1Q-53 13 -38 26Q-43 42 -28 51Q-22 74 -36 99L-43 119L0 140L43 119L36 99Q22 74 28 51Q43 42 38 26Q53 13 44 1L16 -9Q0 3 -16 -9Z'
      : 'M-18 -9L-55 1L-54 29Q-45 53 -38 65L-35 101L-45 116L0 131L45 116L35 101L38 65Q45 53 54 29L55 1L18 -9Q0 3 -18 -9Z',
  );
  if (female) {
    q.path(
      'M-29 -5L-20 -8Q-14 15 0 15Q14 15 20 -8L29 -5Q28 9 38 23Q45 38 30 45L30 53Q0 57 -30 53L-30 45Q-45 38 -38 23Q-28 9 -29 -5Z',
      dark,
    );
    q.line('M-31 44Q0 49 31 44 M-18 62L-15 75 M18 62L15 75 M0 74L0 77');
    q.path('M-32 89Q0 96 32 89Q49 110 47 142L10 148L0 135L-10 148L-47 142Q-49 110 -32 89Z', gear);
    q.line('M-38 102Q0 109 38 102 M-34 109Q-27 121 -24 138 M34 109Q27 121 24 138');
  } else {
    q.line(
      'M-43 30Q-27 43 -3 34L0 18L3 34Q27 43 43 30 M-33 8L-14 12 M33 8L14 12 M0 44L0 83 M-20 48L-4 50 M20 48L4 50 M-19 65L-4 66 M19 65L4 66 M-26 73L-17 92 M26 73L17 92',
    );
    q.path('M-36 97Q0 103 36 97L45 109L54 157L8 166L0 146L-8 166L-54 157L-45 109Z', gear);
    q.line('M-39 106Q0 112 39 106 M-28 111L-35 131 M28 111L35 131 M0 111L-5 123 M0 111L4 119');
  }
}

export function jack(p, female, t) {
  const jump = Math.sin(t * Math.PI),
    y = 117 - 28 * jump + 16 * t * t;
  for (const sign of [-1, 1]) {
    const q = p.at([256, 0], [0, 1], [sign, 0]);
    frontLeg(q, [24, y + 118], [18 + 87 * t, 451 - 33 * jump], female);
  }
  frontHead(p, y, female);
  frontTorso(p, y, female);
  // Forearms sweep in the horizontal plane, hands meeting in front of the chest.
  for (const sign of [-1, 1]) {
    const s = female ? 43 : 51,
      height = y + 10;
    const c = 1 - t;
    const elbow = [s + 69 * t - 22 * c, height + 25 * c],
      wrist = [9 + 185 * t, height + 5 * c];
    const a = p.at([256, 0], [0, 1], [sign, 0]);
    const width = female ? 0.85 : 1;
    const upper = a.bone([s, height], elbow, 70, width);
    upper.path('M-12 -7Q-27 4 -14 33Q-16 56 -11 72L11 72Q17 38 16 21Q25 4 10 -6Q0 -11 -12 -7Z');
    upper.line('M-11 13Q-7 26 -1 28 M8 32L5 54');
    const fore = a.bone(elbow, wrist, 65, width);
    fore.path('M-10 0Q-13 15 -7 65L7 65Q16 20 11 0Q0 -10 -10 0Z');
    fore.line('M-5 23L-3 47 M-7 56L7 56');
    const axis = dir(-90 + 88 * t);
    const palm = a.at(wrist, axis, perp(axis));
    palm.path('M-8 -3L-9 11Q-11 23 -6 29L-1 31Q9 32 10 26L10 12Q16 7 12 4L6 0Z');
    palm.line('M-4 13L-4 26 M1 14L1 28 M6 14L6 25');
  }
}
