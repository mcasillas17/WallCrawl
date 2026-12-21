import {
  off,
  mix,
  dir,
  polar,
  register,
  fixed,
  wave,
  smooth,
  rise,
  limb,
  upper,
  profile,
  bent,
  extend,
  reach,
  shift,
  stand,
  rod,
  pad,
  anchor,
  loopBand,
  gear,
  dark,
  line,
} from './rig.mjs';
import { frontHead, frontTorso, frontLeg } from './front.mjs';

function bike(p, f, t, id) {
  const fan = id === 'assault-bike',
    elliptical = id === 'elliptical';
  const h = [0, elliptical ? -44 + 7 * wave(2 * t) : 0],
    s = polar(h, 123, elliptical ? -83 : -65);
  const hub = [40, 127],
    wheel = [193, 141];
  if (!elliptical) pad(p, [-42, 30], [27, 30]);
  rod(p, [-101, 208], [287, 208], 15);
  rod(p, [0, 31], [-51, 208]);
  rod(p, hub, wheel, 22);
  p.oval(...hub, 35, 35, dark);
  p.oval(...wheel, fan ? 62 : 48, fan ? 62 : 48, dark);
  p.oval(...wheel, 40, 40, gear);
  for (let i = 0; i < 8; i++) line(p, wheel, polar(wheel, 40, i * 45));
  p.oval(...wheel, 11, 11, dark);
  rod(p, wheel, [200, -65]);
  pad(p, [140, -88], [200, -65], 11);
  function step(d) {
    const a = elliptical
      ? [68 * wave(t) * d, 142 + 22 * d * wave(t + 0.25)]
      : polar(hub, 51, t * 360 + (d < 0 ? 180 : 0));
    const w = fan || elliptical ? [s[0] + 103 - d * 31 * wave(t), s[1] + 33] : [150, -81];
    rod(p, elliptical ? wheel : hub, off(a, 6, 15), 7);
    pad(p, off(a, -13, 18), off(a, 35, 18), 6);
    if (fan || elliptical) {
      rod(p, [164, 130], w, 8);
      rod(p, w, off(w, 0, -36), 12);
    }
    return { leg: bent(h, a), hand: reach(s, w) };
  }
  fixed(p, hub, wheel);
  const front = step(1),
    back = step(-1);
  profile(p, f, {
    h,
    s,
    nearside: front.leg,
    farLeg: back.leg,
    hand: front.hand,
    farHand: back.hand,
    look: 7,
  });
}

