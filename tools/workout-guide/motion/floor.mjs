import {
  off,
  mix,
  dir,
  polar,
  angle,
  register,
  fixed,
  keys,
  wave,
  smooth,
  joint,
  arm,
  head,
  limb,
  upper,
  profile,
  bent,
  reach,
  shift,
  seat,
  stand,
  rod,
  pad,
  loopBand,
  gear,
  dark,
} from './rig.mjs';

function push(p, f, t, id) {
  const incline = id === 'incline-push-up',
    decline = id === 'decline-push-up',
    knees = id === 'knee-push-up';
  const clap = id === 'explosive-push-up',
    scap = id === 'scapular-push-up';
  const depth = scap ? 13 : clap ? 99 : 77;
  const u = clap ? 1 - t : t,
    base = incline ? -104 : 0;
  const a = knees ? [-336, -80] : [-324, decline ? -136 : -43];
  const start = knees ? [-220, -12] : a;
  const y = base - 146 + depth * u - (clap ? 21 * smooth((t - 0.72) / 0.28) : 0);
  const s = [start[0] + Math.sqrt((knees ? 240 : 344) ** 2 - (y - start[1]) ** 2), y];
  const h = mix(s, start, knees ? 0.53 : 0.366);
  const w = [incline ? -52 : 1, base - 8 - (clap ? 26 * smooth((t - 0.72) / 0.28) : 0)];
  if (incline) seat(p, -90, 0 + base, 139, 104);
  if (decline) seat(p, -368, -93, 106, 93);
  fixed(p, start);
  if (!clap) fixed(p, w);
  let hand = reach(s, w, 1, 'palm'),
    farHand = shift(hand, 14, -3);
  if (scap) hand = [mix(s, w, 0.5), w, 'palm'];
  const near = knees ? [start, a, 132] : [mix(h, a, 0.5), a, 71];
  const far = shift(near, -9, -4);
  profile(p, f, { h, s, hand, farHand, nearside: near, farLeg: far, look: angle(h, s) + 93 });
  if (id.startsWith('weighted')) pad(p, off(s, -30, -36), off(h, 12, -35), 13);
}
function pushFront(p, f, t, id) {
  const jack = id === 'plank-jack',
    tap = id.includes('tap'),
    diamond = id === 'diamond-push-up',
    wide = id === 'wide-push-up' || diamond,
    type = id === 'typewriter-push-up';
  const x = wide || jack || tap ? 0 : wave(t) * (type ? 62 : 85),
    y = jack || tap ? 0 : wide ? 90 * t : type ? 87 : 86 * wave(t) ** 2;
  const yBody = y * 0.35;
  const center = [x, yBody],
    taps = [];
  for (const sign of [-1, 1]) {
    const ankle = [sign * (jack ? 18 + 102 * t : 36), jack ? -265 + 33 * t * t : -221],
      hip = off(center, sign * 25 - x * 0.47, -105);
    const foot = p.at(ankle);
    foot.oval(0, 0, 12, 24, dark);
    foot.line('M-7 -10L7 -10 M-8 -4L8 -4 M-8 3L8 3');
    const q = p.bone(hip, ankle, 132);
    q.path('M-20 -6Q-25 29 -13 66Q-19 92 -8 132L8 132Q20 89 13 66Q25 29 20 -6Z', gear);
    q.line('M-6 72Q-11 92 -4 111 M-12 53L12 53');
    const base = [sign * (diamond ? 15 : jack || tap ? 68 : 159), 68];
    const s = off(center, sign * 49, 0);
    const amount = tap ? Math.max(0, sign * wave(t)) ** 2 : 0;
    const w = mix(base, [-sign * 43, 1], amount);
    const e =
      jack || tap
        ? off(mix(s, w, 0.5), sign * (6 + 44 * amount), -42 * amount)
        : diamond
          ? [sign * (55 + 24 * t), 17 - 31 * t]
          : joint(s, w, 80, 76, -sign);
    fixed(p, base);
    if (diamond) {
      arm(p, s, e, w, f);
      const palm = p.at(w, [0, 1], [sign, 0]);
      palm.path('M-6 -6L6 -5Q13 10 8 20L-12 28Q-17 27 -14 23L-5 13L-14 9Q-17 4 -11 4Z');
      palm.line('M-4 18L-10 24');
    } else if (!tap) upper(p, f, s, [e, w, 'palm']);
    else taps.push({ s, e, w });
  }
  const q = p.at(center);
  q.path('M-39 -118Q-32 -73 -53 -21Q-65 13 -25 18Q0 25 25 18Q65 13 53 -21Q32 -73 39 -118Z');
  q.path('M-40 -124L-36 -86Q0 -78 36 -86L40 -124Q0 -142 -40 -124Z', gear);
  q.line('M-39 -11Q-20 -18 -15 -37 M39 -11Q20 -18 15 -37 M0 -42L0 -73');
  if (f) q.path('M-28 6L-18 4L-11 -22L11 -22L18 4L28 6L19 -30L42 -46L39 -57L-39 -57L-42 -46L-19 -30Z', dark);
  for (const { s, e, w } of taps) upper(p, f, s, [e, w]);
  const scale = 1 - 0.25 * (y / 90);
  q.oval(0, 29, 24 * scale, 29 * scale, dark);
  q.line('M-15 27Q-7 13 5 16');
  if (f) q.oval(0, 5, 11, 10, dark);
}
function pike(p, f, t, id) {
  const high = id.startsWith('feet-'),
    hindu = id.startsWith('hindu');
  const a = [-250, high ? -140 : -43],
    w = [0, -8];
  let h = [-122 + 30 * t, high ? -281 + 24 * t : -220 + 22 * t],
    s = off(h, 93 - 26 * t, 82 + 30 * t);
  if (hindu) {
    h = keys(t, [
      [-126, -219],
      [-131, -147],
      [-126, -90],
      [-109, -52],
      [-87, -45],
    ]);
    s = keys(t, [
      [-34, -139],
      [-28, -80],
      [-8, -59],
      [14, -99],
      [3, -143],
    ]);
  }
  if (high) seat(p, -296, -96, 107, 96);
  fixed(p, a, w);
  profile(p, f, {
    h,
    s,
    hand: reach(s, w, 1, 'palm'),
    nearside: [mix(h, a, 0.5), a, 72],
    look: hindu ? 115 - 118 * t : 127,
  });
}
function vertical(p, f, t, id) {
  const walk = id === 'wall-walk',
    wall = walk || id.startsWith('wall');
  const w = walk ? [363 - 283 * t, -8] : [73, -8];
  if (!wall) {
    for (const z of [-5, 9]) {
      pad(p, [55 + z, z], [110 + z, z], 9);
      for (const x of [61 + z, 104 + z]) rod(p, [x, z], [x, 34], 7);
    }
  }
  if (wall) rod(p, [-3, 0], [-3, -521], 6);
  let s = [75, -146 + 63 * t],
    h = off(s, -21, -124),
    a = off(h, -40, -213);
  if (walk) {
    s = off(w, 7, -137);
    a = [38, -50 - 435 * t];
    s = [38 + Math.sqrt(347 ** 2 - (a[1] + 145) ** 2), -145];
    w[0] = s[0] - 7;
    h = mix(s, a, 125 / 347);
  }
  const hand = reach(s, w, 1, 'palm');
  fixed(p, walk ? [0, 0] : w);
  profile(p, f, {
    h,
    s,
    hand,
    nearside: [mix(h, a, 0.5), a, wall ? 163 : 180],
    look: 164,
    farLeg: shift([mix(h, a, 0.5), a, wall ? 163 : 180], wall ? 1 : 18, -8),
  });
}
function wallPush(p, f, t) {
  const a = [0, 220],
    s = polar(a, 346, -75 + 12 * t),
    h = mix(a, s, 0.64),
    w = [225, -90];
  stand(p, 239, -214, 238);
  fixed(p, a, w);
  profile(p, f, { h, s, nearside: [mix(h, a, 0.5), a, 0], hand: reach(s, w, 1), look: 4 });
}
function plankPull(p, f, t, id) {
  const door = id === 'doorway-row',
    a = [0, 0],
    w = door ? [28, -320] : [-292, -256];
  const s = polar(a, 342, door ? -109 + 9 * t : -160 + 15 * t),
    h = mix(a, s, 0.64);
  if (door) stand(p, 39, -405, 17);
  else stand(p, w[0], w[1], 20);
  fixed(p, a, w);
  profile(p, f, {
    h,
    s,
    nearside: [mix(h, a, 0.5), a, door ? 0 : -53],
    hand: reach(s, w, door ? 1 : -1),
    look: angle(h, s) + 90,
  });
}

