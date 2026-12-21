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
  limb,
  upper,
  head,
  torso,
} from './rig.mjs';

const ankle = [0, 221];
function squat(p, f, t, id) {
  const smith = id.startsWith('smith'),
    heel = id.startsWith('heel'),
    single = /pistol|shrimp|skater|single-leg/.test(id);
  const boxSquat = /box|chair/.test(id),
    assisted = /assisted|shrimp/.test(id);
  if (id === 'phoenix-chair-sit-to-stand') t = 1 - t;
  const jump = id === 'jump-squat',
    load = jump ? clamp(1 - 1.5 * t) : t;
  const up = jump ? 65 * smooth((t - 0.62) / 0.38) : 0;
  const a = [0, 221 - up - (heel ? 8 : 0)];
  const hip = [
    -(id === 'landmine-squat' ? 120 : smith ? 56 : boxSquat ? 77 : 65) * load,
    a[1] - 221 + load * (boxSquat ? 107 : 108),
  ];
  const s = polar(hip, 125, -90 + load * (smith ? 24 : single ? 38 : 31));
  const leg = bent(hip, a, heel ? 15 : jump ? up * 0.27 : 0);
  if (!jump) fixed(p, a);
  if (heel) box(p, -18, 230, 25, 12);
  if (boxSquat) seat(p, -136, 133, 88, 105, id.includes('chair') ? 120 : 0);
  if (smith) stand(p, -15, -180, 237);
  let hand = extend(s, jump ? 14 + 52 * t : 4);
  if (/goblet|landmine/.test(id))
    hand = [off(s, 12, 67), off(s, 39, 22), id === 'landmine-squat' ? 'plate' : 'db'];
  if (id === 'landmine-squat') {
    // The free end follows a circular arc about the floor anchor.
    const pin = [455, 235];
    hand = reach(s, polar(pin, 538, 219 - 14 * t), 1, 'plate');
    rod(p, pin, hand[1], 11);
  }
  if (/back-squat|smith/.test(id)) hand = [off(s, -30, 52), off(s, -10, -7), 'bar'];
  if (smith) hand[1][0] = -15;
  if (id === 'banded-squat') hand = [off(s, 35, 54), off(s, 17, -1)];
  if (id === 'front-squat') hand = [off(s, 68, 3), off(s, 26, -7), 'bar'];
  if (assisted) {
    stand(p, 264, -75, 238);
    rod(p, [71, -61], [264, -61], 9);
    hand = reach(s, [86, -61], 1);
  }
  if (id === 'belt-squat') {
    box(p, -110, 239, 210, 18);
    rod(p, hip, [0, 239], 8);
  }
  const farLeg = single
    ? /shrimp|skater/.test(id)
      ? [off(hip, -49, 89), off(hip, -150, 60 - 48 * t), 102]
      : [polar(hip, 109, -3 - t), polar(hip, 219, -3 - t), -72]
    : shift(leg, 23, 0);
  if (id === 'banded-squat') loopBand(p, off(a, 39, 17), off(hand[1], 12, -6), 5);
  profile(p, f, { h: hip, s, nearside: leg, farLeg, hand, look: 10 * load });
  if (id === 'banded-squat') loopBand(p, off(a, 14, 17), hand[1], 5);
  if (id === 'belt-squat') loopBand(p, off(hip, -24, -16), off(hip, 32, -10), 13);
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
  const a = [travel, (block ? 194 : 221) - (lead ? 28 * Math.sin(Math.PI * step) : 0)],
    hip = [
      travel - (smith && !stationary ? 0 : 93 * step),
      (block ? 194 : 221) -
        (stationary ? 190 : 221) +
        bend * (stationary ? 79 : 88) +
        (!stationary ? step * 28 : 0),
    ];
  const trailing = [
    travel - (elevated ? 271 : stationary ? 190 : 186) * step - 10,
    (block ? 194 : 221) +
      step * (block ? 27 : 0) -
      (elevated ? 99 : 26) * step -
      (lead || stationary ? 0 : 21 * Math.sin(step * Math.PI)),
  ];
  if (lead) trailing[0] = -12;
  if (smith && !stationary) {
    // Keep the shoulders underneath the guide as the free leg steps back.
    hip[0] = -37 - 13 * bend;
    a[0] = 0;
    trailing[0] = -25 - 148 * step;
    hip[1] += 3;
  }
  if (!lead) fixed(p, a);
  if (block) box(p, -37, 212, 103, 28);
  if (elevated) seat(p, -321, 156, 95, 83);
  const s = polar(hip, 125, -86 + 6 * bend);
  const guide = stationary ? -88 : -39;
  if (smith) stand(p, guide, -188, 239);
  const hand = smith
    ? [off(s, -42, 45), [guide, s[1] - 8], 'bar']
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
function airplane(p, f, t) {
  // Roll the free hip and shoulder together around the planted side.
  const h = [-62, 17],
    s = [62, 4],
    free = off(h, -10, -9 - 38 * t),
    far = off(s, -4, -12 - 54 * t);
  const toe = off(free, -211, 6);
  fixed(p, h, ankle);
  limb(p, f, free, [mix(free, toe, 0.5), toe, 98 + 57 * t]);
  upper(p, f, far, [off(far, -42, -39), off(free, 24, -17)]);
  head(p, mix(far, s, 0.5), 78 - 36 * t, f);
  torso(p, mix(h, free, 0.5), mix(s, far, 0.5), f);
  limb(p, f, h, bent(h, ankle));
  upper(p, f, s, [off(s, -39, 38 + 18 * t), off(h, 23, 13)]);
}

function hinge(p, f, t, id) {
  if (id === 'hip-airplane') return airplane(p, f, t);
  const single = id.startsWith('single'),
    trap = id.startsWith('trap'),
    deep = /barbell-deadlift|trap-bar/.test(id),
    rack = id === 'rack-pull';
  const swing = id === 'kettlebell-swing',
    smith = id.startsWith('smith');
  const u = swing || deep || rack ? 1 - t : t;
  // Keep the shin nearly vertical during a hinge. Shorten the vertical
  // projection as the hips travel back instead of sitting down.
  const h = [
    -(deep ? 82 : single ? 68 : 99) * u,
    deep ? 116 * u : rack ? 47 * u : single ? 16 * u * u : (swing ? 45 : 29) * u * u,
  ];
  const s = polar(h, 125, -90 + (deep ? 53 : rack ? 53 : single ? 82 : 64) * u);
  let hand = extend(
    s,
    82 + 11 * u,
    82 + 11 * u,
    /dumbbell|single/.test(id) ? 'db' : id.startsWith('kettlebell') ? 'kb' : 'bar',
  );
  if (smith) stand(p, 27, -165, 238);
  if (rack) {
    stand(p, 95, -144, 238);
    rod(p, [-3, 149], [94, 149]);
  }
  if (deep || smith || rack) {
    const x = smith ? 27 : trap ? 4 : deep ? 21 : 20;
    const w = [x, s[1] + Math.sqrt(140 ** 2 - (s[0] - x) ** 2)];
    hand = [mix(s, w, 0.5), w, deep ? null : 'bar'];
    if (rack) hand[1][1] += 4 * u;
  }
  if (id === 'good-morning') hand = [off(s, -50, 45), off(s, -16, -8), 'bar'];
  if (swing) hand = extend(s, 132 - 135 * t, 129 - 135 * t, 'kb');
  if (id === 'cable-pull-through') {
    stand(p, -222, -50, 235);
    hand = extend(s, 99 + 20 * t, 98 + 26 * t);
    anchor(p, [-221, 208], hand[1]);
  }
  if (id.startsWith('landmine')) {
    const pin = [495, 238],
      w = polar(pin, 518, 205.5 - 12 * u);
    rod(p, pin, w, 10);
    hand = [mix(s, w, 0.5), w, 'plate'];
  }
  let farLeg;
  if (single) {
    const a = 117 + 61 * u;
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
    farHand: single ? extend(s, 75) : null,
  });
  if (trap) {
    const q = p.at(hand[1]);
    q.line('M-73 -4L-51 11L51 11L73 -4 M-17 11L-17 0L17 0L17 11', 7);
    plate(q, [0, 17], 41);
  } else if (deep) plate(p, hand[1], 58);
}
function calf(p, f, t, id) {
  const chair = /seated|chair/.test(id),
    machine = id === 'donkey-calf-raise';
  const a = off(polar([36, 238], 39, -156 + 38 * t), 0, -1);
  const h = chair ? [-112, 110] : off(a, 0, -220);
  const k = chair ? [0, a[1] - 110] : off(h, 0, 110);
  const s = polar(h, 125, machine ? -22 : chair ? -78 : -90);
  let hand = extend(s, 69, 74);
  if (chair) {
    seat(p, -163, 136, 103, 102, id.includes('chair') ? 105 : 0);
    hand = reach(s, off(k, -14, -21), 1);
    if (id === 'seated-calf-raise') {
      rod(p, off(k, -48, -41), [149, 70], 13);
      stand(p, 149, 65, 240);
      plate(p, [116, 71]);
      pad(p, off(k, -55, -22), off(k, -12, -22));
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
    a = polar(h, 218, 94 + 28 * t),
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
