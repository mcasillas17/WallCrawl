import {
  off,
  polar,
  mul,
  dir,
  perp,
  mix,
  lerp,
  joint,
  register,
  fixed,
  smooth,
  wave,
  grip,
  upper,
  seat,
  box,
  stand,
  rod,
  pad,
  loopBand,
  bar,
  anchor,
  ink,
  gear,
  dark,
  plate,
} from './rig.mjs';
import { frontTorso, frontHead, frontLeg, frontShoe } from './front.mjs';

function torso(p, f, [x, y], tilt = 0, scale = 1) {
  const v = dir(tilt);
  const q = p.at([x, y], mul(perp(v), scale), v).at([-256, 0]);
  frontHead(q, 0, f);
  frontTorso(q, 0, f);
}
function thigh(p, f, h, k, a, side, toe = 0) {
  const q = p.at(h, [0, 1], [side, 0]);
  const local = ([x, y]) => [(x - h[0]) * side, y - h[1]];
  const shin = q.bone(local(k), local(a), 105);
  shin.path('M-12 -3Q-23 28 -11 65L-9 105L9 105Q8 79 16 48Q24 20 12 -5Z', f ? gear : ink);
  shin.line('M11 18Q12 29 8 39 M-8 87Q1 90 9 87');
  const leg = q.bone([0, 0], local(k), 105);
  leg.path('M-22 -5Q-24 51 -14 101Q-4 119 13 105C16 98 35 18 23 -6Z', f ? gear : ink);
  leg.line('M-7 96Q-1 103 7 96 M11 39Q12 57 8 72');
  if (!f) leg.path('M-23 0L-26 57Q-5 64 25 59Q32 26 25 0Z', gear);
  const axis = dir(-toe);
  // Rotate about the planted heel when the opposite foot turns up.
  frontShoe(p.at(off(a, 0, 19), [-axis[1] * side, axis[0]], [axis[0] * side, axis[1]]), [0, -19]);
}