// Rear view from above. Keep both shins pointing along the mat so the
// knee clearly travels to the side, even at maximum hip abduction.
function hydrant(p, f, t, band) {
  p.line('M-110 -77L110 -77L128 192L-128 192Z');
  const left = [-26, 0],
    right = [26, 0],
    support = [-28, 71];
  for (const d of [-1, 1]) {
    const q = p.at([0, 0], [0, 1], [d, 0]);
    arm(q, [45, -94], [59, -55], [68, -17], f);
    q.path('M60 -12L54 -33L61 -30Q68 -56 74 -39L77 -16Z');
  }
  p.oval(0, -126, 24, 27, dark);
  if (f) p.oval(0, -113, 14, 13, dark);
  p.path('M-45 -91Q-29 -110 0 -111Q29 -110 45 -91Q49 -74 33 -39L42 4L-42 4L-33 -39Q-49 -74 -45 -91Z');
  p.line('M-30 -87Q-27 -74 -11 -72 M30 -87Q27 -74 11 -72 M0 -85L0 -36');
  if (f)
    p.path(
      'M-32 -99L-22 -104L-11 -82L11 -82L22 -104L32 -99L24 -77L40 -67L37 -55L-37 -55L-40 -67L-24 -77Z',
      dark,
    );
  p.path('M-36 -28Q0 -21 36 -28Q67 25 0 21Q-67 25 -36 -28Z', gear);
  const knee = [28 + 95 * dir(72 * t)[1], 71 * dir(72 * t)[0]];
  limb(p, f, left, [support, off(support, -4, 83), 82]);
  limb(p, f, right, [knee, off(knee, 4, 83), 98]);
  if (band) loopBand(p, mix(left, support, 0.68), mix(right, knee, 0.68), 12);
  fixed(p, left, right, support);
}

