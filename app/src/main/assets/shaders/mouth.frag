// A glossy mouth that sings along.
vec3 lips(vec2 p, float open, float seed) {
  float px = fwidth(p.x) + 1e-4;
  float x = p.x / 1.02, ax = abs(x);
  float env = max(0.0, 1.0 - x * x);
  float smile = 0.10 * x * x;
  float up = 0.34 * pow(env, 0.62) - 0.10 * exp(-x * x * 34.0) + 0.05 * exp(-pow((ax - 0.25) * 5.0, 2.0)) + 0.16 * open * env + smile;
  float dn = -0.44 * pow(env, 0.55) - 0.30 * open * env + smile;
  float ienv = max(0.0, 1.0 - pow(ax / 0.80, 2.2));
  float iu = (0.03 + 0.20 * open) * ienv - 0.03 * exp(-x * x * 30.0) + smile;
  float id = -(0.015 + 0.34 * open) * ienv + smile;
  float outer = max(p.y - up, dn - p.y);
  float inner = max(p.y - iu, id - p.y);
  vec3 col = vec3(0.0);
  // Inside: dark, tongue, two rows of teeth
  vec3 in_ = uBg + uA * 0.03;
  float ty = p.y - (id + 0.13 + 0.10 * open);
  in_ = mix(in_, uA * (0.35 + 0.35 * exp(-pow(p.x * 9.0, 2.0))), smoothstep(0.03, -0.03, length(vec2(p.x * 0.75, ty * 1.6 + 0.10)) - 0.27) * smoothstep(0.1, 0.5, open));
  float tw = 0.150, tid = floor(p.x / tw), tx = (fract(p.x / tw) - 0.5) * tw;
  float tooth = box(vec2(tx, p.y - (iu - 0.05)), vec2(tw * 0.40, 0.085 - 0.025 * abs(tid + 0.5) * 0.35)) - 0.012;
  in_ = mix(in_, uC * (0.55 + 0.35 * smoothstep(-0.08, 0.10, p.y - iu + 0.10)) * exp(-ax * 0.9), smoothstep(px, -px, tooth));
  float low = box(vec2(tx + 0.0, p.y - (id + 0.02)), vec2(tw * 0.38, 0.055)) - 0.012;
  in_ = mix(in_, uC * 0.42 * exp(-ax * 1.1), smoothstep(px, -px, low) * smoothstep(0.2, 0.6, open));
  // Lips: vertical creases, a soft body and wet highlights
  bool top = p.y > (iu + id) * 0.5;
  float t = top ? (p.y - iu) / max(up - iu, 1e-3) : (id - p.y) / max(id - dn, 1e-3);
  t = clamp(t, 0.0, 1.0);
  float bulge = sin(PI * clamp(t * 0.9 + 0.08, 0.0, 1.0));
  float crease = noise(vec2(x * 34.0 + seed * 30.0 + 2.0 * x * t, t * 2.0)) * 0.6 + noise(vec2(x * 80.0, t * 3.0)) * 0.4;
  float body = (top ? 0.28 : 0.42) * bulge + 0.16;
  body *= 0.72 + 0.45 * crease;
  vec3 lip = uA * body * 1.7;
  float glossY = top ? 0.60 : 0.42;
  float gloss = exp(-pow((t - glossY) * 7.0, 2.0)) * smoothstep(0.35, 0.75, noise(vec2(x * 7.0 + seed * 9.0, 2.0)) + 0.25 * crease) * env;
  lip += uC * gloss * (0.8 + 0.8 * uHat);
  lip *= 1.0 - 0.35 * smoothstep(0.8, 1.0, t);
  col = mix(lip, in_, smoothstep(px, -px, inner));
  return mix(vec3(-1.0), col, smoothstep(px, -px, outer));
}

vec3 scene(vec2 p) {
  float bg = noise(p * 1.2 + uTravel * 0.1);
  vec3 col = mix(uB, uA, 0.15) * (0.16 + 0.22 * bg) * (0.8 + 0.5 * uKick);
  float px = pix();
  if (uSeed.x < 0.55) {
    float open = clamp(0.10 + 0.55 * uMid + 0.45 * uKick, 0.0, 1.0);
    vec2 q = rot((uSeed.y - 0.5) * 0.5) * p * mix(0.72, 1.05, uSeed.z);
    float hal = length(q * vec2(0.8, 1.3));
    col *= smoothstep(0.0, 1.6, hal) * 0.9 + 0.25;
    vec3 m = lips(q, open, uSeed.w);
    float a = m.x < 0.0 ? 0.0 : 1.0;
    return uBg + mix(col, max(m, 0.0), a);
  }
  float n = 1.3 + floor(uSeed.y * 2.0) * 0.6;
  vec2 g = p * n / vec2(2.3, 1.15);
  float row = floor(g.y);
  g.x += 0.5 * mod(row, 2.0) + uTravel * 0.05 * (mod(row, 2.0) * 2.0 - 1.0);
  vec2 id = floor(g);
  float h = hash(id + 8.0);
  vec2 q = (fract(g) - 0.5) * vec2(2.3, 1.15) * 1.02;
  float open = clamp(0.9 * pulse(fract(uBeat * 0.5 + h), 1.3) + 0.25 * uMid, 0.0, 1.0);
  vec3 bgc = (h < 0.5 ? uB * 0.35 : uA * 0.10);
  vec3 m = lips(q, open, h);
  return uBg + (m.x < 0.0 ? bgc : m);
}