function lift(p, f, t, id) {
  const press = id.includes('press'),
    shrug = id.includes('shrug'),
    dip = id === 'push-press' ? 31 * Math.sin(Math.PI * Math.min(t / 0.62, 1)) ** 2 : 0;
  const seated = /^machine|pec-deck|^hsd-|^dumbbell-shoulder/.test(id),
    width = f ? 43 : 52;
  const machine = id.includes('machine') || id.includes('pec-deck'),
    bent = /delt|rear-delt-fly/.test(id) && !id.includes('cable');
  const tilt = id === 'dumbbell-side-bend' ? -22 * t : 0;
  const drop = (seated ? 81 : bent ? 64 : 0) + dip + (tilt ? 11 * t : 0);
  const pivot = [-44 * t * (tilt ? 1 : 0), drop],
    hp = [0, 117 + drop];
  const fx = seated ? 52 : 43;
  if (seated) seat(p, -59, 247, 118, 104, 0);
  if (machine || id === 'dumbbell-shoulder-press') {
    stand(p, 0, -100, 350);
    box(p, -46, 26, 92, 216, dark);
  }
  for (const side of [-1, 1]) {
    const a = [side * fx, 330 - (id === 'cable-fly' && side < 0 ? 18 : 0)],
      h = [side * 23, hp[1]];
    if (seated || id === 'push-press')
      thigh(p, f, h, [side * (seated ? 62 : 38 + dip * 0.5), seated ? 232 : 227 + dip * 0.4], a, side);
    else frontLeg(p.at([0, 0], [0, 1], [side, 0]), [23, bent ? 158 : 117], [fx, a[1]], f);
    fixed(p, a);
  }
  const hands = [];
  for (const side of [-1, 1]) {
    const s = off(pivot, side * width, 10 + side * tilt * 0.83 - (shrug ? 18 * t : 0)),
      a = 88 - 90 * t;
    let e = polar(s, 70, side === 1 ? a : 180 - a),
      w = polar(e, 68, side === 1 ? a - 8 : 188 - a),
      kind = 'hammer';
    if (press) {
      const narrow = id === 'arnold-press' ? 64 * (1 - t) : 0;
      const dy = id === 'push-press' ? smooth((t - 0.33) / 0.67) : t;
      w = off(
        pivot,
        side * (/^(overhead|push)-press$/.test(id) ? 73 : 86 - 23 * dy - narrow),
        -12 - 113 * dy,
      );
      e = off(pivot, side * (109 - 31 * dy - narrow), 53 - 109 * dy);
      if (id === 'arnold-press') {
        // The dumbbell rotates outwards as the elbows open up.
        const span = 22 - 16 * Math.sin(Math.PI * t);
        const axis = dir(side * (180 - 180 * t));
        const q = p.at(w, perp(axis), axis);
        rod(q, [-span, 0], [span, 0], 6);
        for (const d of [-1, 1]) box(q, span * d - 5, -15, 10, 30);
        kind = null;
      }
    } else if (shrug || id === 'dumbbell-side-bend') {
      e = off(s, side * 7, 71);
      w = off(e, side * 6, 69);
      if (id === 'dumbbell-side-bend' && side > 0) {
        e = off(s, 37, 38);
        w = [32, 116];
        kind = null;
      }
    } else if (id === 'upright-row') {
      e = off(s, side * (8 + 61 * t), 71 - 80 * t);
      w = off(pivot, side * 45, 148 - 113 * t);
    } else if (id === 'arm-circles') {
      const theta = 19 * wave(t);
      e = off(s, side * (64 + 4 * wave(t + 0.25)), theta);
      w = off(s, side * (124 + 11 * wave(t + 0.25)), theta * 2);
      kind = null;
    } else if (id.includes('scaption')) {
      const u = side > 0 ? t : 0;
      const [x, y] = dir(81 - (seated ? 151 : 81) * u);
      e = off(s, side * 56 * x, 69 * y);
      w = off(s, side * 111 * x, 138 * y);
      if (side < 0) {
        kind = null;
        if (seated) {
          e = off(s, -17, 56);
          w = off(pivot, 31, 34);
        }
      }
    } else if (bent) {
      const [x, y] = dir(92 - 92 * t);
      e = off(s, side * 70 * x, 70 * y);
      w = off(e, side * (65 * x - 17 * y), 63 * y + 14 * x);
    } else if (id === 'machine-lateral-raise') {
      w = off(e, side * 24, -27);
      pad(p, off(e, -16, 13), off(e, 16, 13));
      rod(p, off(e, 0, 15), [0, 116]);
    } else if (/fly|pec-deck|pull-apart/.test(id)) {
      const u = /^cable-fly|^pec-deck/.test(id) ? 1 - t : t;
      const low = id === 'cable-rear-delt-fly' ? -24 : 13;
      w = off(pivot, side * lerp(low, 185, u), 42 - u * 19);
      e = off(pivot, side * lerp(66, 117, u), 62 - 34 * u);
      // The hands travel in depth. Keep a soft elbow instead of rowing.
      if (id.includes('cable') || id === 'band-pull-apart') {
        w[1] = pivot[1] + 18;
        e = off(mix(s, w, 0.5), side * (id === 'band-pull-apart' ? 0 : 11) * (1 - u), 8);
      }
      kind = null;
    }
    if (id.startsWith('cable')) {
      const orig = [(id === 'cable-fly' ? side : -side) * 242, id.includes('lateral') ? 312 : 20];
      stand(p, orig[0], -40, 350);
      anchor(p, orig, w);
      kind = null;
    }
    if (machine) {
      kind = null;
      rod(p, w, off(w, 0, -24));
      rod(p, off(w, 0, -24), [side * 35, -70]);
    }
    hands.push({ s, e, w, kind });
  }
  torso(p, f, pivot, tilt, bent ? 0.66 : 1);
  const weighted = /^overhead-press|^push-press|^shrug|upright/.test(id);
  if (weighted) bar(p, hands[0].w, hands[1].w);
  if (id === 'reverse-pec-deck') box(p, -28, 109, 56, 75, dark);
  if (id === 'band-pull-apart') loopBand(p, hands[0].w, hands[1].w);
  for (const { s, e, w, kind } of hands) upper(p, f, s, [e, w, weighted ? null : kind]);
}

