import { deflateSync, inflateSync } from 'node:zlib';
import { Pen } from './drawing.mjs';

const number = /-?[\d.]+/g;
const tenth = (v) => Math.round(10 * Number(v));
function coords(pen) {
  return pen.layers.flatMap((l) => l.d.match(number).map(tenth));
}
function topology(pen) {
  return pen.layers
    .map(({ d, fill, width, color }) => [d.replace(number, '#'), fill, width, color].join(':'))
    .join('|');
}
export function decode(svg, count) {
  const base = svg.replace(/ data-deltas="[^"]+"/, '');
  const data = inflateSync(Buffer.from(svg.match(/ data-deltas="([^"]+)"/)[1], 'base64'));
  let at = 0;
  const docs = [base];
  while (docs.length < count)
    docs.push(
      docs.at(-1).replace(/ d="[^"]+"/g, (d) =>
        d.replace(number, (x) => {
          const n = tenth(x) + data.readInt16BE(at);
          at += 2;
          return String(n / 10);
        }),
      ),
    );
  if (at !== data.length) throw Error('Unexpected trailing data');
  return docs;
}

export function compile(spec) {
  const { id, draw, n, loop, original } = spec;
  const bounds = [Infinity, Infinity, -Infinity, -Infinity];
  const pair = [false, true].map((f) =>
    Array.from({ length: n }, (_, i) => {
      const p = new Pen();
      p.fixed = [];
      draw(p, f, i / (loop ? n : n - 1));
      const xy = coords(p);
      for (let j = 0; j < xy.length; j++) {
        const axis = j % 2;
        bounds[axis] = Math.min(bounds[axis], xy[j] / 10);
        bounds[axis + 2] = Math.max(bounds[axis + 2], xy[j] / 10);
      }
      return p;
    }),
  );
  // Fit the union of the control points. Bezier interpolation stays inside this
  // box. A fixed floor, pivot or anchor must never follow a moving silhouette.
  const [l, t, r, b] = bounds,
    scale = original ? 1 : Math.min(1.25, 462 / Math.max(r - l, b - t));
  return pair.map((poses) => {
    let signature;
    for (const pen of poses) {
      if (!original)
        for (const layer of pen.layers) {
          let index = 0;
          layer.d = layer.d.replace(number, (x) =>
            String(Math.round(10 * (256 + (x - (index++ % 2 ? t + b : l + r) / 2) * scale)) / 10),
          );
        }
      signature ??= topology(pen);
      if (topology(pen) !== signature || /NaN|Infinity/.test(pen.svg()))
        throw Error('Incompatible pose ' + id);
      if (JSON.stringify(pen.fixed) !== JSON.stringify(poses[0].fixed)) throw Error('Moving anchor ' + id);
    }
    for (const pen of poses) {
      if (coords(pen).some((x) => x < 0 || x > 5120)) throw Error('Coordinate outside Android bounds ' + id);
    }
    let prev = coords(poses[0]);
    const changes = Buffer.alloc(2 * prev.length * (n - 1));
    let at = 0;
    for (const pen of poses.slice(1)) {
      const next = coords(pen);
      if (next.every((x, i) => x === prev[i])) throw Error('Duplicate pose ' + id);
      for (let i = 0; i < next.length; i++) {
        changes.writeInt16BE(next[i] - prev[i], at);
        at += 2;
      }
      prev = next;
    }
    const data = deflateSync(changes, { level: 9 }).toString('base64');
    const svg = poses[0].svg().replace('<svg ', '<svg data-deltas="' + data + '" ');
    const frames = decode(svg, n);
    if (frames.some((frame, i) => frame !== poses[i].svg())) throw Error('Lossy motion ' + id);
    if (loop && frames[0] === frames.at(-1)) throw Error('Repeated loop seam ' + id);
    return { svg, frames, anchors: poses[0].fixed.length };
  });
}
