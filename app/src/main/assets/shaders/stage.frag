// The beams of the lamps in stage.solid, standing in the smoke. Lamps and camera are worked out as they are there.
vec3 aim(vec2 g) {
  float f, n = pose(2.0, f), k = snap(f * 0.9), w0 = floor(dice(n - 1.0, 60.0) * 4.0), w1 = floor(dice(n, 60.0) * 4.0); vec3 a[2];
  for (int i = 0; i < 2; i++) { float w = i == 0 ? w0 : w1; a[i] = w < 1.0 ? vec3(g.x * 0.5, -1.0, -0.5) : w < 2.0 ? vec3(-g.x * 0.45, -1.0, -0.2) : w < 3.0 ? vec3(0.9 * sin(g.x * 1.6 + g.y), -1.0, -0.6 + 0.4 * g.y) : vec3(mod(g.x + 2.0, 2.0) < 1.0 ? 0.8 : -0.8, -1.0, -0.35); }
  return normalize(mix(a[0], a[1], k));
}
vec3 scene(vec2 p) {
  vec4 s = solid(p); float smoke = fbm(p * 1.3 + vec2(uTravel * 0.04, -uBeat * 0.03));
  vec3 c = mix(uBg + mix(uB, uA, smoothstep(0.3, 0.7, smoke)) * smoke * smoke * (0.10 + 0.22 * uKick), s.rgb, s.a) + mix(uB, uA, 0.5) * smoke * smoke * 0.035;
  vec3 eye = vec3((hop(8.0, 1.0) - 0.5) * 9.0, 0.7 + 3.6 * hop(8.0, 2.0) * hop(8.0, 2.0), -1.0 + 4.0 * hop(8.0, 3.0)), to = vec3((hop(4.0, 4.0) - 0.5) * 4.0, 2.7, 13.0);
  float roll = (hop(4.0, 5.0) - 0.5) * 0.34, lens_ = (1.05 + 0.55 * hop(8.0, 6.0) + 0.10 * uKick) * (uRes.y > uRes.x ? 1.7 : 1.0), cr = cos(roll), sr = sin(roll);
  vec3 f = normalize(to - eye), r = normalize(cross(f, vec3(0, 1, 0))), u = cross(r, f), x = r * cr + u * sr, y = u * cr - r * sr;
  for (int i = 0; i < 30; i++) {
    vec2 g = vec2(float(i % 6) - 2.5, float(i / 6)); float on = step(0.35, dice(floor(uBeat), g.x * 7.0 + g.y + 80.0)); if (on < 0.5) continue;
    vec3 d = aim(vec2(g.x, g.y - 2.0)), a = vec3(g.x * 2.1, 6.55, 4.0 + g.y * 2.2) + d * 0.52 - eye, b = a + d * 7.0; float za = dot(a, f), zb = dot(b, f); if (za < 0.4) continue; if (zb < 0.4) { b = a + (b - a) * (za - 0.4) / (za - zb); zb = 0.4; }
    vec2 A = vec2(dot(a, x), dot(a, y)) * lens_ / za, B = vec2(dot(b, x), dot(b, y)) * lens_ / zb, ab = B - A, q = p - A; float t = clamp(dot(q, ab) / dot(ab, ab), 0.0, 1.0), l = length(q - ab * t), z = 1.0 / mix(1.0 / za, 1.0 / zb, t), w = (0.045 + 0.35 * clamp((z - za) / (zb - za + 1e-3), 0.0, 1.0)) * lens_ / z;
    vec3 k = mod(g.y, 2.0) < 1.0 ? uA : uB;
    c += k * exp(-l * l / (w * w)) * (0.95 / (1.0 + 3.5 * t)) * (0.35 + 0.9 * smoke) * (0.35 + 0.75 * uKick) * smoothstep(1.0, 0.7, t);
    c += mix(k, uC, 0.6) * 0.00035 / (dot(q, q) + 0.0004) * (0.5 + uKick) * max(0.0, dot(normalize(-a), d) * 0.5 + 0.7);
  }
  return c;
}