function wide(p, f, t, id) {
  if (id === 'sumo-deadlift') t = 1 - t;
  const sideSquat = /cossack|lateral-lunge/.test(id),
    curtsy = id.includes('curtsy');
  const shift = sideSquat ? wave(t) : curtsy ? t : 0,
    amount = sideSquat ? shift * shift : t;
  const hipX = shift * (curtsy ? 34 : 83),
    hipY = 118 + amount * (sideSquat ? 79 : 102);
  const center = [hipX, hipY - 118];
  const dumb = id.startsWith('dumbbell'),
    lift = id === 'sumo-deadlift' || id === 'dumbbell-sumo-deadlift';
  for (const sign of [-1, 1]) {
    const near = shift * sign;
    const hip = [hipX + sign * 24, hipY];
    let a = [sign * (sideSquat ? 148 : curtsy ? 52 : 107), 330];
    let k = [sign * (66 + 49 * amount), 221 + 47 * amount];
    if (sideSquat)
      k = near > 0 ? [sign * (86 + 41.5 * near + 31.5 * amount), 224 + 42 * amount] : mix(hip, a, 0.5);
    if (curtsy) {
      k = sign < 0 ? [-31 + 113 * t, 228 + 80 * t] : [53, 223 + 12 * t];
      if (sign < 0) a = [-52 + 182 * smooth(t / 0.73), 330 - 26 * t - 17 * Math.sin(Math.PI * t)];
    }
    if (!curtsy || sign > 0) fixed(p, a);
    thigh(p, f, hip, k, a, sign, id === 'cossack-squat' && near < 0 ? amount * 58 : 0);
  }
  if (lift) center[1] += 37 * t;
  torso(p, f, center, 0, lift ? 1 - 0.31 * t : 1);
  const both = lift || id === 'dumbbell-sumo-squat';
  const hands = [];
  for (const sign of [-1, 1]) {
    const s = off(center, sign * (f ? 43 : 52), 10);
    const w = both
      ? off(center, sign * (lift ? 49 : 11), 147 + (lift ? 14 * t : 0))
      : dumb
        ? off(s, sign * 11, 136)
        : off(center, sign * 10, 35);
    hands.push(w);
    upper(p, f, s, [
      both ? mix(s, w, 0.5) : off(s, sign * 14, 66),
      w,
      dumb && id !== 'dumbbell-sumo-squat' ? 'db' : null,
    ]);
  }
  if (id === 'sumo-deadlift') {
    bar(p, off(hands[0], -70, 0), off(hands[1], 70, 0));
    for (const sign of [-1, 1]) box(p, sign * 144 - 8, hands[0][1] - 49, 16, 98, dark);
  }
  if (id === 'dumbbell-sumo-squat') grip(p, off(center, 0, 150), 'db');
}

function abduction(p, f, t, id) {
  const seatMode = /seated|machine/.test(id),
    cable = id.includes('cable'),
    inward = id.includes('adduction');
  const center = [0, seatMode ? 80 : 0],
    u = inward ? 1 - t : t;
  const knees = [],
    feet = [];
  if (seatMode) {
    seat(p, -63, 250, 126, 102);
    if (id.includes('machine')) stand(p, 0, 40, 349);
  }
  for (const sign of [-1, 1]) {
    const h = off(center, sign * 24, 119);
    const a = seatMode
      ? [sign * (51 + (id.includes('machine') ? 64 * u : 0)), 330]
      : sign > 0
        ? [47, 330]
        : [-57 - 114 * u + (inward ? 80 * t : 0), 316 - 48 * u * u];
    const k = seatMode ? [sign * (40 + 80 * u), 231] : mix(h, a, 0.5);
    thigh(p, f, h, k, a, sign);
    feet.push(a);
    knees.push(k);
    if (sign > 0 && !seatMode) fixed(p, a);
    if (id.includes('machine')) {
      const padAt = off(k, sign * (inward ? -24 : 24), 0);
      rod(p, [0, 273], padAt);
      p.oval(...padAt, 10, 24, gear);
    }
  }
  if (cable) {
    const x = inward ? -206 : 194;
    stand(p, x, -62, 350);
    anchor(p, [x, 304], feet[0]);
  } else if (id.includes('band')) loopBand(p, ...(seatMode ? knees : feet).map((pt) => off(pt, 0, -19)), 12);
  torso(p, f, center);
  for (const sign of [-1, 1]) {
    const s = off(center, sign * (f ? 44 : 51), 9),
      braced = cable && sign === (inward ? -1 : 1);
    const w =
      id.includes('contraction') && sign === 1
        ? [94, 55]
        : braced
          ? [sign * (inward ? 206 : 194), 41]
          : off(center, sign * 48, 106);
    upper(p, f, s, [off(s, sign * (braced ? 70 : 34), braced ? 28 : 59), w, null]);
  }
  if (id.includes('contraction')) seat(p, 99, 143, 95, 207, 88);
}
function chop(p, f, t, id) {
  const elastic = id.startsWith('band'),
    a = elastic ? [-235, 299] : [-235, -105],
    w = [-117 + 232 * t, elastic ? 123 - 199 * t : -74 + 197 * t];
  stand(p, a[0], -110, 349);
  anchor(p, a, w, elastic);
  for (const d of [-1, 1]) frontLeg(p.at([0, 0], [0, 1], [d, 0]), [23, 117], [69, 330], f);
  fixed(p, a);
  const c = [w[0] * 0.36, 0];
  torso(p, f, c, (t - 0.5) * 17);
  for (const d of [-1, 1]) {
    const s = off(c, d * 44, 10),
      v = off(w, 8 * d, 0);
    upper(p, f, s, [off(mix(s, v, 0.52), d * 15, 22), v]);
  }
}

