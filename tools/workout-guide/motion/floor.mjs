import {
  off,
  mix,
  dir,
  polar,
  angle,
  register,
  fixed,
  clamp,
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
  line,
} from './rig.mjs';

function push(p, f, t, id) {
  const incline = id === 'incline-push-up',
    decline = id === 'decline-push-up',
    knees = id === 'knee-push-up';
  const clap = id === 'explosive-push-up',
    tap = id.includes('tap'),
    scap = id === 'scapular-push-up';
  const depth = scap ? 13 : tap ? 0 : clap ? 99 : 77;
  const u = clap ? 1 - t : t,
    base = incline ? -104 : 0;
  const a = knees ? [-336, -80] : [-324, decline ? -136 : -43];
  const start = knees ? [-220, -12] : a;
  const y = base - 146 + depth * u - (clap ? 21 * smooth((t - 0.72) / 0.28) : 0);
  const s = [start[0] + Math.sqrt((knees ? 240 : 344) ** 2 - (y - start[1]) ** 2), y];
  const h = mix(s, start, knees ? 0.53 : 0.366);
  const w = [
    id === 'diamond-push-up' ? -27 : incline ? -52 : 1,
    base - 8 - (clap ? 26 * smooth((t - 0.72) / 0.28) : 0),
  ];
  if (incline) seat(p, -90, 0 + base, 139, 104);
  if (decline) seat(p, -368, -93, 106, 93);
  fixed(p, start);
  if (!clap && !tap) fixed(p, w);
  let hand = reach(s, w, 1, 'palm'),
    farHand = shift(hand, 14, -3);
  if (tap) {
    const touch = (sign) => {
      const v = Math.max(0, sign * wave(t)) ** 2;
      return [off(s, -49 * v, 70 - 5 * v), mix(w, off(s, 14, 25), v), 'palm'];
    };
    hand = touch(1);
    farHand = shift(touch(-1), 17, -4);
  } else if (scap) hand = [mix(s, w, 0.5), w, 'palm'];
  const near = knees ? [start, a, 132] : [mix(h, a, 0.5), a, 71];
  const far = shift(near, -9, -4);
  profile(p, f, { h, s, hand, farHand, nearside: near, farLeg: far, look: angle(h, s) + 93 });
  if (id.startsWith('weighted')) pad(p, off(s, -33, -43), off(h, 12, -38), 13);
}
function pushFront(p, f, t, id) {
  const jack = id === 'plank-jack',
    wide = id === 'wide-push-up',
    type = id === 'typewriter-push-up';
  const x = wide || jack ? 0 : wave(t) * (type ? 62 : 85),
    y = jack ? 0 : wide ? 90 * t : type ? 87 : 86 * wave(t) ** 2;
  const yBody = y * 0.35;
  const center = [x, yBody];
  for (const sign of [-1, 1]) {
    const ankle = [sign * (jack ? 18 + 102 * t : 36), jack ? -265 + 33 * t * t : -221],
      hip = off(center, sign * 25 - x * 0.47, -105);
    const foot = p.at(ankle);
    foot.oval(0, 0, 12, 24, dark);
    foot.line('M-7 -10L7 -10 M-8 -4L8 -4 M-8 3L8 3');
    const q = p.bone(hip, ankle, 132);
    q.path('M-20 -6Q-25 29 -13 66Q-19 92 -8 132L8 132Q20 89 13 66Q25 29 20 -6Z', gear);
    q.line('M-6 72Q-11 92 -4 111 M-12 53L12 53');
    const w = [sign * (jack ? 68 : 170), 68],
      s = off(center, sign * 49, 0);
    const e = jack ? off(mix(s, w, 0.5), sign * 7, 0) : joint(s, w, 80, 76, -sign);
    fixed(p, w);
    upper(p, f, s, [e, w, 'palm']);
  }
  const q = p.at(center);
  q.path('M-39 -118Q-32 -73 -53 -21Q-65 13 -25 18Q0 25 25 18Q65 13 53 -21Q32 -73 39 -118Z');
  q.path('M-40 -124L-36 -86Q0 -78 36 -86L40 -124Q0 -142 -40 -124Z', gear);
  q.line('M-39 -11Q-20 -18 -15 -37 M39 -11Q20 -18 15 -37 M0 -42L0 -73');
  if (f) q.path('M-28 6L-18 4L-11 -22L11 -22L18 4L28 6L19 -30L42 -46L39 -57L-39 -57L-42 -46L-19 -30Z', dark);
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
  const s = polar(a, 342, door ? -116 + 16 * t : -164 + 21 * t),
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

function quad(p, f, t, id) {
  const dog = id === 'bird-dog',
    kick = id.includes('donkey'),
    hydrant = id.includes('hydrant');
  const band = id.startsWith('band'),
    cat = id === 'cat-cow-stretch',
    stretch = id.startsWith('worlds');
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
  if (kick || dog) {
    const knee = polar(h, 108, 91 + 91 * t),
      foot = polar(knee, 104, 185 + (dog ? -4 : 81) * t);
    near = [knee, foot, 147 - (dog ? 71 : 150) * t];
  } else if (hydrant) {
    const knee = [-66 * t, -14 - 92 * t];
    near = [knee, off(knee, -104, 7), 141 - 51 * t];
  } else if (stretch) {
    near = [[118, -114], [126, -17], 0];
    far = [[-99, -80], [-209, -43], 71];
    const wrist = polar(s, 134, 82 - 175 * t);
    hand = [mix(s, wrist, 0.5), wrist, 'palm'];
  } else if (!cat) {
    s[1] = -132 - 16 * t;
    hand = [mix(s, w, 0.5), w, 'palm'];
    farHand = shift(hand, 14, -5);
  }
  if (dog) {
    const e = polar(s, 71, 87 - 94 * t);
    farHand = [e, polar(e, 69, 89 - 91 * t), 'palm'];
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
  const v = full ? t : half ? 0.71 - 0.28 * t : 0.43 + 0.28 * t;
  // Transition through the crouch before transferring support to the hands.
  const poses = [
    [0, -240, 0, -365, 0, -17, -16, -504],
    [0, -239, 0, -364, 0, -17, 128, -394],
    [-60, -145, 23, -239, 0, -17, 140, -163],
    [-67, -129, 51, -121, -18, -17, 61, -8],
    [-80, -129, 42, -144, -183, -78, 61, -8],
    [-87, -109, 32, -144, -294, -43, 61, -8],
    [-87, -103, 32, -137, -294, -43, 61, -8],
    [-78, -60, 46, -69, -294, -43, 61, -8],
  ];
  const [x, y, c, d, i, j, u, r] = keys(v, poses);
  const h = [x, y],
    s = [c, d],
    a = [i, j],
    w = [u, r];
  if (id === 'sprawl') h[1] += 48 * t;
  if (!full) w[1] = -8;
  const jump = full ? 39 * clamp(1 - 7 * t) : 0;
  for (const point of [h, s, a, w]) point[1] -= jump;
  const knee = joint(h, a, 112, 110, -1);
  const hand = reach(s, w, 1, 'palm');
  if (!full) fixed(p, w);
  profile(p, f, {
    h,
    s,
    hand,
    nearside: [knee, a, 69 * smooth((v - 0.44) * 5)],
    look: 69 * smooth((v - 0.19) * 5),
  });
}
function inchworm(p, f, t) {
  const [x, y, u, v, c, d] = keys(t, [
    [0, -238, 0, -363, 24, -225],
    [-31, -227, 71, -154, 86, -23],
    [24, -218, 103, -121, 130, -8],
    [92, -208, 173, -120, 210, -8],
    [172, -153, 283, -134, 290, -8],
    [209, -105, 330, -144, 330, -8],
  ]);
  const h = [x, y],
    s = [u, v],
    a = [34 * (1 - dir(68 * t)[0]) + 17 * dir(68 * t)[1], -17 * dir(68 * t)[0] - 38 * dir(68 * t)[1]],
    w = [c, d];

  profile(p, f, {
    h,
    s,
    nearside: [mix(h, a, 0.5), a, 68 * t],
    hand: reach(s, w, 1, 'palm'),
    look: 67 * smooth(t * 4),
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
    const a = climb
      ? [-202 + 144 * (1 + stride) * 0.5, -43 - 22 * (1 + stride) * 0.5]
      : [crab ? 166 - 32 * stride : -109 + 27 * stride, (crab ? -17 : -42) - 16 * up];
    return bent(h, a, crab ? 0 : 71, 110, -1);
  }
  function hand(side) {
    const stride = climb ? 0 : side * wave(t),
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
    'push-up decline-push-up incline-push-up diamond-push-up knee-push-up weighted-push-up scapular-push-up',
    push,
  );
  register(book, 'explosive-push-up', push, 7, 1500);
  register(book, 'plank-jack', pushFront, 7, 1500);
  register(book, 'plank-shoulder-tap push-up-shoulder-tap', push, 12, 3100, true);
  register(book, 'archer-push-up typewriter-push-up', pushFront, 16, 4400, true);
  register(book, 'wide-push-up', pushFront);
  register(book, 'pike-push-up feet-elevated-pike-push-up hindu-push-up', pike);
  register(book, 'handstand-push-up wall-handstand-push-up wall-walk', vertical, 9, 3800);
  register(book, 'wall-push-up', wallPush);
  register(book, 'inverted-row doorway-row', plankPull);
  register(
    book,
    'bird-dog banded-donkey-kick banded-fire-hydrant donkey-kick fire-hydrant cat-cow-stretch quadruped-straight-arm-scapular-retraction-protraction worlds-greatest-stretch',
    quad,
    9,
  );
  register(book, 'squat-thrust half-burpee sprawl', burpee, 13, 2600);
  register(book, 'burpee', burpee, 29, 4900);
  register(book, 'inchworm', inchworm, 21, 5500);
  register(book, 'crab-walk bear-crawl mountain-climber', crawl, 12, 1800, true);
}
