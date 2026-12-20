import { Pen, mul, perp, dir, gear, dark, ink } from './drawing.mjs';

// The same continuous outline follows the thigh, kneecap, calf and ankle.
// Dress and muscle contours are separate paths so the joint has no visible seam.
export function leg(p, hip, knee, ankle, female, scale = 1) {
  const thigh = p.bone(hip, knee, 100, scale);
  const shin = p.bone(knee, ankle, 100, scale);
  const a = (x, y) => new Pen().bone(hip, knee, 100, scale).project(x, y);
  const b = (x, y) => new Pen().bone(knee, ankle, 100, scale).project(x, y);
  p.path(
    `M${a(-24, -10)}
    C${a(-39, 12)} ${a(-19, 48)} ${a(-16, 76)}
    Q${a(-12, 91)} ${b(-13, 8)}
    C${b(-19, 25)} ${b(-18, 35)} ${b(-13, 53)}
    Q${b(-7, 74)} ${b(-9, 100)} L${b(9, 100)}
    C${b(8, 77)} ${b(10, 55)} ${b(12, 37)}
    Q${b(15, 21)} ${b(14, 12)}
    C${b(16, 2)} ${a(17, 100)} ${a(14, 89)}
    C${a(19, 65)} ${a(31, 28)} ${a(22, -6)}
    Q${a(1, -29)} ${a(-24, -10)}Z`,
    female ? gear : ink,
  );
  thigh.line('M-17 9Q-7 23 11 24 M14 39Q13 61 6 75');
  if (!female) {
    thigh.path('M-27 -12 Q-39 1 -27 39 L-24 54 Q0 60 24 50 Q30 12 22 -9 Q-3 -32 -27 -12Z', gear);
    thigh.line('M-24 48Q-1 54 24 45 M-14 -3Q-18 15 -11 41');
  } else thigh.line('M-25 4Q-18 25 -13 50 M-15 72Q-10 84 -7 87');
  shin.line('M-9 18Q-10 39 -4 49 M6 5Q7 9 3 15');
  shin.line('M-9 87Q0 91 9 87');
}

export function shoe(p, ankle, angle = 0, scale = 1) {
  const axis = mul(dir(angle), scale);
  const q = p.at(ankle, perp(axis), axis);
  q.path(
    'M-10 -6Q-14 -3 -13 8L-13 14Q-10 18 4 17L34 17Q44 16 42 11Q41 6 30 5L18 0L11 -7Q8 -10 5 -6Q-2 -2 -10 -6Z',
    dark,
  );
  q.line('M-12 11Q3 14 14 12Q27 15 41 11 M13 -3L8 2 M19 0L15 5 M24 3L21 7');
  q.line('M-9 1Q-4 0 3 5L11 8');
}

export function torso(p, hip, shoulder, female, scale = 1) {
  const q = p.bone(shoulder, hip, 125, scale);
  q.path(
    female
      ? 'M-19 -7Q-38 2 -32 25C-28 49 -18 62 -21 78Q-23 90 -31 108Q-36 129 -14 140Q6 146 22 134Q27 116 21 98Q18 82 24 62L29 43Q47 36 32 15Q29 -6 12 -10Z'
      : 'M-22 -9Q-40 0 -38 21C-37 43 -22 63 -24 82L-30 110Q-34 131 -15 137Q6 143 24 128Q24 104 24 92C23 76 30 65 34 41Q45 20 30 1Q21 -13 10 -13Z',
  );
  if (female) {
    q.path(
      'M-20 -8Q-29 2 -28 12Q-22 27 -28 43L-27 51Q3 57 27 51L29 44Q47 37 32 15L17 -10L9 -9Q15 10 0 10L-12 4Z',
      dark,
    );
    q.line('M-26 44Q-1 49 28 44 M13 -4Q21 11 28 17 M12 65Q14 76 11 83');
  } else {
    q.line('M34 33Q24 40 11 33 M-22 26Q-14 48 -6 55 M9 47Q21 47 27 44 M8 64L23 62 M6 79L21 78 M0 60L-3 85');
  }
  q.path('M-26 92Q-5 99 22 96L24 113Q1 117 -31 108Z', gear, 2.2);
  q.line('M-28 100Q-4 106 22 103');
}

export function head(p, shoulder, angle, female, scale = 1) {
  const v = mul(dir(angle), scale);
  const q = p.at(shoulder, perp(v), v);
  q.path('M-14 -6L-9 -36L15 -33L14 -18L24 -6Q15 3 -4 1Z');
  if (female) {
    q.path('M-17 -56C-24 -73 -45 -62 -38 -50Q-40 -40 -26 -41L-17 -48Z', dark);
    q.line('M-34 -57Q-29 -63 -24 -57 M-32 -46Q-28 -46 -25 -50');
  }
  q.path(
    'M-16 -35Q-25 -51 -14 -63C-3 -74 18 -69 23 -55L23 -46L27 -38L23 -36L22 -30Q21 -22 16 -22L6 -23Q1 -24 -3 -30L-8 -33Z',
  );
  q.path(
    female
      ? 'M-15 -28Q-29 -48 -20 -60C-13 -73 12 -77 24 -57Q16 -54 11 -48L3 -41L0 -36L-8 -34L-10 -30Z'
      : 'M-15 -28L-22 -47Q-27 -62 -14 -65Q-7 -76 12 -69Q27 -69 25 -55Q12 -58 5 -54L2 -41L-5 -39L-8 -30Z',
    dark,
  );
  q.path('M1 -41C-7 -50 -11 -37 -2 -34L1 -35', ink, 1.8);
  q.line(female ? 'M-18 -55Q-8 -64 7 -63 M-19 -44L-14 -41' : 'M-16 -52L-5 -57 M-15 -47L-10 -48');
}

export function arm(p, shoulder, elbow, wrist, female, scale = 1) {
  const w = (female ? 0.84 : 1) * scale;
  const a = (x, y) => new Pen().bone(shoulder, elbow, 72, w).project(x, y);
  const b = (x, y) => new Pen().bone(elbow, wrist, 66, w).project(x, y);
  p.path(`M${a(-16, 1)}
    C${a(-23, 20)} ${a(-16, 47)} ${a(-11, 64)}
    Q${a(-16, 76)} ${b(-11, 9)}
    C${b(-16, 27)} ${b(-8, 47)} ${b(-7, 66)}
    L${b(7, 66)}
    C${b(8, 53)} ${b(17, 21)} ${b(11, 5)}
    Q${a(11, 60)} ${a(14, 51)}
    Q${a(19, 39)} ${a(16, 24)}
    C${a(26, -13)} ${a(-8, -24)} ${a(-16, 1)}Z`);
  p.bone(shoulder, elbow, 72, w).line('M-10 7Q-12 19 3 28 M10 32Q11 44 4 54');
  p.bone(elbow, wrist, 66, w).line('M-5 10Q1 17 -1 31 M6 56Q0 54 -7 56');
}

export function fist(p, point, scale = 1) {
  const q = p.at(point, [0, scale]);
  q.path('M-8 -8Q-4 -11 4 -8L10 -2L10 6Q7 12 -5 10L-10 5Z');
  q.line('M-5 -2L-5 6 M0 -2L0 7 M5 0L5 5');
}

export function dumbbell(p, point, scale = 1) {
  const q = p.at(point, [0, scale]);
  q.oval(6, -3, 20, 20, gear);
  q.oval(0, 0, 20, 20, dark);
  q.oval(0, 0, 13, 13, gear, 1.7);
  q.oval(0, 0, 4, 4, dark, 2);
}
