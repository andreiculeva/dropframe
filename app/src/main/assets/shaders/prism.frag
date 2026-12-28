// A tunnel of glass tubes in three dimensions: triangles, squares or hexagons, with wings of LEDs.
float frame_(vec2 p, float n) { return n > 20.0 ? length(p) : ngon(p, n); }

vec3 scene(vec2 p) {
  float sides = uSeed.x < 0.55 ? 3.0 : uSeed.x < 0.72 ? 4.0 : uSeed.x < 0.90 ? 6.0 : 30.0;
  float r0 = length(p);
  // The camera drifts off the axis and comes back
  vec2 look = 0.16 * vec2(sin(uBeat * PI / 16.0), cos(uBeat * PI / 12.0)) * step(0.3, uSeed.y);
  float move = uTravel * 0.95 + ticks(4.0) * 1.2, first = floor(move), into = fract(move);
  float f, n = pose(4.0, f), k = snap(f), up = sides == 3.0 && uSeed.z > 0.5 ? PI : 0.0;
  float twist = mix(dice(n - 1.0, 1.0), dice(n, 1.0), k) < 0.5 ? 0.0 : (mix(dice(n - 1.0, 2.0), dice(n, 2.0), k) - 0.5) * 0.35;
  float open_ = 0.85 + 0.55 * hop(4.0, 3.0) * step(0.4, dice(n, 4.0));
  bool trade = dice(floor(uBeat * 0.5), 6.0) < 0.5;
  vec3 one = trade ? uA : uB, two = trade ? uB : uA, c = vec3(0.0);
  float wash = 0.0;
  const int N = 24;
  for (int i = 0; i < N; i++) {
    float zi = float(i) + 1.0 - into, id = float(i) + 1.0 + first, z = zi * 0.42, s = 0.62 / z;
    if (z < 0.20) continue;
    vec2 q = p / s - look * z * 2.4;
    q = rot(up + twist * z + uTravel * 0.02 * twist * 6.0) * q;
    float d = frame_(q, sides), R = open_ * (mod(id, 4.0) < 1.0 ? 1.22 : 1.0);
    // A hit travels down the tunnel
    float hit = exp(-1.1 * abs(z - 0.5 - 7.0 * fract(uBeat * 0.5))) * (0.6 + uKick);
    float kind = mod(id, 4.0), w = kind < 1.0 ? 0.042 : 0.018;
    vec3 tint = kind < 1.0 ? one : kind < 2.0 ? two : kind < 3.0 ? one : mix(two, uC, 0.35);
    float a = abs(d - R), px = pix() / s, dim = exp(-z * 0.17) * smoothstep(0.22, 0.6, z);
    // Some rings are broken into pieces that turn round
    float ang = atan(q.y, q.x), gap = hash(vec2(id, 5.0)) < 0.4 ? smoothstep(-0.2, 0.0, sin(ang * sides + id * 2.0 + ticks(1.0) * PI * 0.5)) : 1.0;
    float ww = max(w, px * 0.8), body = smoothstep(ww + px, ww - px, a), core = smoothstep(ww * 0.8, 0.0, a), halo = w / (a + w * 1.3);
    c += (tint * (body * 1.8 + halo * halo * 0.22) + core * core * 0.55) * gap * dim * (0.75 + 2.4 * hit) * min(1.0, w / px + 0.35);
    // A second hairline just outside, the way a tube sits in its frame
    c += tint * smoothstep(px * 1.2, 0.0, abs(a - w * 2.6)) * 0.35 * dim * gap;
    wash += dim * hit * exp(-a * 1.5);

    // LED wings between the frames, one per side
    if (dice(n, 7.0) > 0.35 && kind == 2.0 && d < R * 1.02 && d > R * 0.30) {
      float ss = PI / sides, t = mod(atan(q.x, q.y) + ss, 2.0 * ss) - ss, u = length(q) * sin(t);
      vec2 g = vec2(u, d) * 17.0, cell = fract(g) - 0.5;
      float e = clamp(px * 17.0, 0.02, 0.5), on = step(abs(u), 0.34 * d) * step(0.25, noise(vec2(floor(g.x) * 0.23, floor(g.y) * 0.3 - uBeat * 2.0) + id));
      c += mix(two, one, step(0.5, fract(id * 0.125))) * smoothstep(0.26 + e, 0.26 - e, sq(cell)) * on * dim * (0.5 + 1.3 * hit) * (1.0 - 0.6 * smoothstep(0.2, 0.5, e));
    }
  }
  // The walls: brushed panels with seams, in which the tubes mirror, and rows of small lights
  { vec2 q = rot(up) * (p - look * 0.62 * 2.4); float ss = PI / min(sides, 12.0), a = atan(q.x, q.y), t = mod(a + ss, 2.0 * ss) - ss, d = max(length(q) * (sides > 20.0 ? 1.0 : cos(t)), 0.02), z = 0.62 * open_ * 1.3 / d; if (twist != 0.0) { q = rot(twist * min(z, 6.0)) * q; a = atan(q.x, q.y); t = mod(a + ss, 2.0 * ss) - ss; d = max(length(q) * (sides > 20.0 ? 1.0 : cos(t)), 0.02); z = 0.62 * open_ * 1.3 / d; }
    float u = tan(t) / tan(ss), face = floor((a + ss) / (2.0 * ss)), along = z / 0.42 + move, id = floor(along), fz = abs(fract(along) - 0.5), aw = clamp(fwidth(z) / 0.42, 0.005, 0.5), dim = exp(-z * 0.15) * smoothstep(0.02, 0.16, d);
    float hit = exp(-1.1 * abs(z - 0.5 - 7.0 * fract(uBeat * 0.5))), brush = 0.55 + 0.9 * noise(vec2(u * 26.0 + face * 9.0, along * 1.5)), mirror = exp(-fz * 7.0);
    vec3 tint = mod(id, 2.0) < 1.0 ? one : two;
    c += tint * brush * (0.030 + 0.20 * mirror * (0.5 + 1.8 * hit)) * dim * smoothstep(0.02, 0.05, 0.5 - fz);
    vec2 g = vec2(u * 6.0, along * 4.0), o = floor(g), l = abs(fract(g) - 0.5); float on = step(0.70, hash(o + face * 31.0 + floor(uBeat * 2.0) * 3.0));
    c += mix(tint, uC, 0.25) * smoothstep(0.20 + aw * 4.0, 0.20 - aw * 4.0, max(l.x, l.y)) * on * (0.22 + 1.0 * hit * uKick) * dim * smoothstep(0.35, 0.1, aw * 2.0);
    c += two * smoothstep(0.985 - aw * 0.5, 0.995, abs(fract(u * 1.5) - 0.5) * 2.0) * 0.10 * dim;
  }
  // Rails run along the edges to the vanishing point
  vec2 q0 = rot(up) * (p - look * 0.62 * 2.4);
  float ss = PI / min(sides, 8.0), t = mod(atan(q0.x, q0.y), 2.0 * ss) - ss;
  if (sides < 20.0 && abs(twist) < 0.02) c += mix(two, uC, 0.3) * smoothstep(pix() * 1.3, 0.0, abs(length(q0) * sin(t))) * 0.5 * smoothstep(0.03, 0.5, r0);
  // Haze lit by all of it, and the light at the far end
  c += (one * 0.6 + two * 0.4) * wash * 0.035;
  float end = length(p - look * 1.5);
  c += mix(two, uC, 0.6) * (0.0011 / (end * end + 0.0010)) * (0.2 + 1.0 * uKick);
  return uBg + c;
}
