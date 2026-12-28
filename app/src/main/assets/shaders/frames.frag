// Neon frames on black that split, turn and stack on the beat, like loops on a club screen.

// Boxes and circles inside each other, thrown into the four corners on the beat
vec3 nest(vec2 p) {
  float f, n = pose(2.0, f), far = mix(mod(n, 2.0), 1.0 - mod(n, 2.0), 1.0 - snap(f * 1.5));
  vec2 full = uRes / min(uRes.x, uRes.y);
  p = abs(p) - full * 0.98 * far;
  float grow = 1.0 + 0.10 * uKick;
  vec3 c = vec3(0.0);
  for (int i = 0; i < 8; i++) {
    float s = pow(1.52, float(i) - 5.0 + fract(uTravel * 0.12)) * grow, w = 0.030 * min(1.0, s * 1.2);
    if ((i + int(floor(uTravel * 0.12))) % 2 == 0) c += tube(length(p) - s, w, uA) * 0.9;
    else c += tube(box(p, vec2(s * 1.35, s * 0.72)), w * 0.8, uB) * 0.9;
  }
  return c;
}

// Outlines tumbling over each other, with brackets that keep trading places
vec3 tumble(vec2 p) {
  vec3 c = vec3(0.0);
  float t = ticks(1.0) * PI * 0.25 + 0.10 * uTravel;
  c += tube(sq(rot(t) * p) - 0.86, 0.018, mix(uA, uC, 0.15));
  c += tube(sq(rot(-t * 0.5 + 0.4) * p) - 1.45 - 0.2 * hop(2.0, 3.0), 0.030, uB) * 0.8;
  // More of them outwards, past the edge, and fine ones in between
  for (int i = 0; i < 4; i++) { float k = float(i); c += tube(sq(rot(t * (i % 2 == 0 ? 0.5 : -0.25) + k * 0.4) * p) - 1.72 - 0.42 * k, 0.020, i % 2 == 0 ? uA : uB) * 0.75; }
  { float d = sq(rot(t) * p), l = abs(fract((d - uTravel * 0.10) * 5.0) - 0.5) / 5.0; c += mix(uB, uA, step(0.5, fract((d - uTravel * 0.10) * 2.5))) * hair(0.1 - l, 0.0022) * 0.45 * step(0.88, d); }
  float gap = mix(0.10, 0.62, hop(1.0, 1.0));
  vec2 q = abs(p) - vec2(0.02 + gap, 0.02 + mix(0.10, 0.62, hop(1.0, 2.0)));
  float l = 0.22;
  float d = min(box(q - vec2(-l * 0.5, 0.0), vec2(l * 0.5, 0.0)), box(q - vec2(0.0, -l * 0.5), vec2(0.0, l * 0.5)));
  c += tube(d, 0.016, uB);
  vec2 r = abs(p) - vec2(0.62 - gap * 0.6, 0.30 + gap * 0.5);
  c += tube(min(box(r - vec2(l * 0.4, 0.0), vec2(l * 0.4, 0.0)), box(r - vec2(0.0, l * 0.4), vec2(0.0, l * 0.4))), 0.012, uA);
  return c;
}

// A row of windows. Bars slam in from the corners and leave as arrows.
vec3 windows(vec2 p) {
  float wide = 1.24, x = p.x + ticks(4.0) * wide;
  float id = floor(x / wide + 0.5);
  vec2 q = vec2(x - id * wide, p.y);
  vec3 c = tube(sq(q / vec2(0.60, 0.92)) * 0.76 - 0.76, 0.034, uA);
  float f, n = pose(1.0, f), k = snap(f * 1.4), out_ = mix(0.10, 0.95, dice(n, 1.0) > 0.4 ? k : 1.0 - k);
  vec2 m = abs(q);
  if (sq(q / vec2(0.57, 0.88)) < 1.0) {
    // Four arrows, pointing in or out
    vec2 s = rot(PI * 0.25) * (m.x > m.y * 0.66 ? vec2(m.x - out_ * 0.44, m.y) : vec2(m.y - out_ * 0.66, m.x));
    s = vec2(s.x, abs(s.y));
    float arm = min(box(s - vec2(0.12, 0.0), vec2(0.13, 0.0)), box(s.yx - vec2(0.12, 0.0), vec2(0.13, 0.0)));
    c += tube(arm, 0.044, uA) * step(0.02, k);
    float z = 0.20 + 0.10 * uKick, h = sq(q);
    if (dice(n, 4.0) > 0.35 && h < z) c += uB * (smoothstep(0.35, 0.5, abs(fract(q.x * 22.0) - 0.5) * 1.5) + inkIn(h - z, 0.012)) * 1.5 * smoothstep(0.075, 0.095, h);
  }
  return c;
}