function walking(p, f, t, id) {
  const run = id === 'running',
    high = id === 'high-knees',
    quick = id === 'fast-feet',
    loaded = id === 'farmer-carry';
  const uphill = id === 'treadmill-incline-walk',
    trail = id === 'hiking',
    belt = run || uphill || id === 'walking';
  const grade = uphill ? -0.12 : trail ? -0.06 : 0;
  const bounce = rise(2 * t);
  const h = [0, (run ? 8 : 5) - bounce * (run ? 19 : 5)],
    s = polar(h, 125, loaded ? -90 : run || trail ? -82 : -87);
  if (belt) {
    pad(p, [-183, 243 - 183 * grade], [211, 243 + 211 * grade], 14);
    const post = run ? 208 : 158;
    rod(p, [198, 243 + 198 * grade], [post, -130]);
    rod(p, [post, -130], [post - 48, -85]);
    pad(p, [post - 39, -131], [post + 16, -155], 12);
  } else if (quick) {
    for (const y of [232, 244]) line(p, [-202, y], [208, y]);
    for (let x = -201; x < 200; x += 48) line(p, [x, 231], [x + 18, 244]);
  } else if (trail) p.line('M-194 254L-165 245L-139 249L150 228L174 219L208 222');
  function step(d) {
    const phase = (t + (d === 1 ? 0 : 0.5)) % 1;
    const stride = wave(phase + 0.25);
    const swing = Math.max(0, -wave(phase));
    const x = (run ? 95 : quick ? 18 : high ? 10 : 66) * stride + (high ? 94 * swing : 0);
    const toe = Math.max(0, -stride);
    const lift = swing * (run ? 94 : quick ? 49 : high ? 122 : 36);
    const rotation = (run ? 47 : 34) * toe;
    // Rotate about the ball of the foot during push-off. Keep the
    // projected sole on the belt, including on an inclined treadmill.
    const [cx, sy] = dir(rotation);
    const sole = Math.max(34 * sy + 17 * cx, 40 * sy + 15 * cx, 42 * sy + 11 * cx);
    const a = [x, 236 + grade * x - lift - sole];
    const leg = bent(h, a, rotation + grade * 53, 112);
    const hand = loaded
      ? extend(s, 90 + 4 * stride, 85, 'db')
      : run || high
        ? extend(s, 95 + 43 * stride, 8 + 33 * stride)
        : extend(s, 95 + 27 * stride, 71 + 32 * stride);
    return { leg, hand };
  }
  const front = step(1),
    back = step(-1);
  profile(p, f, {
    h,
    s,
    nearside: front.leg,
    farLeg: shift(back.leg, -8, -8 * grade),
    hand: front.hand,
    farHand: shift(back.hand, 13, -7),
    look: 0,
  });
}
function jumping(p, f, t, id) {
  const rope = id === 'jump-rope',
    height = rope ? 31 * rise(t + 0.5) : 36 * Math.sin(t * Math.PI);
  const y = 118 - height + (rope ? 0 : 19 * t * t);
  const q = p.at([-256, 0]);
  for (const d of [-1, 1]) {
    const ankle = [21 + (rope ? 0 : 89 * t), 445 - height];
    frontLeg(p.at([0, 0], [0, 1], [d, 0]), [24, y + 120], ankle, f);
  }
  frontHead(q, y, f);
  frontTorso(q, y, f);
  for (const d of [-1, 1]) {
    const s = [(f ? 42 : 51) * d, y + 9],
      a = 81 - 149 * t;
    const e = rope ? off(s, 17 * d, 69) : off(s, d * 70 * dir(a)[0], 70 * dir(a)[1]);
    const w = rope
      ? off(e, d * (33 + 6 * wave(t)), 46 + 8 * wave(t + 0.25))
      : off(e, d * 68 * dir(a - 10)[0], 68 * dir(a - 10)[1]);
    upper(p, f, s, [e, w]);
    if (rope) {
      const end = off(w, 17 * d, 4);
      rod(p, w, end, 6);
      const extent = 241 * wave(t + 0.25);
      p.line(
        'M' +
          end +
          'C' +
          [189 * d, end[1] + extent * 0.58] +
          ' ' +
          [131 * d, 225 + extent] +
          ' ' +
          [0, 225 + extent],
        3,
      );
    }
  }
}
function sideways(p, f, t, id) {
  const hop = id === 'skater-hop',
    monster = id === 'banded-monster-walk',
    u = wave(t),
    lateral = !hop && !monster;
  // The lead foot lands before the trailing foot leaves the floor.
  const step = (d) => smooth(4 * t - (d > 0 ? 0 : 1)) - smooth(4 * t - (d < 0 ? 2 : 3));
  const x = lateral ? 36 * (step(1) + step(-1) - 1) : (hop ? 81 : 9) * u;
  const flight = hop ? 33 * (1 - Math.abs(u)) : 0;
  const y = 129 + 13 * Math.abs(u) - flight;
  const c = [x, y];
  const q = p.at([x - 256, 0]);
  const ankles = [],
    knees = [];
  for (const d of [-1, 1]) {
    const phase = t + (d < 0 ? 0.5 : 0),
      lift = lateral ? Math.sin(Math.PI * step(d)) : Math.max(0, wave(phase + 0.25));
    const a = hop
      ? [d * 105 + Math.min(d * u, 0) * d * 147, 444 - flight - 74 * Math.max(0, -d * u)]
      : lateral
        ? [d * 51 - 36 + 72 * step(d), 444 - 26 * lift]
        : [d * (65 + 12 * lift), 444 - 46 * lift];
    const h = [x + d * 24, y + 119],
      k = [lateral ? x * 0.4 + a[0] * 0.6 + d * 22 : x + d * (56 + 14 * lift), y + 205 - 28 * lift];
    knees.push(k);
    ankles.push(a);
    limb(p.at([0, 0], [0, 1], [d, 0]), f, [h[0] * d, h[1]], [[k[0] * d, k[1]], [a[0] * d, a[1]], 0]);
  }
  frontHead(q, y, f);
  frontTorso(q, y, f);
  for (const d of [-1, 1]) {
    const s = off(c, 47 * d, 9),
      e = off(s, 35 * d - 34 * u, 52),
      w = off(e, -25 * d - 50 * u, -39);
    upper(p, f, s, [e, w]);
  }
  if (id.startsWith('banded')) {
    const [a, b] = monster ? knees : ankles;
    loopBand(p, off(a, 0, -16), off(b, 0, -16), 11);
  }
}
function deadbug(p, f, t, id) {
  const band = id.includes('banded'),
    s = [-123, -37],
    h = [0, -36];
  function side(d) {
    const u = Math.max(0, d * wave(t)) ** 2;
    const k = polar(h, 108, -86 + 83 * u);
    const leg = [k, polar(k, 109, -2), -38];
    const a = -90 - (band ? 0 : 85) * Math.max(0, -d * wave(t)) ** 2;
    return { leg, hand: extend(s, a) };
  }
  const near = side(1),
    far = side(-1);
  fixed(p, h, s);
  profile(p, f, {
    h,
    s,
    hand: near.hand,
    farHand: shift(far.hand, -12, -3),
    nearside: near.leg,
    farLeg: shift(far.leg, 12, -3),
    look: -90,
  });
  if (band) {
    loopBand(p, near.hand[1], near.leg[1]);
    loopBand(p, far.hand[1], far.leg[1]);
  }
}
function row(p, f, t) {
  const drive = smooth(t / 0.68),
    pull = smooth((t - 0.58) / 0.42);
  const h = [-93 * drive, 0],
    s = polar(h, 124, -69 - 36 * smooth((t - 0.28) / 0.5)),
    a = [109, 62];
  const hand = reach(s, off(s, 134 - 91 * pull, 37));
  rod(p, [-176, 64], [240, 64], 14);
  rod(p, [-154, 66], [-154, 104]);
  rod(p, [208, 66], [208, 104]);
  pad(p, off(h, -36, 30), off(h, 39, 30));
  pad(p, [127, 86], [146, 27]);
  p.oval(221, -14, 61, 61, dark);
  p.oval(221, -14, 49, 49, gear);
  anchor(p, [212, -67], hand[1]);
  fixed(p, a);
  profile(p, f, { h, s, hand, nearside: bent(h, a, -34) });
}
function equipment(p, f, t, id) {
  const step = id === 'stair-climber',
    ski = id === 'skierg';
  const h = step ? [0, 0] : ski ? [-65 * t, 51 * t] : [-46, 41];
  const s = polar(h, 124, ski ? -84 + 55 * t : step ? -81 : -67);
  if (step) {
    stand(p, 187, -107, 280);
    rod(p, [114, -73], [187, -87]);
    const front = [27 + 39 * wave(t), 176 + 43 * wave(t + 0.25)],
      back = [27 - 39 * wave(t), 176 - 43 * wave(t + 0.25)];
    for (const a of [front, back]) {
      pad(p, off(a, -15, 19), off(a, 53, 19), 7);
      rod(p, off(a, 42, 21), [153, 270], 8);
    }
    profile(p, f, { h, s, hand: reach(s, [119, -72]), nearside: bent(h, front), farLeg: bent(h, back) });
    return;
  }
  const a = [0, 218],
    leg = bent(h, a),
    post = [349, 211];
  fixed(p, a);
  if (ski) {
    stand(p, 235, -299, 236);
    const hand = extend(s, -62 + 204 * t, -61 + 199 * t);
    anchor(p, [235, -296], hand[1]);
    profile(p, f, { h, s, nearside: leg, hand });
    return;
  }
  const hands = [];
  for (const d of [-1, 1]) {
    const hand = extend(s, 48 + 31 * wave(t) * d, -20 + 36 * wave(t) * d);
    hands.push(hand);
    let path = 'M' + hand[1];
    for (let i = 1; i <= 25; i++) {
      const u = i / 25;
      const xy = mix(hand[1], post, u);
      path +=
        'L' +
        off(xy, 0, (1 - u) * (wave(u - t) * d * 53 + 66) + wave(3 * u - t) * d * 25 * Math.sin(u * Math.PI));
    }
    p.line(path, 9);
    p.line(path, 4, gear);
  }
  profile(p, f, { h, s, hand: hands[0], farHand: hands[1], nearside: leg });
}
function swim(p, f, t) {
  const h = [0, 0],
    s = [125, 3 * wave(2 * t)];
  function side(d) {
    const a = 180 + 11 * wave(2 * t) * d,
      b = t * 360 + (d < 0 ? 180 : 0);
    return {
      leg: [polar(h, 111, a), polar(h, 219, a + 6 * d), 100],
      hand: extend(s, b, b + 25 - 111 * Math.max(0, -dir(b)[1]) ** 2),
    };
  }
  const a = side(1),
    b = side(-1);
  profile(p, f, {
    h,
    s,
    hand: a.hand,
    farHand: b.hand,
    nearside: a.leg,
    farLeg: b.leg,
    look: 80 + 16 * wave(t),
  });
  for (let i = -4; i < 5; i++) {
    const x = i * 57;
    p.line('M' + [x, 47] + 'Q' + [x + 13, 39] + ' ' + [x + 26, 47] + 'Q' + [x + 39, 55] + ' ' + [x + 52, 47]);
  }
}
function swing(p, f, t) {
  const h = [0, 0],
    s = [0, -122],
    leg = polar(h, 211, 132 - 93 * t);
  stand(p, 131, -132, 240);
  fixed(p, h);
  profile(p, f, {
    h,
    s,
    nearside: [mix(h, leg, 0.5), leg, 47 - 69 * t],
    farLeg: bent(h, [0, 221]),
    hand: reach(s, [130, -82]),
  });
}
export function cardio(book) {
  register(book, 'cycling assault-bike elliptical', bike, 16, 1900, true);
  register(book, 'farmer-carry hiking treadmill-incline-walk walking', walking, 16, 1900, true);
  register(book, 'running fast-feet high-knees', walking, 16, 1350, true);
  register(book, 'jumping-jack', jumping, 10, 1450);
  register(book, 'jump-rope', jumping, 18, 1350, true);
  register(
    book,
    'banded-lateral-walk banded-monster-walk lateral-shuffle skater-hop',
    sideways,
    16,
    2850,
    true,
  );
  register(book, 'banded-dead-bug dead-bug', deadbug, 16, 4900, true);
  register(book, 'rowing', row, 10, 2800);
  register(book, 'stair-climber battle-ropes', equipment, 12, 1700, true);
  register(book, 'skierg', equipment, 9, 2300);
  register(book, 'swimming', swim, 18, 2400, true);
  register(book, 'leg-swings-stretch', swing, 9, 2300);
}