function vertical(p, f, t, id) {
  const pull = id.includes('pulldown'),
    elastic = id.startsWith('banded'),
    assist = id.startsWith('assisted');
  const u = id.startsWith('negative') ? 1 - t : t,
    top = -122,
    scap = id.startsWith('scapular');
  const half = id.startsWith('close') ? 29 : id.startsWith('wide') ? 134 : id.includes('chin') ? 58 : 98;
  const y = pull ? 2 : -u * (scap ? 17 : 118);
  const center = [0, y],
    hands = [];
  if (pull) {
    seat(p, -58, 171, 116, 108);
    stand(p, 0, -198, 280);
    if (!elastic) anchor(p, [0, -198], [0, top + 135 * u]);
  } else {
    if (assist) {
      rod(p, [-155, top], [155, top]);
      stand(p, -155, -128, 381);
      stand(p, 155, -128, 381);
      box(p, -93, y + 241, 186, 20);
    }
  }
  for (const sign of [-1, 1]) {
    const q = p.at([0, 0], [0, 1], [sign, 0]);
    if (assist) {
      const thigh = q.bone([24, y + 118], [36, y + 221], 105);
      thigh.path('M-24 -8Q-24 89 -15 112Q1 136 16 110L25 -6Z', f ? gear : ink);
      thigh.line('M-13 103 Q0 92 13 103 M-22 43 Q0 50 22 43');
    } else if (pull) thigh(p, f, [sign * 25, y + 118], [sign * 49, y + 194], [sign * 41, y + 260], sign);
    else frontLeg(q, [24, y + 118], [16, y + 327], f);
    const s = off(center, sign * (f ? 43 : 52), 9);
    const w = [sign * half, top + (pull ? 135 * u : 0)];
    if (!pull) fixed(p, w);
    const e = scap ? mix(s, w, 0.5) : joint(s, w, 71, 69, sign);
    hands.push({ s, e, w });
  }
  torso(p, f, center);
  if (id.includes('weighted')) {
    pad(p, [-28, y + 104], [28, y + 104], 10);
    for (const sign of [-1, 1]) rod(p, [sign * 22, y + 105], [0, y + 189], 4);
    plate(p, [0, y + 196], 31);
  }
  const [l, r] = hands.map((h) => h.w);
  if (!elastic && !id.includes('neutral')) bar(p, off(l, -17, 0), off(r, 17, 0), false);
  else if (elastic) for (const w of [l, r]) loopBand(p, w, [0, -194]);
  if (id.includes('neutral')) for (const w of [l, r]) rod(p, off(w, -8, -23), off(w, 7, 15));
  for (const { s, e, w } of hands) upper(p, f, s, [e, w]);
}

export function standing(book) {
  register(
    book,
    'arnold-press band-pull-apart bent-over-rear-delt-raise cable-fly cable-lateral-raise cable-rear-delt-fly dumbbell-lateral-raise dumbbell-shoulder-press dumbbell-shrug dumbbell-side-bend machine-lateral-raise machine-shoulder-press overhead-press pec-deck push-press rear-delt-fly reverse-pec-deck shrug standing-dumbbell-press upright-row standing-dumbbell-scaption hsd-seated-dumbbell-scaption',
    lift,
  );
  register(book, 'arm-circles', lift, 12, 1850, true);
  register(book, 'banded-woodchop cable-woodchop', chop);
  register(
    book,
    'curtsy-lunge dumbbell-curtsy-lunge dumbbell-sumo-deadlift dumbbell-sumo-squat sumo-deadlift',
    wide,
  );
  register(book, 'cossack-squat dumbbell-lateral-lunge lateral-lunge', wide, 16, 4900, true);
  register(
    book,
    'banded-seated-hip-abduction banded-standing-hip-abduction cable-standing-hip-abduction cable-standing-hip-adduction hip-abduction-machine hip-adduction-machine standing-isometric-gluteal-contraction',
    abduction,
  );
  register(
    book,
    'assisted-chin-up assisted-pull-up banded-lat-pulldown chin-up close-grip-lat-pulldown lat-pulldown negative-pull-up neutral-grip-pull-up pull-ups scapular-pull-up weighted-chin-up weighted-pull-up wide-grip-lat-pulldown',
    vertical,
  );
}
