import { frontHead, frontTorso, frontLeg } from './front.mjs';
import {
  upper,
  limb,
  dark,
  gear,
  grip,
  loopBand,
  off,
  polar,
  mix,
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
  anchor,
  cableTower,
  fixed,
} from './rig.mjs';

// Only the load and the hand move about the wrist.
function wristWork(p, f, t, id) {
  const h = [0, 0],
    s = [0, -125],
    flex = id === 'wrist-curl';
  const e = off(s, 9, 71),
    wrist = off(e, 33, 58);
  const w = polar(wrist, 23, flex ? 84 - 72 * t : 68 - 62 * t);
  fixed(p, h, e, wrist);
  profile(p, f, { h, s, hand: [e, wrist], nearside: bent(h, [0, 221]) });
  rod(p, wrist, w, 9);
  if (flex) plate(p, w, 20);
  else grip(p, w, 'db');
}
function curls(p, f, t, id) {
  if (id.startsWith('wrist')) return wristWork(p, f, t, id);
  const chair = /preacher|incline|concentration/.test(id),
    spider = id === 'spider-curl';
  const h = [0, chair ? 106 : 0],
    tilt = spider ? 55 : id.startsWith('concentration') ? 42 : id.includes('incline') ? -20 : 0;
  const s = polar(h, 125, tilt - 90);
  let leg = bent(h, chair ? [106, 221] : [0, 221]);
  if (chair) seat(p, -58, 132, 101, 106);
  if (id.includes('incline')) pad(p, [-30, 117], [-88, -40], 22);
  if (spider) {
    pad(p, [2, 41], [121, -26]);
    stand(p, 39, 26, 235);
    leg = bent(h, [-56, 208], 26);
  }
  const drag = id === 'drag-curl',
    preacher = id === 'preacher-curl',
    push = id.includes('pushdown');
  const bar = /barbell|drag|reverse-curl/.test(id),
    cable = /rope|cable/.test(id);
  const a = preacher ? 44 : drag ? 88 + 42 * t : id.startsWith('concentration') ? 64 : 83;
  const elbow = id.startsWith('concentration') ? [101, 88] : polar(s, 72, a);
  const w = drag
    ? off(s, 39, 135 - 105 * t)
    : polar(elbow, 68, push ? -8 + 87 * t : preacher ? 34 - 96 * t : 76 - 132 * t);
  const hand = [elbow, w, bar ? 'bar' : cable || preacher ? null : id === 'hammer-curl' ? 'hammer' : 'db'];
  if (cable) {
    const y = push ? -196 : 205;
    cableTower(p, 206, y);
    anchor(p, [206, y], w);
    if (id.includes('rope')) rod(p, w, off(w, 21, push ? -21 : 21), 6);
  }
  if (preacher) {
    pad(p, [24, 9], [99, 69]);
    stand(p, 88, 75, 235);
    rod(p, [113, 64], w);
  }
  fixed(p, h, leg[1]);
  profile(p, f, {
    h,
    s,
    hand,
    nearside: leg,
    look: tilt * 0.6,
    farHand: id.startsWith('concentration') ? reach(s, [17, 71]) : null,
  });
}
function arms(p, f, t, id) {
  const kick = id === 'tricep-kickback',
    raise = id.includes('raise'),
    pulldown = id === 'straight-arm-pulldown';
  const h = kick ? [-63, 39] : [0, 0],
    s = polar(h, 125, kick ? -31 : pulldown ? -78 : -90);
  const leg = bent(h, [0, 221]);
  let hand;
  if (id === 'dumbbell-overhead-tricep-extension') {
    const pelvis = [0, 107],
      shoulder = [0, -18],
      elbow = off(shoulder, 5, -71);
    const w = polar(elbow, 68, -90 - 108 * t);
    seat(p, -64, 134, 129, 105);
    fixed(p, pelvis, elbow);
    return profile(p, f, {
      h: pelvis,
      s: shoulder,
      nearside: bent(pelvis, [107, 221]),
      hand: [elbow, w, 'db'],
      farHand: [off(elbow, -12, 0), w],
    });
  }
  if (kick) {
    const e = off(s, -65, 22);
    hand = [e, polar(e, 67, 96 + 73 * t), 'db'];
  } else if (raise || pulldown || id.startsWith('standing-straight')) {
    const a = pulldown ? -57 + 135 * t : raise ? 76 - 79 * t : 5 + 91 * t;
    hand = extend(s, a, a - 4, id.startsWith('plate') ? 'plate' : id === 'front-raise' ? 'db' : null);
  } else {
    const elbow = off(s, -5, -72);
    hand = [elbow, polar(elbow, 69, 157 + 116 * t), id === 'overhead-tricep-extension' ? null : 'db'];
  }
  if (!hand[2]) {
    const x = raise || id === 'overhead-tricep-extension' ? -146 : 256,
      y = raise || x < 0 ? 208 : pulldown ? -275 : -137;
    cableTower(p, x, y);
    anchor(p, [x, y], hand[1], id.startsWith('standing'));
  }
  fixed(p, h, leg[1]);
  profile(p, f, {
    h,
    s,
    nearside: leg,
    hand,
    farHand: id.startsWith('single') || id === 'cable-front-raise' ? extend(s, 91) : null,
  });
}
// Look along the bench so the viewer can see both arms open laterally.
function fly(p, f, t, cable) {
  const hip = cable ? 104 : 67;
  const q = p.at([0, 0], [0, cable ? 0.81 : 0.49], [1, 0]).at([-256, 0]);
  seat(p, -44, hip + 20, 88, 94);
  box(p, -41, -43, 82, hip + 62, dark);
  for (const side of [-1, 1]) {
    const a = [side * 79, hip + 93];
    fixed(p, a);
    limb(p.at([0, 0], [0, 1], [side, 0]), f, [21, hip], [[71, hip - 15], [79, hip + 93], -5]);
  }
  frontHead(p.at([-256, 0]), 0, f);
  frontTorso(q, 0, f);
  for (const side of [-1, 1]) {
    const near = p.at([0, 0], [0, 1], [side, 0]);
    const s = [f ? 43 : 50, 5],
      angle = -94 + 99 * (cable ? 1 - t : t);
    const e = polar(s, 70, angle),
      w = polar(e, 69, angle - 17);
    if (cable) {
      stand(near, 220, -19, hip + 113);
      anchor(near, [220, hip + 97], w);
    }
    upper(near, f, s, [e, w, cable ? null : 'db']);
  }
}
function bench(p, f, t, id) {
  if (id.includes('fly')) return fly(p, f, t, id.includes('cable'));
  const ang = id.startsWith('incline') ? -34 : id.startsWith('decline') ? 16 : 0;
  const h = [0, 0],
    s = polar(h, 126, 180 - ang);
  const leg = ang > 0 ? bent(h, [151, 43], -42) : bent(h, [135, 132]);
  if (ang > 0) {
    rod(p, [70, 36], [172, 64]);
    p.oval(168, 12, 14, 14, gear);
    p.oval(139, 58, 13, 13, gear);
  }
  const skull = id.includes('skull');
  const barbell = !id.includes('dumbbell'),
    smith = id.startsWith('smith');
  const end = polar(h, 207, 180 - ang);
  pad(p, off(end, 0, 38), [5, 38], 20);
  pad(p, [0, 38], [78, 38], 20);
  rod(p, [-48, 39 - 48 * Math.tan((-ang * Math.PI) / 180)], [-48, 151]);
  rod(p, [51, 43], [51, 151]);
  rod(p, [-83, 151], [83, 151]);
  if (smith) stand(p, s[0], -207, 148);
  let hand, farHand;
  if (skull) {
    const elbow = off(s, -12, -71);
    hand = [elbow, polar(elbow, 69, -93 - 92 * t), barbell ? 'bar' : 'db'];
    if (id.startsWith('single') || barbell) farHand = [off(elbow, -10, -3), hand[1]];
    else farHand = shift(hand, -29, -8);
  } else {
    if (barbell) t = 1 - t;
    const target = off(s, smith ? 0 : (id.startsWith('close') ? 51 : 30) * (1 - t), -47 - 90 * t);
    hand = reach(s, target, 1, barbell ? 'bar' : 'db');
    farHand = shift(hand, -26, -6);
    farHand[2] = barbell ? null : 'db';
  }
  fixed(p, h, s, leg[1]);
  profile(p, f, { h, s, hand, farHand, nearside: leg, look: ang - 90 });
}
function row(p, f, t, id) {
  const flat = id === 'pendlay-row',
    supported = /chest-supported|one-arm/.test(id),
    meadows = id === 'meadows-row';
  const h = [-67, flat ? 74 : 41],
    s = polar(h, 123, flat ? -4 : supported ? -26 : -31);
  const a = [0, 221],
    leg = bent(h, a),
    one = id.startsWith('one-arm');
  const bar = /barbell|pendlay|meadows/.test(id);
  let hand = reach(s, off(s, -5 - 46 * t, 138 - 90 * t), 1, bar ? 'bar' : 'db');
  if (id === 't-bar-row' || meadows) {
    const pin = [-217, 236],
      w = polar(pin, 270, -24 - 22 * t);
    hand = reach(s, w);
    rod(p, pin, w, 11);
    fixed(p, pin);
    box(p, -56, 238, 133, 12);
  }
  if (supported && !one) {
    rod(p, [142, 232], [142, -61]);
    rod(p, [142, 232], [-67, 232]);
    pad(p, [-26, 67], [69, 17], 22);
    rod(p, [55, 26], [142, 97]);
    hand[2] = null;
    rod(p, [142, -61], hand[1], 9);
    rod(p, off(hand[1], 0, -13), off(hand[1], 0, 13));
  }
  let farLeg, farHand;
  if (meadows) farLeg = bent(h, [-98, 221]);
  if (one) {
    seat(p, -117, 155, 289, 81);
    farLeg = [[-45, 139], [-149, 123], 136];
    farHand = reach(s, [102, 146], 1, 'palm');
  } else if (meadows) farHand = reach(s, [32, 104]);
  fixed(p, h, a);
  profile(p, f, { h, s, nearside: leg, hand, farLeg, farHand, look: 45 });
  if (id === 't-bar-row' || meadows) plate(p, mix(hand[1], [-217, 236], 0.16), 30);
}
function facePull(p, f, t, id) {
  const cable = id === 'face-pull',
    source = [-302, cable ? -127 : -37];
  const q = p.at([0, 0], [0, 1], [0.76, 0.04]).at([-256, 0]);
  stand(p, source[0], source[1] - 16, 347);
  const rope = [-96 + 45 * t, -35];
  fixed(p, source);
  if (cable) anchor(p, source, rope);
  for (const side of [-1, 1]) {
    frontLeg(p.at([0, 0], [0, 1], [side, 0]), [22, 119], [42, 330], f);
    if (side === 1) {
      frontHead(q, 0, f);
      frontTorso(q, 0, f);
    }
    const s = [side * (f ? 34 : 39), 7];
    const w = [-105 + 93 * t + side * (13 + 42 * t), -27 - 11 * t],
      e = [-54 + 54 * t + side * (29 + 69 * t), 1 + 7 * t];
    loopBand(p, cable ? rope : source, w, 5);
    upper(p, f, s, [e, w]);
  }
}
// An oblique view separates the sideways cable from the forward press.
function antiRotation(p, f, t, id) {
  const kneel = id.startsWith('half');
  const h = [0, 0],
    pin = [-215, -102];
  cableTower(p, pin[0], pin[1], kneel ? 129 : 238);
  const a = kneel ? [97, 108] : [40, 216];
  const trail = kneel ? [[0, 110], [-105, 102], 146] : bent(h, [-43, 216]);
  fixed(p, a, pin, h);
  const w = [11 + 72 * t, -100 + 12 * t],
    right = off(w, 8, -3);
  limb(p, f, h, trail);
  limb(p, f, h, bent(h, a));
  const torso = p.at([0, -122], [0, 1], [0.83, -0.09]).at([-256, 0]);
  frontHead(torso, 0, f);
  frontTorso(torso, 0, f);
  for (const sign of [-1, 1]) {
    const shoulder = [sign * 37, -109 - 4 * sign];
    const wrist = sign > 0 ? right : w;
    const elbow = off(mix(shoulder, wrist, 0.5), sign * 29 * (1 - t), 61 * (1 - t));
    upper(p, f, shoulder, [elbow, wrist]);
  }
  anchor(p, pin, w, id.startsWith('banded'));
  grip(p, w);
}
function pull(p, f, t, id) {
  if (id.includes('pallof')) return antiRotation(p, f, t, id);
  if (id.includes('face-pull')) return facePull(p, f, t, id);
  const low = id === 'seated-row',
    machine = id.startsWith('machine'),
    chair = low || machine;
  const press = id === 'machine-chest-press';
  const h = [0, low ? 173 : chair ? 104 : 0],
    s = off(h, 0, -125);
  let leg = bent(h, low ? [205, 221] : chair ? [113, 221] : [0, 221]);
  if (chair) seat(p, -48, h[1] + 27, low ? 132 : 120, 208 - h[1], press ? 145 : 0);
  const u = press ? 1 - t : t;
  const w = off(s, 137 - 94 * u, press ? 19 : 17 + 34 * u);
  const hand = reach(s, w, 1);
  if (machine) {
    stand(p, 201, -132, 236);
    rod(p, [200, -92], w);
    if (!press) pad(p, [47, -35], [47, 49]);
  } else if (id === 'towel-row') {
    // The towel goes in front of the two hands below.
  } else {
    const x = 292,
      y = s[1] + 40;
    cableTower(p, x, y);
    anchor(p, [x, y], w, id.includes('band'));
  }
  if (low) pad(p, [215, 225], [242, 171]);
  fixed(p, h, leg[1]);
  profile(p, f, {
    h,
    s,
    hand,
    nearside: leg,
    farHand: id.startsWith('single') ? extend(s, 80) : id === 'towel-row' ? shift(hand, 43, -15) : null,
  });
  if (id === 'towel-row') {
    const q = p.at(w);
    q.path('M-4 -5L46 -20L53 12L42 13L39 -8L8 4L6 29L-7 27Z', gear);
    q.line('M-4 21L4 23 M43 7L51 6 M12 -3L36 -12');
  }
}
function dip(p, f, t, id) {
  const seated = /bench|chair/.test(id),
    assist = id === 'assisted-dip',
    weighted = id === 'weighted-dip';
  const w = [0, 0],
    s = [seated ? 48 : 16 + 18 * t, -131 + 64 * t],
    h = off(s, seated ? 5 : -27, 123);
  const bench = id === 'bench-dip';
  const a = bench ? [274, -4] : [215, 129];
  if (bench) seat(p, 222, 10, 114, 136);
  const hand = reach(s, w, 1);
  if (seated) seat(p, -132, 8, 148, 138, id.includes('chair') ? 109 : 0);
  else {
    stand(p, -105, -16, 316);
    rod(p, [-105, 0], [50, 0], 11);
    if (assist) {
      box(p, h[0] - 83, h[1] + 123, 116, 19);
      stand(p, -135, -204, 316);
    }
  }
  if (weighted) {
    rod(p, h, off(h, 31, 118), 5);
    plate(p, off(h, 31, 118), 34);
  }
  fixed(p, w);
  profile(p, f, {
    h,
    s,
    nearside: seated ? bent(h, a, -44) : [off(h, 21, 110), off(h, -82, assist ? 81 : 170), assist ? 145 : 63],
    hand,
    look: 8,
  });
}
function landmine(p, f, t) {
  const h = [0, 0],
    s = [4, -125],
    origin = [348, 235];
  const target = polar(origin, 474, 228 + 15.5 * t);
  rod(p, origin, target, 11);
  plate(p, mix(origin, target, 0.83), 29);
  fixed(p, h, origin);
  profile(p, f, {
    h,
    s,
    hand: reach(s, target, 1),
    farHand: extend(s, 96),
    nearside: bent(h, [61, 211]),
    farLeg: bent(h, [-70, 210], 11),
  });
}
export function strength(book) {
  register(
    book,
    'barbell-bicep-curl bicep-curl cable-curl cable-triceps-pushdown concentration-curl drag-curl hammer-curl incline-dumbbell-curl preacher-curl reverse-curl rope-hammer-curl rope-tricep-pushdown spider-curl wrist-curl wrist-extension',
    curls,
  );
  register(
    book,
    'cable-front-raise dumbbell-overhead-tricep-extension front-raise overhead-tricep-extension plate-front-raise single-arm-dumbbell-tricep-extension straight-arm-pulldown tricep-kickback standing-straight-arm-band-shoulder-extension',
    arms,
  );
  register(
    book,
    'barbell-bench-press close-grip-bench-press decline-bench-press decline-dumbbell-press dumbbell-bench-press dumbbell-fly dumbbell-skull-crusher incline-bench-press incline-cable-fly incline-dumbbell-press single-dumbbell-skullcrusher skull-crusher smith-machine-bench-press',
    bench,
  );
  register(
    book,
    'barbell-row chest-supported-row dumbbell-bent-over-row meadows-row one-arm-dumbbell-row pendlay-row t-bar-row',
    row,
  );
  register(
    book,
    'banded-face-pull banded-pallof-press banded-row face-pull half-kneeling-pallof-press machine-chest-press machine-row pallof-press seated-row single-arm-cable-row towel-row',
    pull,
  );
  register(book, 'assisted-dip bench-dip chair-dip dip parallel-bar-dips weighted-dip', dip);
  register(book, 'landmine-press', landmine);
}
