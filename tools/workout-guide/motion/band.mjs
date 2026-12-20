import { add, dir, perp, mul, dark, gear, ink } from './drawing.mjs';
import { torso, arm, head, leg, shoe, fist } from './profile.mjs';
import { frontHead, frontTorso, frontLeg } from './front.mjs';

function post(p, x, floor, height) {
  const q = p.at([x, floor]);
  q.path(`M-12 0L-12 ${-height}L12 ${-height}L12 0Z`, gear);
  q.line(`M5 -1L5 ${-height}`);
  q.line('M-26 0L26 0');
}

function band(p, anchor, contact) {
  const q = p.bone(anchor, contact, 100);
  q.path('M-4 0L-6 100L6 100L4 0Z', dark, 2.4);
  q.line('M0 10L0 93', 1.35);
  p.oval(...anchor, 6, 6, gear, 2);
}

// The heel is the pivot in both the seated profile and the enlarged detail.
function ankle(p, t) {
  const angle = -50 - 44 * t;
  const v = dir(angle);
  const q = p.at([0, 0], perp(v), v);
  q.path('M-9 -5Q-7 -14 3 -12L31 -7Q44 -12 49 -6Q55 4 47 12L-2 12Q-13 10 -9 -5Z', dark);
  q.line('M-7 6L42 6Q49 5 51 0 M13 -8L14 -3 M19 -7L20 -2 M25 -6L26 -1');
  post(p, 93, 12, 97);
  band(p, [81, -19], mul(v, 34));
  q.path('M29 -10L39 -11L39 12L29 12Z', gear, 2);
}
export function dorsiflexion(p, female, t) {
  const shoulder = [99, 227],
    hip = [111, 350];
  head(p, shoulder, -3, female);
  torso(p, hip, shoulder, female);
  leg(p, [121, 339], [219, 338], [303, 346], female);
  shoe(p, [303, 346], -71);
  leg(p, hip, [231, 349], [359, 363], female);
  arm(p, shoulder, [68, 301], [44, 369], female);
  p.path('M38 366L49 364L55 369L74 373Q79 378 72 379L40 379Z');
  ankle(p.at([359, 363]), t);
  p.oval(336, 160, 122, 122, ink, 1.5);
  const inset = p.at([277, 215], [0, 1.39]);
  inset.path('M-26 -14Q-7 -14 1 -8L0 6L-26 5');
  ankle(inset, t);
}

// Front view from the foot of the mat. The working foot is the demonstrator's
// right. The fixed post switches sides, the heel and patella do not.
export function turnFoot(p, female, t, inward) {
  const y = 126;
  frontHead(p, y, female);
  frontTorso(p, y, female);
  for (const side of [-1, 1]) {
    const q = p.at([256, 0], [0, 1], [side, 0]);
    q.path('M14 249Q4 279 36 310L72 414L108 409Q113 357 87 316Q69 271 47 247Z', female ? gear : ink);
    q.line('M40 276Q48 299 70 295 M57 322Q71 326 80 320 M81 339Q90 353 86 369');
    if (!female) q.path('M9 244Q-2 262 25 298L74 285Q61 247 45 235L39 253Z', gear);
    arm(q, [female ? 42 : 53, y + 11], [66, 207], [86, 275], female);
    q.path('M79 271L93 270L109 278Q118 283 106 284L83 284Z');
  }
  const heel = [165, 422],
    anchor = inward ? 46 : 279;
  post(p, anchor, 433, 120);
  for (const working of [false, true]) {
    const axis = dir(working ? (inward ? 1 : -1) * t * 29 : 5);
    const q = p.at(working ? heel : [349, 422], perp(axis), axis);
    q.path(
      'M-19 0Q-23 -19 -22 -37C-22 -64 -44 -97 -21 -112Q1 -126 26 -110Q39 -97 25 -68Q17 -50 19 -27L19 1Q0 20 -19 0Z',
      dark,
    );
    q.line(
      'M-13 -6L-14 -29 M14 -6L14 -29 M-13 -26L13 -26 M-12 -17L12 -17 M-13 -8L12 -8 M-18 -95Q-7 -109 17 -99 M-19 -87L18 -89 M-15 -63L15 -64 M-11 -54L11 -55',
    );
    if (working) {
      band(p, [anchor + (inward ? 12 : -12), 350], q.project(0, -78));
      q.path('M-30 -85Q0 -81 31 -85L29 -71Q0 -68 -28 -71Z', gear);
      q.line('M-25 -78Q0 -75 24 -78');
    }
  }
}

export function rotation(p, female, t) {
  const y = 112;
  post(p, 69, 472, 370);
  for (const side of [-1, 1]) frontLeg(p.at([256, 0], [0, 1], [side, 0]), [23, 233], [49, 450], female);
  frontHead(p, y, female);
  frontTorso(p, y, female);
  arm(p, [female ? 214 : 202, 123], [190, 195], [189, 262], female);
  fist(p, [190, 267]);
  const elbow = [310, 198],
    s = female ? 298 : 308;
  const a = p.bone([s, 122], elbow, 76, female ? 0.83 : 1);
  a.path('M-12 -2Q-25 9 -13 37L-11 76Q-2 90 12 76L16 39Q26 -9 3 -11Q-7 -12 -12 -2Z');
  a.line('M-10 10Q-9 25 2 29 M10 32Q14 50 5 56');
  const theta = t * 45;
  const hand = add(elbow, [78 * dir(theta)[1], -27 * dir(theta)[0]]);
  const q = p.bone(elbow, hand, 66);
  q.path('M-12 -3Q-17 25 -8 65L8 65Q18 31 12 -3Q0 -26 -12 -3Z');
  q.line('M-4 15L-5 39 M-8 51L8 51');
  band(p, [80, 186], hand);
  fist(p, hand, 1.35);
}
