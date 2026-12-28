// A wall of stage lamps in haze. Each panel is a grid of bulbs; together they play patterns.
float want(vec2 id, vec2 half_, float n, float style, float b) {
  vec2 m = abs(id); float r = length(id * vec2(1.0, 1.2));
  if (style < 1.0) return step(abs(m.x - mod(b * 2.0, half_.x + 1.0)), 0.6);                  // pairs running outwards
  if (style < 2.0) return step(abs(m.y - mod(b * 2.0, half_.y + 1.0)), 0.6);
  if (style < 3.0) return mod(id.x + id.y + floor(b * 2.0), 2.0) < 0.5 ? 1.0 : 0.0;              // checkerboard
  if (style < 4.0) return step(abs(r - mod(b * 2.0, 4.0)), 0.75);                                // rings
  if (style < 5.0) return step(0.6, hash(id + floor(b * 4.0) * 7.0));                            // sparkle
  return step(abs(m.x - m.y + 1.0 - mod(floor(b), 3.0)), 0.5);                                   // crosses
}
vec3 scene(vec2 p) {
  vec2 full = uRes / min(uRes.x, uRes.y), px = vec2(pix());
  // Slight perspective: the camera sways in front of the wall
  float sway = 0.18 * sin(uBeat * PI / 16.0);
  p *= 1.0 + 0.10 * p.x * sway + 0.04;
  float many = uSeed.x < 0.65 ? 2.5 : uSeed.x < 0.85 ? 3.4 : 1.6;
  vec2 cell = vec2(1.18, 1.0), g = p * many / cell, id = floor(g + 0.5), q = (g - id) * cell;
  vec2 half_ = floor(full * many / cell + 0.5);
  float f, n = pose(4.0, f), style = floor(dice(n, 1.0) * 6.0), last = floor(dice(n - 1.0, 1.0) * 6.0);
  float g1, tick = pose(0.5, g1), b = floor(uBeat * 2.0) * 0.5;
  float now = want(id, half_, n, style, b), before = want(id, half_, n, f < 0.5 ? last : style, b - 0.5);
  // Bulbs take a moment to heat up and longer to cool down
  float heat = max(now * (1.0 - exp(-14.0 * g1)), before * exp(-5.0 * g1)) * (0.65 + 0.9 * uKick);
  // The panel: a dark metal case with a bevel
  float d = box(q, vec2(0.545, 0.455) - 0.03) - 0.03;
  vec3 c = vec3(0.0);
  float metal = smoothstep(px.x * many, 0.0, abs(d + 0.012) - 0.006);
  c += mix(uB, uC, 0.6) * metal * (0.20 + 0.25 * heat) * (0.6 + 0.4 * q.y);
  // Bulbs: five by four, or three big ones
  vec2 bulbs = uSeed.y < 0.7 ? vec2(5.0, 4.0) : vec2(3.0, 2.0);
  vec2 h = (q / vec2(1.02, 0.84) + 0.5) * bulbs, bi = floor(h), bq = (fract(h) - 0.5) * vec2(1.0, 0.84 * bulbs.x / (1.02 * bulbs.y));
  float in_ = step(0.0, h.x) * step(h.x, bulbs.x) * step(0.0, h.y) * step(h.y, bulbs.y);
  float inner = dice(n, 3.0) < 0.5 ? 1.0 : step(0.35, hash(bi + id * 5.0 + floor(uBeat * 2.0)));
  float r = length(bq), hot = heat * inner;
  vec3 tint = mix(uA, uC, 0.22 + 0.60 * smoothstep(0.6, 1.5, hot) * smoothstep(0.34, 0.10, r));
  c += in_ * (tint * (smoothstep(0.36, 0.20, r) * hot * 3.2 + 0.10 * hot * exp(-r * 4.0)) + mix(uB, uC, 0.5) * smoothstep(0.06, 0.0, abs(r - 0.38)) * (0.22 + 0.18 * heat) + mix(uA, uB, 0.35) * smoothstep(0.38, 0.0, length(bq - vec2(-0.08, 0.10))) * 0.16);   // even a dark bulb shines a little
  // Light in the haze: every lit panel throws a soft ball, stretched where the smoke is thick
  float smoke = 0.55 + 0.9 * fbm(p * 1.4 + vec2(uBeat * 0.05, -uBeat * 0.08));
  vec3 fog = vec3(0.0);
  for (int y = -2; y <= 2; y++) for (int x = -2; x <= 2; x++) {
    vec2 o = id + vec2(x, y);
    float w1 = want(o, half_, n, style, b), w0 = want(o, half_, n, f < 0.5 ? last : style, b - 0.5);
    float t = max(w1 * (1.0 - exp(-14.0 * g1)), w0 * exp(-5.0 * g1));
    vec2 e = (g - o) * cell; float dd = dot(e, e);
    fog += mix(uA, uC, 0.06) * t * (0.26 * exp(-dd * 0.8) + 0.075 / (dd * dd * 5.0 + 0.12));
  }
  c += fog * smoke * (0.22 + 0.50 * uKick);
  return uBg + c;
}
