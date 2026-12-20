import {
  off,
  polar,
  mix,
  clamp,
  smooth,
  register,
  bent,
  reach,
  extend,
  shift,
  profile,
  seat,
  box,
  rod,
  pad,
  stand,
  plate,
  loopBand,
  anchor,
  gear,
  fixed,
} from './rig.mjs';

const ankle = [0, 221];
function squat(p, f, t, id) {
  const smith = id.startsWith('smith'),
    heel = id.startsWith('heel'),
    single = /pistol|shrimp|skater|single-leg/.test(id);
  const boxSquat = /box|chair/.test(id),
    assisted = /assisted|shrimp/.test(id);
  const jump = id === 'jump-squat',
    load = jump ? clamp(1 - 1.5 * t) : t;
  const up = jump ? 65 * smooth((t - 0.62) / 0.38) : 0;
  const a = [0, 221 - up - (heel ? 8 : 0)];
  const hip = [-(smith ? 56 : boxSquat ? 77 : 65) * load, a[1] - 221 + load * (boxSquat ? 107 : 118)];
  const s = polar(hip, 125, -90 + load * (smith ? 24 : single ? 38 : 31));
  const leg = bent(hip, a, heel ? 15 : jump ? up * 0.27 : 0);
  if (!jump) fixed(p, a);
  if (heel) box(p, -18, 230, 25, 12);
  if (boxSquat) seat(p, -136, 133, 88, 105, id.includes('chair') ? 120 : 0);
  if (smith) stand(p, 0, -180, 237);
  let hand = extend(s, jump ? 14 + 52 * t : 4);
  if (/goblet|landmine/.test(id))
    hand = [off(s, 12, 67), off(s, 39, 22), id === 'landmine-squat' ? 'plate' : 'db'];
  if (id === 'landmine-squat') rod(p, [345, 235], hand[1], 11);
  if (/back-squat|smith/.test(id)) hand = [off(s, -30, 52), off(s, -10, -7), 'bar'];
  if (id === 'front-squat') hand = [off(s, 68, 3), off(s, 26, -7), 'bar'];
  if (assisted) {
    stand(p, 145, -75, 238);
    rod(p, [77, -15], [145, -15], 9);
    hand = reach(s, [99, -15], 1);
  }
  if (id === 'belt-squat') {
    box(p, -110, 239, 210, 18);
    rod(p, hip, [0, 239], 8);
  }
  const farLeg = single
    ? /shrimp|skater/.test(id)
      ? [off(hip, -49, 89), off(hip, -150, 60 - 48 * t), 102]
      : [polar(hip, 109, -17 + 13 * t), polar(hip, 219, -17 + 13 * t), -72]
    : shift(leg, 23, 0);
  if (id === 'banded-squat') loopBand(p, mix(hip, leg[0], 0.72), off(mix(hip, leg[0], 0.72), 35, 0), 13);
  profile(p, f, { h: hip, s, nearside: leg, farLeg, hand, look: 10 * load });
  if (id === 'belt-squat' || id === 'banded-squat') {
    const v = id === 'belt-squat' ? off(hip, 0, -16) : mix(hip, leg[0], 0.72);
    loopBand(p, off(v, -19, 0), off(v, 38, -7), 12);
  }
}
function split(p, f, t, id) {
  const stationary = id.includes('split-squat'),
    smith = id.startsWith('smith');
  const elevated = id.includes('bulgarian'),
    block = /deficit|front-foot/.test(id);
  const step = stationary ? 1 : smooth(t / 0.55),
    bend = stationary ? t : smooth((t - 0.23) / 0.77);
  const lead = id === 'forward-lunge',
    travel = lead ? step * 178 : 0;
  const a = [travel, block ? 194 : 221],
    hip = [
      travel - 93 * step,
      a[1] - (stationary ? 190 : 221) + bend * (stationary ? 89 : 109) + (!stationary ? step * 28 : 0),
    ];
  const s = polar(hip, 125, -86 + 6 * bend);
  const trailing = [
    travel - (elevated ? 271 : stationary ? 190 : 186) * step - 10,
    (block ? 194 : 221) +
      step * (block ? 27 : 0) -
      (elevated ? 99 : 26) * step -
      (lead || stationary ? 0 : 21 * Math.sin(step * Math.PI)),
  ];
  if (lead) trailing[0] = -12;
  if (!lead) fixed(p, a);
  if (block) box(p, -37, 212, 103, 28);
  if (elevated) seat(p, -321, 156, 95, 83);
  if (smith) stand(p, -80, -188, 239);
  const hand = smith
    ? [off(s, -42, 45), off(s, -10, -8), 'bar']
    : lead
      ? [off(s, -25, 61), off(s, 26, 27)]
      : extend(s, 92, 86, 'db');
  profile(p, f, {
    h: hip,
    s,
    nearside: bent(hip, a),
    farLeg: bent(hip, trailing, elevated ? 119 : 60 * step),
    hand,
    look: 3,
  });
}
function hinge(p, f, t, id) {
  const single = /single|airplane/.test(id),
    deep = /barbell-deadlift|trap-bar/.test(id),
    rack = id === 'rack-pull';
  const swing = id === 'kettlebell-swing',
    smith = id.startsWith('smith');
  const u = swing ? 1 - t : id === 'hip-airplane' ? 1 : t;
  const h = [-94 * u, (deep ? 114 : rack ? 43 : single ? 26 : 56) * u];
  const s = polar(h, 125, -90 + (deep ? 49 : rack ? 43 : single ? 82 : 64) * u);
  let hand = extend(
    s,
    82 + 11 * u,
    82 + 11 * u,
    /dumbbell|single/.test(id) ? 'db' : id.startsWith('kettlebell') ? 'kb' : 'bar',
  );
  if (smith) stand(p, 27, -165, 238);
  if (rack) {
    stand(p, 95, -144, 238);
    rod(p, [-3, 159], [94, 159]);
  }
  if (id === 'barbell-deadlift' || smith) hand = reach(s, [37, s[1] + 137], 1, 'bar');
  if (id === 'good-morning') hand = [off(s, -50, 45), off(s, -16, -8), 'bar'];
  if (swing) hand = extend(s, 132 - 135 * t, 129 - 135 * t, 'kb');
  if (id === 'cable-pull-through') {
    stand(p, -222, -50, 235);
    hand = extend(s, 99 + 20 * t, 98 + 26 * t);
    anchor(p, [-221, 208], hand[1]);
  }
  if (id === 'hip-airplane') hand = [off(s, -42, 30 + 32 * t), off(h, 24, 26 - 40 * t)];
  if (id.startsWith('landmine')) rod(p, [372, 238], hand[1], 10);
  if (id.startsWith('trap')) {
    hand = extend(s, 88, 90);
    rod(p, off(hand[1], -59, 0), off(hand[1], 59, 0), 8);
  }
  let farLeg;
  if (single) {
    const a = id === 'hip-airplane' ? 184 - 21 * t : 117 + 61 * u;
    farLeg = [polar(h, 111, a), polar(h, 222, a), a - 36];
  }
  fixed(p, ankle);
  profile(p, f, {
    h,
    s,
    nearside: bent(h, ankle),
    farLeg,
    hand,
    look: 54 * u,
    farHand: single ? extend(s, id === 'hip-airplane' ? 20 - 55 * t : 75) : null,
  });
  if (id.startsWith('trap')) plate(p, off(hand[1], 53, 1), 41);
}
function calf(p, f, t, id) {
  const chair = /seated|chair/.test(id),
    machine = id === 'donkey-calf-raise';
  const a = off(polar([36, 238], 39, -156 + 38 * t), 0, -1);
  const h = chair ? [-112, 110] : off(a, 0, -220);
  const k = chair ? [0, 111] : off(h, 0, 110);
  const s = polar(h, 125, machine ? -22 : chair ? -78 : -90);
  let hand = extend(s, 69, 74);
  if (chair) {
    seat(p, -163, 136, 103, 102, id.includes('chair') ? 105 : 0);
    hand = reach(s, [-14, 90], 1);
    if (id === 'seated-calf-raise') {
      rod(p, [-48, 70], [149, 70], 13);
      stand(p, 149, 65, 240);
      plate(p, [116, 71]);
      pad(p, [-55, 89], [-12, 89]);
    }
  } else {
    const w = machine ? [188, 57] : [104, -45];
    stand(p, w[0], w[1] - 20, 238);
    hand = reach(s, w);
    if (machine) {
      stand(p, -62, -70, 235);
      pad(p, off(h, -23, -32), off(h, 35, -32));
      rod(p, off(h, -22, -32), [-62, -32]);
    }
  }
  if (!chair) box(p, 21, 239, 67, 21);
  fixed(p, [36, 238]);
  profile(p, f, {
    h,
    s,
    nearside: [k, a, 38 * t],
    hand,
    farLeg: id.includes('single') ? [off(h, -21, 107), off(h, -98, 182), 48] : shift([k, a, 38 * t], 17, 0),
  });
}
function stepBox(p, f, t, id) {
  const up = id === 'step-up',
    u = up ? t : 1 - t;
  const a = [29, 118],
    h = [-52 * (1 - u) + 22, -102 + 100 * (1 - u)],
    s = polar(h, 125, -76 - 12 * u);
  const free = [
    (up ? -61 : 103) + (up ? 75 : -47) * smooth((u - 0.23) / 0.77),
    221 - 103 * u - 20 * Math.sin(Math.PI * u),
  ];
  seat(p, -4, 136, 94, 100);
  fixed(p, a);
  profile(p, f, {
    h,
    s,
    nearside: bent(h, a),
    farLeg: bent(h, free),
    hand: up ? extend(s, 94, 85, 'db') : extend(s, 13 + 35 * u),
    look: 6,
  });
}
function kick(p, f, t, id) {
  const h = [0, 0],
    s = [32, -121],
    a = polar(h, 218, 99 + 44 * t),
    w = [154, -85];
  stand(p, 171, -160, 238);
  rod(p, w, [171, -85]);
  anchor(p, [171, 193], a, id.startsWith('banded'));
  fixed(p, ankle, w);
  profile(p, f, { h, s, nearside: [mix(h, a, 0.5), a, 29 * t], farLeg: bent(h, ankle), hand: reach(s, w) });
  loopBand(p, off(a, -8, -10), off(a, 10, -6));
}
function sissy(p, f, t) {
  const k = [6, 110],
    h = polar(k, 110, -91 - 52 * t),
    s = polar(h, 124, -91 - 52 * t);
  fixed(p, k, ankle);
  box(p, -89, 238, 166, 12);
  rod(p, [-20, 127], [-20, 235], 13);
  pad(p, [-18, 126], [-18, 157]);
  profile(p, f, { h, s, nearside: [k, ankle, 0], hand: extend(s, -14 - 40 * t) });
  p.oval(18, 210, 14, 14, gear);
}
export function legs(book) {
  register(
    book,
    'bodyweight-squat banded-squat goblet-squat heel-elevated-goblet-squat front-squat barbell-back-squat smith-machine-squat belt-squat pistol-squat assisted-pistol-squat shrimp-squat skater-squat single-leg-box-squat phoenix-chair-sit-to-stand landmine-squat',
    squat,
  );
  register(book, 'jump-squat', squat, 9, 1650);
  register(
    book,
    'split-squat bulgarian-split-squat front-foot-elevated-split-squat smith-machine-bulgarian-split-squat smith-machine-split-squat forward-lunge reverse-lunge deficit-reverse-lunge smith-machine-reverse-lunge',
    split,
    9,
    3600,
  );
  register(book, 'step-down step-up', stepBox);
  register(book, 'banded-kickback cable-kickback machine-glute-kickback', kick);
  register(book, 'sissy-squat', sissy);
  register(
    book,
    'barbell-deadlift trap-bar-deadlift good-morning dumbbell-romanian-deadlift romanian-deadlift smith-machine-romanian-deadlift landmine-romanian-deadlift single-leg-romanian-deadlift kettlebell-romanian-deadlift hip-airplane rack-pull cable-pull-through',
    hinge,
  );
  register(book, 'kettlebell-swing', hinge, 9, 1900);
  register(
    book,
    'calf-raise single-leg-calf-raise standing-calf-raise donkey-calf-raise seated-calf-raise insertional-chair-seated-neutral-heel-raise',
    calf,
    5,
    2700,
  );
}
