import {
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

function curls(p, f, t, id) {
  const chair = /preacher|incline|concentration/.test(id),
    spider = id === 'spider-curl';
  const h = [0, chair ? 106 : 0],
    tilt = spider ? 55 : id.startsWith('concentration') ? 24 : id.includes('incline') ? -20 : 0;
  const s = polar(h, 125, tilt - 90);
  let leg = bent(h, chair ? [106, 221] : [0, 221]);
  if (chair) seat(p, -58, 132, 101, 106, id.includes('incline') ? 126 : 0);
  if (spider) {
    pad(p, [2, 41], [121, -26]);
    stand(p, 39, 26, 235);
    leg = bent(h, [-56, 208], 26);
  }
  const wrist = id.startsWith('wrist'),
    drag = id === 'drag-curl',
    preacher = id === 'preacher-curl',
    push = id.includes('pushdown');
  const bar = /barbell|drag|reverse-curl|wrist-curl/.test(id),
    cable = /rope|cable/.test(id);
  const a = preacher ? 44 : drag ? 88 + 42 * t : id.startsWith('concentration') ? 64 : 83;
  const elbow = polar(s, 72, a);
  const w = wrist
    ? polar(off(elbow, 14, 53), 25, 65 - (id === 'wrist-curl' ? 68 : 42) * t)
    : drag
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
function bench(p, f, t, id) {
  const ang = id.startsWith('incline') ? -34 : id.startsWith('decline') ? 16 : 0;
  const h = [0, 0],
    s = polar(h, 126, 180 - ang);
  const leg = bent(h, [135, 132]);
  const skull = id.includes('skull'),
    fly = id.includes('fly');
  const barbell = !(id.includes('dumbbell') || fly),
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
  } else if (fly) {
    const a = -85 + 79 * t;
    hand = extend(s, a, a - 19, id.includes('cable') ? null : 'db');
    farHand = extend(s, -185 - a, -166 - a, hand[2]);
    if (id.includes('cable')) {
      for (const [x, which] of [
        [171, hand],
        [-320, farHand],
      ]) {
        stand(p, x, 90, 151);
        anchor(p, [x, 120], which[1]);
      }
    }
  } else {
    const target = off(s, (id.startsWith('close') ? 51 : 30) * (1 - t), -47 - 90 * t);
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
    rod(p, [-217, 236], hand[1], 11);
    plate(p, off(hand[1], -27, 18), 34);
    box(p, -56, 238, 133, 12);
  }
  if (supported && !one) {
    pad(p, [-55, 85], [53, 22]);
    rod(p, [0, 55], [0, 235]);
  }
  let farLeg, farHand;
  if (one) {
    seat(p, -117, 155, 289, 81);
    farLeg = [[-45, 139], [-149, 123], 136];
    farHand = reach(s, [102, 146], 1, 'palm');
  } else if (meadows) farHand = reach(s, [32, 104]);
  fixed(p, h, a);
  profile(p, f, { h, s, nearside: leg, hand, farLeg, farHand, look: 45 });
}
function pull(p, f, t, id) {
  const low = id === 'seated-row',
    machine = id.startsWith('machine'),
    chair = low || machine;
  const pallof = id.includes('pallof'),
    kneel = id.startsWith('half'),
    face = id.includes('face-pull'),
    press = id === 'machine-chest-press';
  const h = [0, low ? 173 : chair || kneel ? 104 : 0],
    s = off(h, 0, -125);
  let leg = bent(h, low ? [205, 221] : chair ? [113, 221] : kneel ? [115, 221] : [0, 221]);
  let farLeg = kneel ? [[0, 216], [-110, 213], 105] : null;
  if (chair) seat(p, -48, h[1] + 27, low ? 132 : 120, 208 - h[1], press ? 145 : 0);
  const u = press || pallof ? 1 - t : t;
  const w = off(s, 137 - (face ? 102 : 94) * u, face ? -23 - 8 * u : pallof ? 24 : press ? 19 : 17 + 34 * u);
  const hand = reach(s, w, 1);
  if (machine) {
    stand(p, 201, -132, 236);
    rod(p, [200, -92], w);
    if (!press) pad(p, [47, -35], [47, 49]);
  } else if (id === 'towel-row') {
    rod(p, off(w, -15, 4), off(w, 28, -16), 9);
  } else {
    const x = pallof ? -145 : 292,
      y = face ? s[1] - 24 : pallof ? s[1] + 20 : s[1] + 40;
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
    farLeg,
    farHand: id.startsWith('single') ? extend(s, 80) : null,
  });
}
function dip(p, f, t, id) {
  const seated = /bench|chair/.test(id),
    assist = id === 'assisted-dip',
    weighted = id === 'weighted-dip';
  const w = [0, 0],
    s = [seated ? 48 : 16 + 18 * t, -131 + 75 * t],
    h = off(s, seated ? 5 : -27, 123);
  const a = seated ? [215, 129] : off(h, -67, 199);
  const hand = reach(s, w, 1);
  if (seated) seat(p, -132, 8, 148, 138, id.includes('chair') ? 109 : 0);
  else {
    stand(p, -105, -16, 316);
    rod(p, [-105, 0], [50, 0], 11);
    if (assist) {
      box(p, h[0] - 83, h[1] + 128, 116, 19);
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
    nearside: seated ? bent(h, a, -14) : [off(h, 21, 110), off(h, -72, 170), 63],
    hand,
    look: 8,
  });
}
function landmine(p, f, t) {
  const h = [0, 0],
    s = [4, -125],
    origin = [348, 235];
  const target = off(s, 45 + 61 * t, 10 - 97 * t);
  rod(p, origin, target, 11);
  plate(p, mix(origin, target, 0.83), 29);
  fixed(p, h, origin);
  profile(p, f, { h, s, hand: reach(s, target, 1), farHand: extend(s, 96), nearside: bent(h, [20, 219]) });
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
