import {
  off,
  dir,
  perp,
  mix,
  polar,
  angle,
  register,
  fixed,
  wave,
  smooth,
  grip,
  limb,
  upper,
  profile,
  bent,
  extend,
  reach,
  shift,
  seat,
  box,
  stand,
  rod,
  pad,
  plate,
  anchor,
  loopBand,
  gear,
  dark,
  line,
} from './rig.mjs';
import { frontHead, frontTorso } from './front.mjs';

// Viewed from the feet to show the two knees open and the soles together.
function frogBridge(p, f, t, band) {
  // Compress the depth projection while keeping the shoulders on the mat.
  p.path('M-99 -198 L99 -198 L161 64 L-161 64Z', dark, 1.6);
  p.line('M-153 54 L153 54 M-95 -186 L95 -186', 1.5);
  const h = [0, -20 - 45 * t],
    s = [0, -116];
  const q = p.at(s, [0, (h[1] - s[1]) / 117], [1, 0]).at([-256, 0]);
  frontHead(p.at([-256, s[1]]), 0, f);
  frontTorso(q, 0, f);
  for (const d of [-1, 1]) {
    const side = p.at([0, 0], [0, 1], [d, 0]);
    upper(side, f, [46, -98], [[90, -48], [129, 15], 'palm']);
    const k = [103, -28 - t * 19],
      a = [10, 29];
    limb(side, f, [19, h[1]], [k, a, -95]);
    fixed(side, a);
  }
  if (band) loopBand(p, [-84, -40 - 26 * t], [84, -40 - 26 * t], 10);
}
function glutes(p, f, t, id) {
  if (id.includes('frog')) return frogBridge(p, f, t, id.includes('banded'));
  const bench = id.includes('thrust'),
    march = id.endsWith('march'),
    slide = id.includes('hamstring');
  const ball = id.startsWith('stability'),
    walk = id.endsWith('walkout'),
    weight = /barbell|dumbbell|smith|^hip-thrust/.test(id);
  const lift = march || slide ? 1 : t;
  const s = [-131, bench ? -142 : -38],
    h = bench ? polar(s, 128, 44 * (1 - lift)) : polar(s, 132, -29 * lift);
  const a = [bench ? 103 : 123, -17];
  let near = bent(h, a),
    far = bent(h, off(a, id.startsWith('leap') ? 68 : 21, 0));
  if (id.startsWith('smith')) {
    h[0] = -7;
    near = bent(h, a);
    far = bent(h, off(a, 21, 0));
  }
  if (id.startsWith('single')) {
    const v = -17 - 11 * t;
    near = [polar(h, 110, v), polar(h, 220, v), v - 48];
  }
  if (march) {
    function step(sign) {
      const u = Math.max(0, sign * wave(t)) ** 2;
      return bent(h, off(a, -65 * u, -111 * u), -32 * u);
    }
    near = step(1);
    far = shift(step(-1), 17, 0);
  }
  if (slide) {
    function foot(d) {
      // Alternate the supporting heel, finishing with both legs extended.
      const phase = 4 * t - (d === 1 ? 0 : 1);
      const travel = walk ? (smooth(phase) + smooth(phase - 2)) / 2 : 1 - t;
      const point = [
        86 + 93 * travel,
        ball ? -132 : walk ? -18 - 11 * Math.sin(Math.PI * (2 * travel)) ** 2 : -18,
      ];
      return bent(h, point, -62);
    }
    near = foot(1);
    far = shift(foot(-1), 14, -4);
    if (ball) {
      p.oval(near[1][0], -57, 57, 57, gear);
      p.oval(near[1][0], -57, 47, 47, dark, 1.6);
    }
    if (id.startsWith('towel')) pad(p, off(near[1], -30, 20), off(near[1], 40, 20), 6);
  }
  if (bench) seat(p, -227, -106, 121, 105);
  if (id.includes('smith')) stand(p, -10, -250, 0);
  const hand = weight
    ? reach(s, off(h, -3, -18), -1, id.includes('dumbbell') ? 'db' : 'bar')
    : bench
      ? [off(s, 18, 54), off(s, 55, 6)]
      : [off(s, 68, 23), off(s, 131, 30), 'palm'];
  fixed(p, s);
  profile(p, f, { h, s, nearside: near, farLeg: far, hand, look: bench ? -46 : -90 });
  if (id.includes('banded'))
    loopBand(p, off(mix(h, near[0], 0.71), -4, -19), off(mix(h, far[0], 0.71), 17, 22), 12);
}
// Project down onto the mat so each hand visibly reaches the same-side heel.
function heelTap(p, f, t) {
  box(p, -124, -116, 248, 404, dark);
  p.line('M-123 -104L123 -104 M-123 274L123 274');
  const u = wave(t),
    v = dir(12 * u);
  const body = p.at([0, 118], perp(v), v).at([-256, -118]);
  frontHead(body, 0, f);
  frontTorso(body, 0, f);
  for (const d of [-1, 1]) {
    const ankle = [d * 60, 184];
    fixed(p, ankle);
    const side = p.at([0, 0], [0, 1], [d, 0]);
    limb(side, f, [23, 119], [[48, 145], [60, 184], 81]);
    side.oval(48, 145, 16, 18, gear);
    const s = body.project(256 + d * (f ? 43 : 49), 7);
    const amount = (1 + d * u) / 2;
    const w = [d * (109 - 42 * amount), 130 + 49 * amount];
    upper(p, f, s, [off(mix(s, w, 0.5), 15 * d, -2), w]);
  }
}
function abs(p, f, t, id) {
  if (id === 'heel-tap') return heelTap(p, f, t);
  const decline = id.startsWith('decline'),
    sit = id === 'seated-knee-tuck',
    toe = id === 'toe-touch',
    straight = id === 'straight-leg-raise',
    legRaise = id === 'lying-leg-raise';
  const flag = id === 'dragon-flag',
    bike = id === 'bicycle-crunch',
    reverse = id === 'reverse-crunch',
    rock = id === 'hollow-rock',
    flutter = id === 'flutter-kick';
  const curl = id === 'v-up' || id === 'crunch' || id === 'weighted-crunch' || toe;
  const h = [0, -35],
    s = polar(
      h,
      127,
      180 +
        (toe
          ? 9 + 26 * t
          : curl
            ? 29 * t
            : decline
              ? -17 + 87 * t
              : sit
                ? 36 + 22 * t
                : bike
                  ? 24 + 6 * wave(t)
                  : flutter
                    ? 21
                    : 0),
    );
  if (rock) {
    h[1] = -46;
    s.splice(0, 2, ...polar(h, 129, 209 + 19 * wave(t)));
  }
  if (flag || reverse) {
    h.splice(0, 2, ...polar(s, 128, flag ? -9 - 67 * t : -31 * t));
    if (flag) {
      seat(p, -195, 2, 332, 120);
      rod(p, [-189, 0], [-189, -49]);
    }
  }
  const a = decline ? [137, -101] : [134, -17];
  let near = bent(h, a),
    far;
  const long = (v, rotation = v - 34) => [polar(h, 110, v), polar(h, 220, v), rotation];
  if (id === 'v-up') {
    s.splice(0, 2, ...polar(h, 127, 180 + 58 * t));
    near = long(-3 - 58 * t);
  }
  if (straight || legRaise || flag || rock || toe) {
    const theta = straight
      ? 3 - 26 * t
      : legRaise
        ? -3 - 86 * t
        : flag
          ? -9 - 67 * t
          : rock
            ? -26 + 19 * wave(t)
            : -88;
    if (straight) far = near;
    near = long(theta);
  }
  if (sit) near = bent(h, [206 - 146 * t, -90 - 10 * t], -38);
  if (reverse) {
    const k = polar(h, 105, -80 - 54 * t);
    near = [k, polar(k, 106, 8 - 54 * t), -31 - 42 * t];
  }
  if (bike || flutter) {
    function kick(d) {
      const u = (1 + wave(t) * d) / 2;
      return flutter ? long(-6 - u * 23) : bent(h, [203 - 152 * u, -80 - 42 * u], -32);
    }
    near = kick(1);
    far = shift(kick(-1), 7, -4);
  }
  if (decline) {
    pad(p, [-196, 64], [148, -48]);
    stand(p, 125, -97, 97);
    rod(p, [125, 97], [-178, 97]);
    p.oval(...a, 13, 13, dark);
  }
  let hand = [off(s, 67, 22), off(s, 127, 27), 'palm'];
  if (curl || bike || decline) hand = reach(s, off(s, 54, -9), -1, id.includes('weighted') ? 'plate' : null);
  if (bike) hand = [off(s, 61 + 16 * wave(t), -32), off(s, -17, -35)];
  if (id === 'v-up') hand = extend(s, -171 + 141 * t);
  if (toe) hand = extend(s, -47 - 8 * t, -52 - 8 * t);
  if (rock) hand = extend(s, -154 + 19 * wave(t));
  if (sit) hand = reach(s, [-146, -8], 1, 'palm');
  if (flutter) hand = [[-129, -11], [-60, -8], 'palm'];
  if (flag) hand = reach(s, [-189, -47], 1);
  const farHand = bike ? [off(s, 61 - 16 * wave(t), -32), off(s, -17, -35)] : null;
  fixed(p, flag || reverse ? s : h);
  if (toe) p.oval(h[0] - 2, h[1] + 8, 23, 23, gear);
  profile(p, f, { h, s, hand, farHand, nearside: near, farLeg: far, look: flag ? -75 : angle(h, s) - 270 });
}
function twist(p, f, t, id) {
  const held = id === 'torso-twist-stretch',
    q = wave(t);
  const y = held ? -142 : -116;
  for (const d of [-1, 1]) {
    const a = [d * 84, -12];
    limb(p.at([0, 0], [0, 1], [d, 0]), f, [22, -31], [[66, -86], [84, -12], -5]);
    fixed(p, a);
  }
  const c = [q * 22, y],
    top = p.at(c, [(-q * 22) / 118, held ? 0.94 : 0.74], [1 - 0.24 * q * q, q * 0.11]).at([-256, 0]);
  frontHead(top, 0, f);
  frontTorso(top, 0, f);
  const target = [121 * q, y + 79];
  for (const side of [-1, 1]) {
    const s = off(c, side * 46, 5 + q * side * 8),
      w = off(target, side * 14, 0);
    upper(p, f, s, [off(mix(s, w, 0.47), side * 39, 15), w]);
  }
  if (!held) {
    if (id.startsWith('weighted')) grip(p, target, 'hammer');
    else p.oval(...target, 22, 22, gear);
  }
}
function cableCrunch(p, f, t) {
  const h = [0, -111],
    s = polar(h, 127, -70 + 82 * t),
    w = off(s, 24, -19);
  stand(p, 242, -361, 0);
  anchor(p, [242, -360], w);
  fixed(p, h);
  profile(p, f, { h, s, hand: reach(s, w, 1), nearside: [[52, -14], [-55, -14], 169], look: 41 + 76 * t });
}
function hang(p, f, t, id) {
  const pull = id.includes('pull'),
    chair = id.startsWith('captains'),
    straight = id.includes('leg-raise') || id.startsWith('l-sit');
  const commando = id.startsWith('commando'),
    towel = id.startsWith('towel'),
    lift = commando ? wave(t) ** 2 : t;
  const w = [0, -137],
    s = [commando ? 29 * wave(t) : 0, pull ? -121 * lift : 0],
    h = off(s, 0, 125);
  if (chair) {
    stand(p, -57, -60, 377);
    pad(p, [-36, -21], [-36, 114]);
    pad(p, [-11, 84], [98, 84]);
  } else {
    rod(p, [-88, towel ? -199 : -137], [88, towel ? -199 : -137], 10);
    if (towel)
      for (const x of [0, 21]) {
        rod(p, [x, -199], [x, -108], 9);
        line(p, [x, -195], [x, -117], 2);
      }
  }
  const theta = pull ? (straight ? 0 : 94) : 88 - (straight ? 97 : 122) * t;
  const k = polar(h, 110, theta),
    a = polar(k, 108, straight ? theta : pull ? 114 : 89 - 18 * t);
  const hand = chair
    ? [
        [0, 72],
        [73, 72],
      ]
    : reach(s, w, 1);
  fixed(p, w);
  profile(p, f, {
    h,
    s,
    nearside: [k, a, straight ? theta - 54 : 10],
    hand,
    farHand: chair ? null : reach(off(s, 10, -4), off(w, 22, 0), -1),
    look: 2,
  });
}
function sideLying(p, f, t, id) {
  const clam = id.includes('clamshell'),
    dip = id.startsWith('side-plank'),
    er = id.includes('pillow');
  const h = [0, dip ? -111 + 55 * t : -32],
    s = dip ? [-107, -144] : [-129, -32],
    a = [209, -19];
  if (er) {
    seat(p, -230, 7, 475, 130);
    pad(p, [-188, -13], [-136, -13]);
  }
  const thigh = polar(h, 110, clam ? -44 - 26 * t : er ? -41 : -3 - 38 * t);
  const near = [thigh, clam ? [173, -33] : er ? [174, -24] : polar(thigh, 111, -3 - 38 * t), -42];
  const far = clam ? [[78, -96], [174, -32], -42] : er ? shift(near, 10, 1) : [mix(h, a, 0.5), a, -36];
  const elbow = off(s, 65, er ? -27 : 2);
  const hand = er
    ? [elbow, polar(elbow, 66, 6 - 82 * t), 'db']
    : dip
      ? [[-116, -17], [-56, -8], 'palm']
      : reach(s, [0, -50]);
  fixed(p, s);
  profile(p, f, {
    h,
    s,
    hand,
    nearside: dip ? far : near,
    between: er ? () => pad(p, [-110, -41], [-66, -41], 19) : null,
    farLeg: far,
    farHand: dip ? extend(s, -86) : reach(s, [-180, -13]),
    look: -82,
  });
  if (id.startsWith('banded')) loopBand(p, mix(h, far[0], 0.76), off(mix(h, near[0], 0.74), -12, -7), 12);
}
function rehab(p, f, t, id) {
  const nod = id.includes('chin'),
    plantar = id.includes('plantarflexion'),
    knee = id.includes('bent-knee');
  const h = [0, -34],
    s = plantar ? [-19, -159] : [-126, -34];
  let near = bent(h, [134, -17]),
    hand = [off(s, 65, 21), off(s, 123, 26), 'palm'],
    farHand;
  if (nod) pad(p, [-186, -8], [-148, -8], 13);
  else if (plantar) {
    const a = [knee ? 201 : 219, -19],
      k = knee ? [103, -75] : [110, -28];
    const theta = -86 + 38 * t;
    near = [k, a, theta];
    if (knee) p.oval(104, -28, 37, 28, gear);
    hand = reach(s, [74, -74]);
    loopBand(p, hand[1], polar(a, 32, theta), 7);
  } else {
    seat(p, -232, 2, 493, 164);
    near = [[107, -27], [215, -18], -48];
    hand = extend(off(s, 0, -16 * t), -90, -90, 'db');
    farHand = reach(s, [-22, -62]);
  }
  fixed(p, h);
  profile(p, f, { h, s, nearside: near, hand, farHand, look: nod ? -90 + 11 * t : plantar ? -2 : -90 });
}

