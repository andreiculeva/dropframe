// Thin square gates, one behind the other, with curtains of light at the sides and dust in between.
vec3 scene(vec2 p) {
  vec2 full = uRes / min(uRes.x, uRes.y), look = 0.05 * vec2(sin(uBeat * PI / 16.0), cos(uBeat * PI / 11.0));
  float px = pix(), move = uTravel * 0.35, r = length(p);
  vec3 c = mix(uB, uBg, 0.3) * (0.015 + 0.06 * uKick) * smoothstep(0.1, 1.6, r);
  float turn = uSeed.x < 0.7 ? 0.0 : PI * 0.25;
  for (int i = 0; i < 16; i++) {
    float z = float(i) + 1.0 - fract(move), id = float(i) + 1.0 + floor(move), s = 1.05 / z;
    vec2 q = rot(turn + (uSeed.y > 0.6 ? 0.05 * z * (hop(4.0, 1.0) - 0.5) : 0.0)) * (p - look * z * 0.5) / s;
    float h = hash(vec2(id, 4.0)), d = abs(sq(q) - 0.82 * (0.9 + 0.2 * h)), e = px / s, hit = exp(-1.1 * abs(z - 1.0 - 12.0 * fract(uBeat * 0.5)));
    float w = h < 0.25 ? 0.020 : 0.006, dim = exp(-z * 0.13) * smoothstep(0.1, 0.8, z);
    // Sides that are only partly there
    float side = abs(q.x) > abs(q.y) ? hash(vec2(id, 8.0 + sign(q.x))) : hash(vec2(id, 12.0 + sign(q.y))), on = 0.25 + 0.75 * step(0.35, side);
    vec3 t = h < 0.55 ? uA : h < 0.85 ? uB : uC;
    c += t * (smoothstep(max(w, e) + e, max(w, e) - e, d) * 1.7 + w / (d + w) * 0.10) * dim * on * (0.30 + 2.0 * hit) * min(1.0, 0.4 + w / e);
  }
  // Curtains
  float x = abs(p.x) / full.x, id = floor(x * 46.0), bar = hash(vec2(id, floor(uBeat))), was = hash(vec2(id, floor(uBeat) - 1.0));
  bar = mix(was, bar, snap(fract(uBeat) * 1.4));
  c += mix(uB, uA, bar) * smoothstep(0.5, 1.0, x) * bar * bar * smoothstep(0.5, 0.2, abs(fract(x * 46.0) - 0.5)) * (0.25 + 0.75 * noise(vec2(id, p.y * 2.0 + uTravel * 0.4))) * 0.55;
  // Dust at three depths, sharp in the middle one
  for (int i = 0; i < 3; i++) {
    float k = float(i), g = 5.0 + 4.0 * k; vec2 q = p * g + vec2(k * 7.0, -uTravel * (0.10 + 0.05 * k)); vec2 o = floor(q); float h = hash(o + k * 31.0);
    float dd = length(fract(q) - 0.5 - (vec2(h, hash(o + 77.0)) - 0.5) * 0.7), R = i == 1 ? 0.035 : 0.07;
    c += mix(uA, uC, 0.6) * smoothstep(R, R * (i == 1 ? 0.3 : 0.0), dd) * step(0.62, h) * (0.3 + 1.4 * fract(h * 17.0 + uBeat * 0.25)) * (i == 1 ? 1.4 : 0.5);
  }
  return uBg + c * 1.4;
}