// Squares within squares, as one, a dozen or a hundred
vec3 squares(vec2 p) {
  float f, n = pose(2.0, f), k = snap(f * 1.2);
  float a = exp2(floor(dice(n - 1.0, 5.0) * 3.99) - 0.6), b = exp2(floor(dice(n, 5.0) * 3.99) - 0.6);
  float m = exp(mix(log(a), log(b), k));
  vec2 g = p * m + vec2(0.0, 0.0), id = floor(g + 0.5), q = g - id;
  float wave = length(id) * 0.55, on = fract(uBeat * 0.5 - wave * 0.25);
  float d = sq(q), px = pix() * m, w = 0.055;
  float size = mix(0.12, 0.40, smoothstep(0.0, 0.3, on) * smoothstep(1.0, 0.55, on));
  float ring1 = smoothstep(w + px, w - px, abs(d - 0.40)), ring2 = smoothstep(w * 0.8 + px, w * 0.8 - px, abs(d - size * 0.72));
  float dot_ = smoothstep(0.085 + px, 0.085 - px, d) * step(0.5, dice(n, 6.0));
  float lit = 0.35 + 1.5 * exp(-3.0 * on);
  vec3 c = uB * ring1 * (0.5 + 0.9 * lit) + uA * ring2 * lit * 1.3 + mix(uA, uC, 0.8) * dot_ * lit * 1.8;
  return c + uB * exp(-7.0 * abs(d - 0.40)) * 0.12 * lit;
}

// Lozenges turning between tiles of rings
vec3 lozenges(vec2 p) {
  float x = p.x / 1.24 + ticks(4.0), id = floor(x + 0.5);
  vec2 q = vec2((x - id) * 1.24, p.y);
  float s = 0.42 + 0.05 * uKick, d = sq(q);
  vec3 c = vec3(0.0);
  float rings = 0.5 + 0.5 * cos((dia(q) * 20.0 - ticks(0.5) * PI));
  if (d < s) c += uA * (0.45 + 1.1 * smoothstep(0.35, 0.65, rings)) * smoothstep(s, s - 0.02, d);
  c += tube(d - s, 0.010, uA) * 0.5;
  float y = abs(p.y) - 0.98;
  float u = (fract(x) - 0.5) * 1.24;
  float t = ticks(1.0) * PI * 0.5;
  c += tube(sq(rot(PI * 0.25 + t) * vec2(u, y)) - 0.36, 0.022, uB) * step(d, 9.0);
  c += tube(sq(rot(PI * 0.25 - t) * vec2(u, y)) - 0.20, 0.014, mix(uB, uC, 0.4));
  return c;
}

vec3 scene(vec2 p) {
  float k = uSeed.x * 5.0;
  vec3 c = k < 1.0 ? nest(p) : k < 2.0 ? tumble(p) : k < 3.0 ? windows(p) : k < 4.0 ? squares(p) : lozenges(p);
  // White bars that hit on the off-beats
  float f, n = pose(0.5, f);
  if (dice(n, 9.0) < 0.10 + 0.40 * uEnergy && k < 2.0) {
    float x0 = 0.10 + 0.9 * dice(n, 10.0), w = 0.05 + 0.10 * dice(n, 11.0);
    vec2 m = abs(p);
    float bar = dice(n, 12.0) < 0.6 ? abs(m.x - x0) : abs(m.y - x0 * 0.6);
    float two = min(bar, abs(bar - w * 1.5));
    c += uC * fillIn(two - w * 0.35 * (1.0 - snap(f))) * 2.6 * exp(-3.0 * f);
  }
  return uBg + c;
}
