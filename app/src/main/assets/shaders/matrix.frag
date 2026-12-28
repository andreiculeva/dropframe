// A wall of tiny LEDs. Data rains through it, bars sweep across, and shapes appear and dissolve.
vec3 scene(vec2 p) {
  float many = uSeed.x < 0.6 ? 44.0 : uSeed.x < 0.85 ? 30.0 : 62.0, px = pix() * many;
  vec2 g = p * many * 0.5, id = floor(g), q = fract(g) - 0.5;
  float f, n = pose(4.0, f), style = floor(dice(n, 1.0) * 5.0), row = id.y, h = hash(vec2(row, 3.0));
  // Rows stream sideways in quantised steps, in dashes of different length
  float speed = (h < 0.5 ? -1.0 : 1.0) * (4.0 + 22.0 * hash(vec2(row, 5.0))), x = id.x + floor(uTravel * speed * 0.35);
  float len = 2.0 + floor(9.0 * hash(vec2(row, 7.0))), dash = step(0.86 - 0.16 * uEnergy, hash(vec2(floor(x / len), row))) ;
  float lit = 0.05 + 0.55 * dash * (0.3 + 0.7 * hash(vec2(x, row)));
  vec3 c = mix(uA, uC, 0.22) * lit;
  vec2 u = (id + 0.5) / many * 2.0; float r = length(u);
  // Something bigger crosses the wall on the beat
  float into = fract(uBeat * 0.5), wave = exp(-9.0 * abs(r - 3.0 * into)), sweep = exp(-14.0 * abs(u.x - mix(-2.2, 2.2, snap(into) ) * (mod(n, 2.0) * 2.0 - 1.0)));
  float shape = style < 1.0 ? wave : style < 2.0 ? sweep : style < 3.0 ? step(abs(sq(u) - 0.25 - 0.75 * hop(1.0, 2.0)), 0.07) : style < 4.0 ? step(min(abs(u.x), abs(u.y)), 0.10 + 0.05 * uKick) * step(r, 0.95) : step(abs(u.y), 0.04 + 0.85 * mix(hash(vec2(floor(u.x * 7.0), floor(uBeat * 2.0) - 1.0)), hash(vec2(floor(u.x * 7.0), floor(uBeat * 2.0))), snap(fract(uBeat * 2.0))) * (0.35 + 0.65 * uEnergy));
  c = mix(c, (style < 2.0 ? uB : uA) * 2.2, clamp(shape, 0.0, 1.0) * (0.45 + 0.8 * uKick));
  float spark = step(0.985, hash(id + floor(uBeat * 4.0) * 13.0));
  c += uC * spark * 2.5;
  float e = clamp(px * 0.5, 0.03, 0.4), led = uSeed.y < 0.6 ? smoothstep(0.34 + e, 0.34 - e, length(q)) : smoothstep(0.36 + e, 0.36 - e, sq(q));
  // Neighbours glow into the gaps
  return uBg + c * (led + 0.05);
}
