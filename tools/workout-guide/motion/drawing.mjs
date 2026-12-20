// Author in a common 512-unit space. Bake the transforms so corresponding control
// points can be interpolated directly on Android, including during the return.
export const add = ([x, y], [u, v]) => [x + u, y + v];
export const sub = ([x, y], [u, v]) => [x - u, y - v];
export const mul = ([x, y], k) => [x * k, y * k];
export const mix = (a, b, t) => add(mul(a, 1 - t), mul(b, t));
export const unit = (a) => mul(a, 1 / Math.hypot(...a));
export const perp = ([x, y]) => [-y, x];
export const dir = (degrees) => [Math.cos((degrees * Math.PI) / 180), Math.sin((degrees * Math.PI) / 180)];
export const polar = (p, length, degrees) => add(p, mul(dir(degrees), length));

// Two-link joint with fixed segment lengths. Flip the bend for the opposite profile.
export function joint(start, end, a, b, bend = 1) {
  const v = sub(end, start),
    d = Math.hypot(...v);
  const x = (d * d + a * a - b * b) / (2 * d);
  return add(add(start, mul(unit(v), x)), mul(perp(unit(v)), bend * Math.sqrt(Math.max(0, a * a - x * x))));
}

export const ink = '#1e2025',
  gear = '#272b33',
  dark = '#14171c',
  white = '#f8f9fc';
const n = (x) => String(Math.round(x * 10) / 10);
export class Pen {
  constructor() {
    this.layers = [];
  }
  path(d, fill = ink, width = 2.65, color = white) {
    const tokens = d.match(/[MLQCZ]|-?[\d.]+(?:e[+-]?[0-9]+)?/g);
    let path = '';
    for (let i = 0; i < tokens.length; i++) {
      if (/[MLQCZ]/.test(tokens[i])) path += tokens[i];
      else {
        const [x, y] = this.project(+tokens[i], +tokens[++i]);
        path += (/\d$/.test(path) ? ' ' : '') + n(x) + ' ' + n(y);
      }
    }
    this.layers.push({ d: path, fill, width, color });
  }
  line(d, width = 1.65, color = white) {
    this.path(d, 'none', width, color);
  }
  oval(x, y, a, b, fill = ink, width = 2.65, color = white) {
    const k = 0.552285;
    this.path(
      `M${x - a} ${y} C${x - a} ${y - b * k} ${x - a * k} ${y - b} ${x} ${y - b}
        C${x + a * k} ${y - b} ${x + a} ${y - b * k} ${x + a} ${y}
        C${x + a} ${y + b * k} ${x + a * k} ${y + b} ${x} ${y + b}
        C${x - a * k} ${y + b} ${x - a} ${y + b * k} ${x - a} ${y} Z`,
      fill,
      width,
      color,
    );
  }
  project(x, y) {
    return [x, y];
  }
  // An artist's local coordinate system with a vertical centerline.
  at(origin, down = [0, 1], right = [down[1], -down[0]]) {
    const pen = Object.create(this);
    pen.project = (x, y) => this.project(...add(origin, add(mul(right, x), mul(down, y))));
    return pen;
  }
  bone(root, tip, length, width = 1) {
    const y = sub(tip, root);
    return this.at(root, mul(y, 1 / length), mul(perp(unit(y)), -width));
  }
  svg() {
    return (
      '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512" width="512" height="512">\n' +
      this.layers
        .map(
          ({ d, fill, width, color }) =>
            `<path fill="${fill}" stroke="${color}" stroke-width="${width}" stroke-linecap="round" stroke-linejoin="round" d="${d}"/>`,
        )
        .join('\n') +
      '\n</svg>\n'
    );
  }
}
