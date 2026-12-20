import { add, mul, dir, polar, mix, joint, gear, dark } from './drawing.mjs';
import { leg, shoe, torso, head, arm, fist, dumbbell } from './profile.mjs';

export function rollout(p, female, t) {
  p = p.at([37, -2], [0, 0.89]);
  const knee = [146, 355],
    ankle = [44, 327];
  const hip = polar(knee, 104, -94 + 63 * t),
    shoulder = polar(hip, 127, -24 + 3 * t);
  const y = 339,
    wheel = [shoulder[0] + Math.sqrt(147 ** 2 - (shoulder[1] - y) ** 2), y];
  const grip = add(wheel, [-18, -3]);
  const elbow = add(mix(shoulder, grip, 0.52), [-4, 2]);
  const far = (x) => add(x, [-13, -11]);
  shoe(p, far(ankle), 124, 0.91);
  leg(p, far(hip), far(knee), far(ankle), female);
  arm(p, far(shoulder), far(elbow), far(grip), female);
  fist(p, far(wheel));
  leg(p, hip, knee, ankle, female);
  shoe(p, ankle, 124, 0.91);
  head(p, shoulder, 69 + 10 * t, female);
  torso(p, hip, shoulder, female);
  const q = p.at(wheel);
  q.oval(4, -3, 28, 29, gear);
  q.oval(-2, 0, 28, 29, dark);
  q.oval(-2, 0, 20, 21, gear, 2);
  // Draw spokes in world space, with the hub centered on the rolling axle.
  for (let i = 0; i < 3; i++) {
    const v = dir(i * 120 + ((wheel[0] - 298) * 180) / (Math.PI * 29));
    q.line(`M-2 0L${-2 + v[0] * 20} ${v[1] * 20}`, 2.4);
  }
  q.oval(-2, 0, 7, 7, dark);
  q.path('M-3 -5L-20 0L-18 9L-1 4Z', gear);
  arm(p, shoulder, elbow, grip, female);
  fist(p, add(wheel, [-18, 4]));
}

export function hack(p, female, t) {
  const ankle = [350, 388],
    hip = add([218, 210], mul([58, 74], t));
  const shoulder = add(hip, [-75, -96]),
    knee = joint(hip, ankle, 114, 112, -1);
  const far = (x) => add(x, [19, -12]);
  // The rail, support triangle and footplate are fixed. Only the carriage slides.
  p.path('M69 447L82 109L98 109L89 447Z M90 435L175 232L188 243L108 437Z', dark, 2.2);
  p.path('M51 435L412 435L438 447L438 464L51 464Z', gear);
  p.line('M52 446L438 446 M69 453L86 453 M406 453L424 453');
  p.path('M66 115L81 102L348 440L323 441Z', dark);
  p.line('M73 111L332 441', 2);
  p.path('M318 420L414 346L426 359L334 435Z M380 436L410 373L421 367L400 436Z', gear);
  p.line('M345 405L409 357');
  const sled = p.bone(shoulder, hip, 122);
  sled.path('M-56 -14L-38 -14L-38 144L-56 144Z', gear);
  sled.path('M-42 -14Q-42 -23 -32 -23L-25 -23Q-19 -23 -19 -14L-19 131Q-19 141 -27 141L-42 140Z', dark);
  const elbow = add(shoulder, [68, 18]),
    hand = add(shoulder, [39, -23]);
  arm(p, far(shoulder), far(elbow), far(hand), female);
  fist(p, far(hand));
  leg(p, far(hip), far(knee), far(ankle), female);
  shoe(p, far(ankle), -37);
  head(p, shoulder, -17, female);
  torso(p, hip, shoulder, female);
  leg(p, hip, knee, ankle, female);
  shoe(p, ankle, -37);
  sled.path('M-48 -22L13 -22Q25 -22 25 -14L25 -5L-47 -5Z', dark);
  sled.line('M-40 -15L15 -15');
  const lever = add(shoulder, [46, -37]);
  p.line(`M${shoulder}L${lever}`, 11);
  p.line(`M${shoulder}L${lever}`, 6, dark);
  arm(p, shoulder, elbow, hand, female);
  fist(p, hand, 1.08);
  const plate = add(hip, [-76, -10]);
  const q = p.at(plate);
  q.oval(5, -3, 44, 44, gear);
  q.oval(0, 0, 44, 44, dark);
  q.oval(0, 0, 35, 35, gear, 1.7);
  q.oval(0, 0, 13, 13, dark);
  q.oval(0, 0, 6, 6, gear, 2);
}

export function bridge(p, female, t) {
  const shoulder = [114, 302],
    hip = polar(shoulder, 140, 2 - t * 26);
  const ankle = [374, 322],
    knee = joint(hip, ankle, 118, 116, -1);
  const far = (x) => add(x, [17, -11]);
  leg(p, far(hip), far(knee), far(ankle), female);
  shoe(p, far(ankle));
  head(p, shoulder, -90, female);
  torso(p, hip, shoulder, female);
  leg(p, hip, knee, ankle, female);
  shoe(p, ankle);
  arm(p, shoulder, [181, 326], [247, 331], female);
  p.path('M242 324Q252 321 260 326L280 331Q286 336 277 338L256 338L244 337Z');
  p.line('M262 331L278 334');
}

// A full stride. The camera tracks the pelvis horizontally while each supporting
// foot travels backward at the tracking speed. Drawing order stays near/far.
const stance = [
  [102, 450, 0],
  [89, 450, 0],
  [52, 450, 0],
  [0, 450, 0],
  [-45, 447, 6],
  [-82, 439, 20],
  [-104, 429, 41],
  [-111, 425, 57],
  [-112, 423, 67],
];
const swing = [
  stance[8],
  [-121, 411, 70],
  [-97, 391, 60],
  [-51, 390, 44],
  [17, 403, 25],
  [90, 423, 6],
  [132, 449, -8],
  [121, 450, 0],
  stance[0],
];
const heights = [341, 318, 275, 238, 240, 258, 288, 326, 341];
export function lunge(p, female, phase) {
  const i = phase % 8,
    leading = phase < 8;
  const hip = [256, heights[i]],
    shoulder = polar(hip, 126, -87 + (6 * (hip[1] - 235)) / 112);
  const foot = (near, pose) => {
    const [x, y, angle] = pose,
      offset = near ? [0, 0] : [-8, 0];
    const a = add([256 + x, y], offset),
      h = add(hip, offset);
    leg(p, h, joint(h, a, 114, 112, -1), a, female);
    shoe(p, a, angle);
  };
  const hand = (near) => {
    const s = add(shoulder, near ? [-9, 2] : [16, -8]);
    const wrist = add(s, [near ? -8 : 13, 141]);
    arm(p, s, add(s, [-8, 73]), wrist, female);
    fist(p, wrist);
    dumbbell(p, add(wrist, [0, 4]));
  };
  hand(false);
  foot(false, leading ? swing[i] : stance[i]);
  head(p, shoulder, 1, female);
  torso(p, hip, shoulder, female);
  foot(true, leading ? stance[i] : swing[i]);
  hand(true);
}
