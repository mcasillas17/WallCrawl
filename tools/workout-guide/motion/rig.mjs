// Exercises share anatomy, not a moving crop. Coordinates are in the athlete's
// local plane, with positive y down. The compiler fits the whole rep at once.
import { add, sub, mul, perp, unit, dir, polar, joint, mix, gear, dark, ink, white } from './drawing.mjs';
import { arm, leg, shoe, head, torso, fist, dumbbell } from './profile.mjs';
export {
  add,
  sub,
  mul,
  perp,
  unit,
  dir,
  polar,
  joint,
  mix,
  gear,
  dark,
  ink,
  white,
  arm,
  leg,
  shoe,
  head,
  torso,
  fist,
  dumbbell,
};
export const off = (p, x, y) => [p[0] + x, p[1] + y];
export const lerp = (a, b, t) => a + (b - a) * t;
export const rad = (t) => t * 2 * Math.PI;
export const wave = (t) => Math.sin(rad(t));
export const rise = (t) => (1 - Math.cos(rad(t))) / 2;
export const clamp = (t) => Math.max(0, Math.min(1, t));
export const smooth = (t) => clamp(t) ** 2 * (3 - 2 * clamp(t));
export const angle = (a, b) => (Math.atan2(b[1] - a[1], b[0] - a[0]) * 180) / Math.PI;
export function keys(t, points) {
  const u = clamp(t) * (points.length - 1),
    i = Math.min(points.length - 2, Math.floor(u));
  // Monotone cubic interpolation eases through authored direction changes
  // without overshooting a planted hand, locked knee or floor contact.
  const v = u - i;
  const tangent = (a, b) => (a * b > 0 ? (2 * a * b) / (a + b) : 0);
  return points[i].map((x, j) => {
    const y = points[i + 1][j];
    const m = tangent(x - (points[i - 1]?.[j] ?? x), y - x);
    const n = tangent(y - x, (points[i + 2]?.[j] ?? y) - y);
    return lerp(x, y, smooth(v)) + v * (1 - v) * ((1 - v) * m - v * n);
  });
}
export function line(p, a, b, width = 2.5, color = white) {
  p.line('M' + a + 'L' + b, width, color);
}
export function rod(p, a, b, width = 10) {
  line(p, a, b, width + 3);
  line(p, a, b, width, dark);
}
export function box(p, x, y, w, h, fill = gear) {
  p.path('M' + [x, y] + 'L' + [x + w, y] + 'L' + [x + w, y + h] + 'L' + [x, y + h] + 'Z', fill);
}
export function pad(p, a, b, w = 18) {
  rod(p, a, b, w);
  line(p, off(a, 0, -2), off(b, 0, -2), 1.25);
}
export function seat(p, x, y, w, height, back = 0) {
  for (const i of [x + 10, x + w - 10]) {
    rod(p, [i, y + 9], [i, y + height], 9);
    rod(p, [i - 13, y + height], [i + 13, y + height], 7);
  }
  if (back) pad(p, [x, y - 5], [x - 15, y - back]);
  box(p, x, y, w, 14, dark);
  line(p, [x + 3, y + 5], [x + w - 3, y + 5], 1.5);
}
export function stand(p, x, top, bottom) {
  rod(p, [x, top], [x, bottom], 12);
  rod(p, [x - 25, bottom], [x + 25, bottom], 9);
  for (let i = top + 17; i < bottom - 10; i += 26) p.oval(x, i, 1.6, 1.6, dark, 1);
}
export function anchor(p, origin, hand, elastic = false) {
  rod(p, origin, hand, elastic ? 5 : 1.8);
  p.oval(...origin, elastic ? 6 : 11, elastic ? 6 : 11, gear);
  if (!elastic) p.oval(...origin, 4, 4, dark, 2);
}
export function plate(p, center, r = 36) {
  const q = p.at(center);
  q.oval(6, -2, r, r, gear);
  q.oval(0, 0, r, r, dark);
  q.oval(0, 0, r - 5, r - 5, gear, 1.6);
  q.oval(0, 0, r * 0.34, r * 0.34, dark, 2);
  q.oval(0, 0, 5, 5, gear, 2);
}
export function bell(p, w) {
  const q = p.at(w);
  q.path('M-6 1Q-23 -3 -17 17L-12 23L12 23L17 17Q23 -3 6 1Z', dark);
  q.oval(0, 33, 22, 21);
  q.line('M-13 29Q-11 22 -4 21');
}
export function grip(p, w, kind) {
  if (kind === 'palm') {
    const q = p.at(w);
    q.path('M-7 -6L7 -6L16 0L29 3Q34 8 25 8L-6 8Q-11 5 -7 -6Z');
    q.line('M13 4L26 6');
    return;
  }
  if (kind === 'kb') bell(p, w);
  fist(p, w);
  if (kind === 'db') dumbbell(p, w, 0.92);
  if (kind === 'hammer') {
    rod(p, off(w, -17, 0), off(w, 17, 0), 6);
    for (const x of [-19, 13]) box(p, w[0] + x, w[1] - 14, 7, 28);
    fist(p, w);
  }
  if (kind === 'bar') plate(p, w, 33);
  if (kind === 'plate') plate(p, w, 24);
}
export function bar(p, a, b, weights = true) {
  const d = mul(unit(sub(b, a)), 30);
  rod(p, sub(a, d), add(b, d), 7);
  if (weights)
    for (const [w, sign] of [
      [a, -1],
      [b, 1],
    ]) {
      const q = p.at(add(w, mul(d, 0.65 * sign)), perp(unit(d)), mul(unit(d), sign));
      box(q, -4, -30, 10, 60);
      box(q, 6, -24, 8, 48, dark);
      box(q, 14, -10, 6, 20);
    }
}
// [knee, ankle, shoe angle] and [elbow, hand, implement].
export const bent = (h, a, rotation = 0, length = 111, bend = -1) => [
  joint(h, a, length, length, bend),
  a,
  rotation,
];
export const reach = (s, w, bend = 1, kind = null) => [joint(s, w, 71, 69, bend), w, kind];
export const extend = (s, a, b = a, kind = null) => {
  const e = polar(s, 71, a);
  return [e, polar(e, 69, b), kind];
};
export function shift([a, b, k], x = 13, y = -5) {
  return [off(a, x, y), off(b, x, y), k];
}
export function limb(p, f, h, [k, a, rot = 0]) {
  leg(p, h, k, a, f);
  shoe(p, a, rot);
}
export function upper(p, f, s, [e, w, kind]) {
  arm(p, s, e, w, f);
  grip(p, w, kind);
}
export function profile(p, f, { h, s, nearside, farLeg, hand, farHand, look, neck = s, between }) {
  const near = nearside;
  if (near) limb(p, f, h, farLeg ?? shift(near, -14, -4));
  if (hand) upper(p, f, off(s, 6, -4), farHand ?? shift(hand, 12, -6));
  head(p, neck, look ?? angle(h, s) + 90, f);
  torso(p, h, s, f);
  if (near) limb(p, f, h, near);
  if (between) between();
  if (hand) upper(p, f, s, hand);
}
export function loopBand(p, a, b, thickness = 7) {
  rod(p, a, b, thickness);
  line(p, a, b, 1.2);
}
export function cableTower(p, x, y, bottom = 235) {
  stand(p, x, Math.min(-188, y), bottom);
  box(p, x - 14, bottom - 94, 28, 87);
  for (let i = 15; i < 87; i += 15) line(p, [x - 14, bottom - i], [x + 14, bottom - i], 1.5);
}
export function register(book, ids, draw, n = 7, ms = 3200, loop = false) {
  for (const id of ids.trim().split(/\s+/)) {
    if (book.has(id)) throw Error('Duplicate exercise ' + id);
    book.set(id, { id, n, ms, loop, draw: (p, f, t) => draw(p, f, t, id) });
  }
}

// Declare a stationary scene contact in world coordinates for the offline audit.
export function fixed(p, ...points) {
  for (const point of points) p.fixed.push(p.project(...point));
}