function lungeTwist(p, f, t) {
  // Step the foot outside the hand before opening the chest.
  const h = [0, -113],
    s = [109, -145];
  function side(d) {
    const phase = (t + (d < 0 ? 0.5 : 0)) % 1;
    const lunge = smooth(phase * 8) * smooth((0.5 - phase) * 8);
    const lift = Math.sin(lunge * Math.PI);
    const a = [-203 + 349 * lunge, -43 + 26 * lunge - 35 * lift];
    const knee = joint(h, a, 111, 111, -1);
    // The stepping leg passes to the outside of the trunk.
    const k = mix(knee, [106, -116], lunge);
    const open = smooth((phase - 0.115) / 0.125) * smooth((0.385 - phase) / 0.125);
    // Project the arm as the chest opens. The opposite hand stays planted.
    const wrist = off(s, 3 + 45 * Math.sin(Math.PI * open) - 41 * open, 136 - 296 * open);
    const e = mix(off(s, 0, -32 * open), wrist, 0.5);
    return { leg: [k, a, 71 * (1 - lunge)], hand: [e, wrist, 'palm'] };
  }
  const near = side(1),
    far = side(-1);
  fixed(p, h, s);
  profile(p, f, {
    h,
    s,
    nearside: near.leg,
    farLeg: shift(far.leg, -10, -3),
    hand: near.hand,
    farHand: shift(far.hand, -13, -2),
    look: 55 - 28 * wave(t) ** 4,
  });
}