function extensions(p, f, t, id) {
  const nordic = id.startsWith('nordic'),
    hyper = id.startsWith('reverse'),
    glutes = id.startsWith('glute');
  const h = nordic ? polar([0, -12], 109, -90 + 66 * t) : [0, 0];
  const s = polar(h, 125, nordic ? -90 + 66 * t : hyper ? 0 : -46 + 84 * t);
  const a = hyper ? polar(h, 218, 121 + 59 * t) : [-151, 158];
  let leg = [mix(h, a, 0.5), a, 72];
  if (nordic) {
    leg = [[0, -12], [-109, -18], 151];
    rod(p, [-124, -36], [-92, -36], 12);
    box(p, -165, 0, 240, 13);
  } else if (hyper) seat(p, 3, 37, 163, 192);
  else {
    rod(p, [-159, 193], [72, 193]);
    rod(p, [-157, 178], [8, 28], 15);
    rod(p, [-55, 56], [63, 188]);
    pad(p, [-47, 61], [5, 16], 27);
    p.oval(-152, 131, 17, 17, gear);
  }
  fixed(p, nordic ? leg[0] : h);
  const hand = hyper
    ? reach(s, [146, 61])
    : nordic
      ? extend(s, 25 + 19 * t, 25 + 10 * t)
      : reach(s, off(s, -23, 47));
  profile(p, f, { h, s, hand, nearside: leg, look: glutes ? 72 + 60 * t : angle(h, s) + 90 });
}
function legsMachine(p, f, t, id) {
  const seated = id.startsWith('seated') || id === 'leg-extension',
    press = id.includes('press');
  if (press) {
    const h = [0, 0],
      s = [-98, -80],
      calf = id.includes('calf');
    const a = polar(h, calf ? 216 : 212 - 102 * t, -41);
    // The plate is perpendicular to its rail. Follow the ball of the
    // foot as it pushes the plate, rather than translating the ankle.
    const rot = -131 + (calf ? 32 * t : 0);
    const toe = polar(polar(a, 35, rot), 17, rot + 90);
    const axis = dir(-41);
    const offset = (toe[0] - a[0]) * axis[0] + (toe[1] - a[1]) * axis[1];
    const foot = polar(a, offset + 10, -41);
    stand(p, -93, -70, 118);
    pad(p, [-128, -68], [6, 40]);
    pad(p, [-20, 38], [64, 38]);
    rod(p, [-133, 121], [257, 121]);
    rod(p, [18, 100], [280, -126], 13);
    pad(p, polar(foot, calf ? 29 : 62, -131), polar(foot, 79, 49), 18);
    plate(p, off(foot, 64, 47), 31);
    fixed(p, h, s);
    profile(p, f, {
      h,
      s,
      nearside: bent(h, a, rot),
      farLeg: shift(bent(h, a, rot), -12, -14),
      hand: reach(s, [17, 37]),
      look: -34,
    });
    return;
  }
  const h = [0, 0],
    s = seated ? [0, -125] : [125, 0],
    k = seated ? [107, 0] : [-106, 9];
  const a = polar(k, 111, seated ? (id.includes('curl') ? 1 + 89 * t : 89 - 89 * t) : 173 + 101 * t);
  seat(p, -86, 36, 241, 121, seated ? 151 : 0);
  rod(p, k, a, 10);
  fixed(p, k, h);
  profile(p, f, {
    h,
    s,
    nearside: [k, a, angle(k, a) - 86],
    hand: seated ? reach(s, [6, 13]) : reach(s, [173, 55]),
    look: seated ? 5 : 71,
  });
  p.oval(...a, 18, 18, gear);
  p.oval(...a, 7, 7, dark);
  p.oval(...k, 8, 8, gear);
}
// Look down from the head end. Depth projects up the page towards the
// feet. Lifting the arm and sweeping it towards the head are distinct axes.
function prone(p, f, t, id) {
  if (id === 'superman') {
    const h = [0, 0],
      s = [123, -46 * t],
      a = polar(h, 218, 181 + 11 * t);
    fixed(p, h);
    return profile(p, f, {
      h,
      s,
      hand: extend(s, -6 - 13 * t),
      nearside: [mix(h, a, 0.5), a, 112],
      look: 85 - 20 * t,
    });
  }
  const table = id.startsWith('hsd'),
    er = id.endsWith('90');
  const yRaise = id.includes('-y-'),
    sweep = id.includes('angel');
  if (table) {
    p.path('M-47 -159L47 -159L77 57L-77 57Z', gear);
    seat(p, -77, 57, 154, 109);
  }
  const depth = table ? 0.41 : 0.65;
  for (const side of [-1, 1]) {
    const q = p.at([0, 0], [0, 1], [side, 0]);
    limb(q, f, [22, -115 * depth], [[25, -220 * depth], [27, -329 * depth], -78]);
    const s = [side * 47, 0];
    if (!table) {
      const theta = sweep ? -80 + 162 * t : yRaise ? 43 : 0;
      const [x, y] = dir(theta);
      const raise = sweep ? 10 : (yRaise ? 28 : 41) * t;
      const w = off(s, side * x * (139 - raise * 0.29), y * 134 - raise);
      upper(p, f, s, [mix(s, w, 0.51), w]);
    } else if (side < 0) {
      upper(p, f, s, [
        [-67, 46],
        [2, 48],
      ]);
    } else if (er) {
      const e = [117, 1];
      // Upper arm supported in abduction. The dumbbell travels towards
      // the head, with the elbow resting on the same bolster throughout.
      pad(p, [52, 45], [142, 45], 13);
      rod(p, [76, 48], [76, 69]);
      p.oval(110, 28, 18, 15, gear);
      fixed(p, e);
      const [x, y] = dir(88 * t);
      upper(p, f, s, [e, off(e, 36 * y, 67 * x + 33 * y), 'db']);
    } else {
      const angle = 82 * (1 - smooth(t / 0.9));
      const e = polar(s, 71, angle),
        w = polar(e, 69, angle);
      upper(p, f, s, [e, w]);
      const axis = dir(90 - 86 * smooth((t - 0.5) / 0.5));
      grip(p.at(w, perp(axis), axis), [0, 0], 'hammer');
    }
    fixed(p, s);
  }
  const torso = p.at([0, 0], [0, -depth], [1, 0]).at([-256, 0]);
  frontTorso(torso, 0, f);
  p.oval(0, 23, 25, 27, dark);
  p.line('M-15 39Q0 47 15 39');
  if (f) p.oval(0, 1, 12, 12, gear);
}
export function core(book) {
  register(
    book,
    'banded-frog-pump banded-glute-bridge banded-hip-thrust barbell-glute-bridge dumbbell-glute-bridge dumbbell-hip-thrust frog-pump hip-thrust single-leg-glute-bridge smith-machine-hip-thrust stability-ball-hamstring-curl towel-hamstring-curl leap-offset-bridge',
    glutes,
    9,
  );
  register(book, 'lying-hamstring-walkout', glutes, 17, 5400);
  register(book, 'glute-bridge-march', glutes, 24, 4300, true);
  register(
    book,
    'crunch decline-sit-up dragon-flag lying-leg-raise reverse-crunch seated-knee-tuck toe-touch v-up weighted-crunch straight-leg-raise',
    abs,
    9,
  );
  register(book, 'bicycle-crunch flutter-kick heel-tap hollow-rock', abs, 12, 2400, true);
  register(book, 'russian-twist weighted-russian-twist torso-twist-stretch', twist, 16, 3600, true);
  register(book, 'cable-crunch', cableCrunch);
  register(
    book,
    'captains-chair-knee-raise hanging-knee-raise hanging-leg-raise l-sit-pull-up towel-pull-up',
    hang,
  );
  register(book, 'commando-pull-up', hang, 16, 4900, true);
  register(
    book,
    'banded-clamshell clamshell side-lying-hip-abduction side-lying-leg-raise side-plank-hip-dip hsd-side-lying-dumbbell-er-pillow',
    sideLying,
  );
  register(
    book,
    'insertional-neutral-band-plantarflexion-bent-knee insertional-neutral-band-plantarflexion-straight-knee supine-supported-chin-nod hsd-supine-dumbbell-scapular-protraction',
    rehab,
  );
  register(
    book,
    'back-extension glute-focused-back-extension reverse-hyperextension nordic-hamstring-curl',
    extensions,
  );
  register(
    book,
    'leg-curl leg-extension leg-press leg-press-calf-raise lying-leg-curl seated-leg-curl',
    legsMachine,
  );
  register(
    book,
    'prone-t-raise prone-y-raise reverse-snow-angel superman hsd-prone-horizontal-abduction-er hsd-prone-er-shoulder-elbow-90',
    prone,
    9,
  );
}
