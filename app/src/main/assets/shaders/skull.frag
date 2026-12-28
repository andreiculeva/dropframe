// A real skull shape under club lights. bone.frag has already drawn it into uSkull, square,
// with the background left empty; this places it: one, a crowd, a ring or an endless zoom.
uniform sampler2D uSkull;

vec4 look(vec2 p) {
  vec2 u = p / 3.03 + 0.5;
  vec4 s = texture(uSkull, u);
  s *= step(abs(p.x), 1.51) * step(abs(p.y), 1.51);
  s.rgb = s.a > 0.004 ? s.rgb / s.a : vec3(0.0);
  return vec4(s.rgb * s.rgb * 4.0, s.a);
}
vec3 over(vec3 back, vec4 s) { return mix(back, s.rgb, s.a); }

vec3 scene(vec2 p) {
  float r = length(p), a = atan(p.y, p.x);
  // Smoke with light cutting through it from behind
  float smoke = fbm(p * 1.6 + vec2(0.05 * uTravel, -0.08 * uTravel));
  float rays = 0.0;
  for (int i = 0; i < 2; i++) {
    float t = a * (5.0 + 4.0 * float(i)) + (i == 0 ? 1.0 : -1.0) * uTravel * 0.10 + uSeed.x * 20.0;
    rays += pow(0.5 + 0.5 * sin(t + 1.5 * sin(a * 2.0 - uTravel * 0.07 + float(i))), 6.0);
  }
  vec3 col = uBg * 0.6 + mix(uB, uA, smoothstep(0.2, 0.8, smoke)) * smoke * smoke * (0.10 + 0.9 * rays * exp(-r * 0.75) * (0.35 + 1.1 * uKick));
  col += uA * exp(-r * r * 2.2) * 0.35 * uKick;

  float k = uSeed.y;
  if (k < 0.32) {
    // A hologram: the head drawn by lines of light that follow its shape, inside gates that lock and turn
    vec3 h = uBg;
    // The walls between the gates: panels of light, one row lit after the other
    { float ha = atan(p.x, p.y) + 0.20 * floor(uBeat / 8.0), ss = PI / 6.0, t = mod(ha + ss, 2.0 * ss) - ss, d = max(r * cos(t), 0.04), zz = 1.9 / d, u = r * sin(t) / d / tan(ss), face = floor((ha + ss) / (2.0 * ss));
      vec2 g = vec2(u * 3.0, zz * 2.0 + uTravel * 0.5), o = floor(g), q = abs(fract(g) - 0.5); float aw = clamp(fwidth(zz) * 2.0, 0.01, 0.5), pn = hash(o + face * 17.0), on = step(0.62, hash(o + face * 17.0 + floor(uBeat) * 5.0));
      h += (pn < 0.5 ? uA : uB) * smoothstep(0.44, 0.44 - aw, max(q.x, q.y)) * (0.035 + 0.55 * on * exp(-0.6 * abs(mod(o.y - uBeat * 4.0, 12.0) - 3.0)) + 0.16 * on) * exp(-zz * 0.16) * (0.6 + 0.8 * uKick); }
    for (int i = 0; i < 9; i++) {
      float z = float(i) + 1.0 - fract(uTravel * 0.25), id = float(i) + 1.0 + floor(uTravel * 0.25), R = 3.4 / z, w = 0.030 / z;
      vec2 q = rot(ticks(2.0) * PI / 6.0 * (mod(id, 2.0) * 2.0 - 1.0) + id * 0.52) * p;
      float d = ngon(q, 6.0) - R * 0.62, hit = exp(-1.2 * abs(z - 1.0 - 6.0 * fract(uBeat * 0.5))), side = step(0.25, hash(vec2(floor(atan(q.y, q.x) * 3.0 / PI + 6.0), id)));
      h += tube(d, w, mod(id, 3.0) < 1.0 ? uB : uA) * side * exp(-0.22 * z) * (0.35 + 1.8 * hit) * smoothstep(0.45, 0.62, r + 0.2 / z);
    }
    // Colour streaming outwards behind it
    float ray = noise(vec2(a * 9.0, 3.0)) * noise(vec2(a * 4.0 + 9.0, r * 1.2 - uTravel * 0.5));
    h += mix(uB, uA, noise(vec2(a * 2.0, 9.0))) * ray * ray * smoothstep(0.5, 1.4, r) * (0.5 + 1.6 * uKick);
    vec2 q = p / 1.16 - vec2(0.0, 0.05); vec4 e = look(q); float l = sqrt(dot(e.rgb, vec3(0.33)));
    float lines = (q.y + 0.13 * l) * 30.0 - uTravel * 0.25, wl = fwidth(q.y) * 30.0;
    float ink = smoothstep(0.17 + wl, 0.17 - wl * 0.5, abs(fract(lines) - 0.5)), scan = exp(-6.0 * fract(q.y * 0.4 - uBeat * 0.5));
    vec3 t = mix(uA, uB, smoothstep(-0.8, 0.9, q.y + 0.4 * (l - 0.5)));
    vec3 body = t * (ink * (0.10 + 2.6 * l) + 0.10 * l) * (0.75 + 1.4 * scan * l) + uC * ink * smoothstep(0.75, 1.2, l) * 0.9;
    h = mix(h * (1.0 - 0.85 * e.a), h * 0.12 + body, e.a);
    vec2 g = vec2(pix() * 3.0, 0.0); float rim = clamp((e.a * 4.0 - look(q + g).a - look(q - g).a - look(q + g.yx).a - look(q - g.yx).a) * 0.6, 0.0, 1.0);
    return h + mix(t, uC, 0.4) * rim * 1.6;
  }
  if (k < 0.52) {
    // One skull, larger than the frame: the eyes, the teeth or the whole face, with coloured echoes behind it
    float s = mix(1.50, 2.05, hop(8.0, 31.0)); vec2 full = uRes / min(uRes.x, uRes.y); if (full.y > full.x) s *= 1.25;
    vec2 q = p / s - vec2((hop(8.0, 32.0) - 0.5) * 0.35, mix(0.16, -0.30, hop(8.0, 33.0)));
    for (int i = 5; i > 0; i--) {
      float f = float(i);
      vec4 e = look(q / (1.0 + f * (0.10 + 0.16 * uKick)));
      vec3 ink = (i & 1) == 1 ? uA : uB;
      float l = dot(e.rgb, vec3(0.33));
      col = mix(col, ink * (0.05 + 1.1 * l), e.a * (0.75 - 0.10 * f));
    }
    col = over(col, look(q));
  } else if (k < 0.70) {
    // Rows of heads sliding past each other, every other one facing away
    // They are stacked like in an ossuary: a darker wall of them behind, closer together
    float n = 1.45 + 0.75 * uSeed.z;
    { vec2 g = p * n * 1.5 + vec2(0.10 * uTravel, 0.6); float row = floor(g.y / 1.75 + 0.5); g.x += mod(row, 2.0) * 0.78; float id = floor(g.x / 1.56 + 0.5); vec2 q = vec2(g.x - id * 1.56, g.y - row * 1.75 - 0.10); if (hash(vec2(id, row)) > 0.5) q.x = -q.x; vec4 s = look(q);
      col = over(col * 0.25, vec4(mix(uB, uA, step(0.5, hash(vec2(id, row + 40.0)))) * dot(s.rgb, vec3(0.40)) * (0.16 + 0.30 * uKick), s.a)); }
    vec2 g = p * n; float row = floor(g.y / 2.35 + 0.5), way = mod(row, 2.0) * 2.0 - 1.0;
    g.x += way * (stepBeat(2.0) * 0.86 + 0.15 * uTravel) + (way + 1.0) * 0.43;
    float id = floor(g.x / 1.72 + 0.5);
    vec2 q = vec2(g.x - id * 1.72, g.y - row * 2.35 - 0.12);
    if (mod(id + row, 2.0) > 0.5) q.x = -q.x;
    vec4 s = look(q);
    vec3 gel = mod(id + row, 3.0) < 1.0 ? uA : mod(id + row, 3.0) < 2.0 ? uB : vec3(1.0);
    // Each head in one clean ink: two coloured lights on a coloured head only make mud
    col = over(col, vec4(gel * dot(s.rgb, vec3(0.40)) * (1.1 + 0.6 * uHat), s.a));
  } else if (k < 0.86) {
    // Heads rushing out of the middle, one after another
    float z = uTravel * 0.22, f0 = fract(z), n0 = floor(z);
    for (int i = 0; i < 6; i++) {
      float age = float(5 - i) + f0, s = 0.035 * pow(2.15, age), id = n0 - float(5 - i);
      float h = hash(vec2(id, 3.0));
      vec2 q = rot((h - 0.5) * 1.2) * (p - (vec2(h, hash(vec2(id, 5.0))) - 0.5) * 0.22 * s) / s;
      if (h > 0.5) q.x = -q.x;
      vec4 e = look(q);
      vec3 gel = mod(id, 3.0) < 1.0 ? vec3(1.0) : mod(id, 3.0) < 2.0 ? uA : uB;
      col = mix(col * (1.0 - 0.45 * e.a), gel * dot(e.rgb, vec3(0.45)) * (0.35 + 0.65 * smoothstep(0.0, 0.3, s)), e.a * smoothstep(0.0, 0.8, age));
    }
  } else {
    // Rings of heads turning around a big one, out past the edge of the frame
    for (int j = 2; j > 0; j--) {
      float R = 1.02 + 0.80 * float(j), m = 6.0 + 5.0 * float(j), st = 2.0 * PI / m, t = a - (float(j) * 2.0 - 3.0) * 0.16 * uTravel, id = floor(t / st + 0.5), at = id * st + (float(j) * 2.0 - 3.0) * 0.16 * uTravel; vec2 c = vec2(cos(at), sin(at)) * (R + 0.12 * uKick);
      vec4 e = look(rot(at - PI * 0.5) * (p - c) / (0.36 + 0.05 * float(j))); col = over(col, vec4(dot(e.rgb, vec3(0.45)) * (mod(id + float(j), 2.0) < 0.5 ? uB : uA) * (0.9 - 0.25 * float(j)), e.a));
    }
    float n = uSeed.z < 0.5 ? 6.0 : 8.0, s = 2.0 * PI / n;
    float t = a + 0.22 * uTravel, id = floor(t / s + 0.5);
    float at = id * s - 0.22 * uTravel;
    vec2 c = vec2(cos(at), sin(at)) * (1.08 + 0.16 * uKick);
    vec4 e = look(rot(at - PI * 0.5) * (p - c) / 0.36);
    col = over(col, vec4(dot(e.rgb, vec3(0.45)) * (mod(id, 2.0) < 0.5 ? uA : uB) * 1.3, e.a));
    col = over(col, look(p / 0.72));
  }
  return col;
}