function quad(p, f, t, id) {
  const dog = id === 'bird-dog',
    kick = id.includes('donkey');
  const band = id.startsWith('band'),
    cat = id === 'cat-cow-stretch';
  if (id.includes('hydrant')) return hydrant(p, f, t, band);
  const h = [0, -121],
    s = [123, -143],
    w = [130, -8],
    k = [0, -14],
    a = [-106, -24];
  const leg = [k, a, 153],
    hold = reach(s, w, 1, 'palm');
  let near = leg,
    far = shift(leg, -13, -5),
    hand = hold,
    farHand = shift(hold, 14, -5);
  if (dog) {
    function moving(d) {
      const u = Math.max(0, d * wave(t)) ** 2;
      const k = polar(h, 108, 91 + 91 * u),
        a = polar(k, 104, 183 - 2 * u);
      const e = polar(s, 71, 87 - 94 * u);
      return { leg: [k, a, 149 - 66 * u], hand: [e, polar(e, 64, 89 - 91 * u), 'palm'] };
    }
    // The opposite hand and knee remain planted.
    const left = moving(1),
      right = moving(-1);
    near = left.leg;
    far = shift(right.leg, -13, -5);
    hand = right.hand;
    farHand = shift(left.hand, 14, -5);
  } else if (kick) {
    const knee = polar(h, 108, 91 + 91 * t);
    near = [knee, polar(knee, 104, 185 + 81 * t), 147 - 150 * t];
  } else if (!cat) {
    s[1] = -132 - 16 * t;
    hand = [mix(s, w, 0.5), w, 'palm'];
    farHand = shift(hand, 14, -5);
  }
  if (cat) {
    s[1] = -142 + 7 * t;
    const b = -31 + 58 * t;
    limb(p, f, h, far);
    upper(p, f, s, farHand);
    head(p, s, 124 - 89 * t, f);
    const q = p.at(h);
    q.path(
      'M-9 -26Q52 ' + (b * 2 - 55) + ' 126 -45Q145 -17 120 12Q58 ' + (b * 2 + 20) + ' 3 24Q-33 24 -9 -26Z',
    );
    q.line('M18 -19Q65 ' + (b * 2 - 37) + ' 102 -31');
    q.path('M8 -34L23 -34L31 21L14 24Z', gear);
    limb(p, f, h, near);
    upper(p, f, s, [mix(s, w, 0.5), w, 'palm']);
  } else profile(p, f, { h, s, nearside: near, farLeg: far, hand, farHand, look: 64 });
  if (band) loopBand(p, mix(h, far[0], 0.76), mix(h, near[0], 0.76), 12);
  fixed(p, h);
}
function burpee(p, f, t, id) {
  const full = id === 'burpee',
    half = id === 'half-burpee';
  // Each key gives hip, shoulder, ankle and wrist, in that order.
  const crouch = [-67, -129, 51, -121, -18, -17, 61, -8];
  const kick = [-80, -138, 42, -144, -183, -84, 61, -8];
  const plank = [-87, -109, 32, -144, -294, -43, 61, -8];
  const stand = [0, -239, 0, -364, 0, -17, 32, -229];
  const squat = [-60, -145, 23, -239, 0, -17, 135, -163];
  const ready = [-61, -136, 27, -224, 0, -17, 102, -194];
  const poses = full
    ? [
        stand,
        squat,
        crouch,
        kick,
        plank,
        kick,
        crouch,
        squat,
        [-35, -199, 14, -314, 0, -17, 148, -333],
        [0, -262, 0, -386, 0, -43, 70, -506],
        [0, -282, 0, -406, 0, -60, -13, -544],
        [0, -250, 0, -374, 0, -31, 88, -482],
        [-31, -205, 4, -322, 0, -17, 139, -345],
        [-18, -226, 3, -347, 0, -17, 103, -265],
        stand,
      ]
    : half
      ? [plank, kick, crouch, ready]
      : [crouch, kick, plank];
  const [x, y, c, d, i, j, u, r] = keys(t, poses);
  const h = [x, y + (id === 'sprawl' ? 48 * t : 0)],
    s = [c, d],
    a = [i, j],
    w = [u, r];
  const back = smooth((-i - 18) / 140);
  const jump = full ? smooth((t * 14 - 8) / 1.5) * smooth((12 - t * 14) / 1.5) : 0;
  const knee = joint(h, a, 112, 111, -1);
  knee[1] = Math.min(knee[1], -17);
  const hand = reach(s, w, 1, 'palm');
  if (!full && !half) fixed(p, w);
  profile(p, f, {
    h,
    s,
    hand,
    nearside: [knee, a, 69 * back + 28 * jump],
    look: 68 * smooth((d + 310) / 170),
  });
}
function inchworm(p, f, t) {
  const out = t < 0.5,
    progress = out ? 2 * t : 2 - 2 * t;
  const [x, y, u, v, c, d] = keys(progress, [
    [0, -238, 0, -363, 24, -225],
    [-17, -235, 55, -333, 83, -201],
    [-31, -224, 64, -143, 84, -8],
    [24, -218, 103, -121, 130, -8],
    [92, -208, 173, -120, 210, -8],
    [172, -153, 283, -134, 290, -8],
    [209, -105, 330, -144, 330, -8],
  ]);
  // On the return the view tracks the feet as they walk to the planted hands.
  const h = [x, y],
    s = [u, v],
    w = [c, d];
  const [cx, sy] = dir(68 * smooth((progress - 0.34) / 0.66));
  const a = [34 * (1 - cx) + 17 * sy, -17 * cx - 38 * sy];
  const steps = smooth((progress - 0.34) / 0.66);
  const stride = wave(steps * 2) * 17;
  function side(sign) {
    const lift = 10 * Math.max(0, sign * wave(steps * 2 + 0.25)) * Math.sin(steps * Math.PI);
    const ankle = off(a, out ? 0 : sign * stride, out ? 0 : -lift);
    const wrist = off(w, out ? sign * stride : 0, out ? -lift : 0);
    return {
      leg: [mix(h, ankle, 0.5), ankle, 68 * smooth((progress - 0.34) / 0.66)],
      hand: reach(s, wrist, 1, 'palm'),
    };
  }
  const near = side(1),
    far = side(-1);
  profile(p, f, {
    h,
    s,
    nearside: near.leg,
    farLeg: shift(far.leg, -11, -4),
    hand: near.hand,
    farHand: shift(far.hand, 10, -4),
    look: 67 * smooth(progress * 2.8),
  });
}
function crawl(p, f, t, id) {
  const crab = id === 'crab-walk',
    climb = id === 'mountain-climber';
  const h = [0, crab ? -81 : -129],
    s = off(h, crab ? -104 : 121, crab ? -68 : -10);
  function leg(side) {
    const stride = side * wave(t),
      up = Math.max(0, side * wave(t + 0.25));
    const drive = Math.max(0, stride) ** 2;
    const a = climb
      ? [-202 + 172 * drive, -43 - 42 * drive]
      : [crab ? 166 - 32 * stride : -109 + 21 * stride, (crab ? -17 : -42) - 16 * up];
    return bent(h, a, crab ? 0 : 71, 110, -1);
  }
  function hand(side) {
    const stride = climb ? 0 : (crab ? side : -side) * wave(t),
      up = climb ? 0 : Math.max(0, -side * wave(t + 0.25));
    return reach(s, [s[0] + (crab ? -32 : 14) + 33 * stride, -8 - 16 * up], crab ? -1 : 1, 'palm');
  }
  fixed(p, h);
  profile(p, f, {
    h,
    s,
    nearside: leg(1),
    farLeg: shift(leg(-1), -9, -4),
    hand: hand(1),
    farHand: shift(hand(-1), 10, -4),
    look: crab ? -21 : 56,
  });
}
export function floor(book) {
  register(
    book,
    'push-up decline-push-up incline-push-up knee-push-up weighted-push-up scapular-push-up',
    push,
  );
  register(book, 'explosive-push-up', push, 7, 1500);
  register(book, 'plank-jack', pushFront, 7, 1500);
  register(book, 'plank-shoulder-tap push-up-shoulder-tap', pushFront, 16, 3100, true);
  register(book, 'archer-push-up typewriter-push-up', pushFront, 16, 4400, true);
  register(book, 'diamond-push-up wide-push-up', pushFront);
  register(book, 'pike-push-up feet-elevated-pike-push-up hindu-push-up', pike);
  register(book, 'handstand-push-up wall-handstand-push-up wall-walk', vertical, 9, 3800);
  register(book, 'wall-push-up', wallPush);
  register(book, 'inverted-row doorway-row', plankPull);
  register(
    book,
    'banded-donkey-kick banded-fire-hydrant donkey-kick fire-hydrant cat-cow-stretch quadruped-straight-arm-scapular-retraction-protraction',
    quad,
    9,
  );
  register(book, 'bird-dog', quad, 20, 4900, true);
  register(book, 'worlds-greatest-stretch', lungeTwist, 32, 7600, true);
  register(book, 'squat-thrust half-burpee sprawl', burpee, 17, 3400);
  register(book, 'burpee', burpee, 28, 4900, true);
  register(book, 'inchworm', inchworm, 32, 5900, true);
  register(book, 'crab-walk bear-crawl', crawl, 12, 1800, true);
  register(book, 'mountain-climber', crawl, 24, 2100, true);
}
