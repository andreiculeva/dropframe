// Black and white: rings of a machine, each turning in steps of its own, that lock and break on the beat.
vec3 scene(vec2 p) {
  float r = length(p), a = atan(p.y, p.x) / (2.0 * PI) + 0.5, px = pix(), ink = 0.0, hot = 0.0;
  float f, n = pose(4.0, f), open_ = 0.70 + 0.5 * hop(2.0, 1.0) + 0.05 * uKick;
  // Rings from the inside out. Width, number of teeth and speed are new every four beats.
  float at = 0.05;
  for (int i = 0; i < 9; i++) {
    float k = float(i) * 9.0 + 100.0, w = mix(0.018, 0.13, pow(dice(n, k), 2.0)) * open_, gap = mix(0.008, 0.05, dice(n, k + 1.0)) * open_;
    float lo = at, hi = at + w;
    at = hi + gap;
    if (r > hi + px || r < lo - px) continue;
    float kind = dice(n, k + 2.0), dir = dice(n, k + 3.0) < 0.5 ? -1.0 : 1.0;
    float turn = dir * (ticks(dice(n, k + 4.0) < 0.5 ? 1.0 : 0.5) / 16.0 + uTravel * 0.012);
    float teeth = kind < 0.35 ? 2.0 + floor(dice(n, k + 5.0) * 4.0) : kind < 0.8 ? 24.0 + 12.0 * floor(dice(n, k + 5.0) * 8.0) : 1.0;
    float u = (a + turn) * teeth, duty = kind < 0.35 ? mix(0.15, 0.7, dice(n, k + 6.0)) : kind < 0.8 ? 0.5 : 1.1;
    float aw = teeth * px / (2.0 * PI * max(r, 0.02)), s = abs(fract(u) - 0.5) * 2.0;
    float v = smoothstep(duty + aw * 2.0, duty - aw * 2.0, s);
    float band = smoothstep(lo - px, lo + px, r) * smoothstep(hi + px, hi - px, r);
    ink = max(ink, v * band);
    hot = max(hot, v * band * step(0.86, dice(n, k + 7.0)));
  }
  // Rays outside, from a fan of hairlines to a few huge blades
  if (r > at) {
    float g, m = pose(2.0, g), kind = dice(m, 5.0), dir = dice(m, 6.0) < 0.5 ? -1.0 : 1.0;
    float teeth = kind < 0.4 ? 2.0 + 2.0 * floor(dice(m, 7.0) * 3.0) : kind < 0.75 ? 60.0 : 120.0;
    float u = (a + dir * (ticks(1.0) / 12.0 + uTravel * 0.01)) * teeth, duty = kind < 0.4 ? mix(0.18, 0.55, dice(m, 8.0)) : kind < 0.75 ? 0.5 : 0.22;
    float aw = teeth * px / (2.0 * PI * r), v = smoothstep(duty + aw * 2.0, duty - aw * 2.0, abs(fract(u) - 0.5) * 2.0);
    // Only a slice of the fine ones, sweeping round
    if (kind >= 0.4) v *= mix(1.0, smoothstep(0.02, 0.0, abs(fract(a - ticks(1.0) * 0.25) - 0.5) - 0.12) + smoothstep(0.02, 0.0, abs(fract(a + 0.5 - ticks(1.0) * 0.25) - 0.5) - 0.12), step(0.5, dice(m, 9.0)));
    float reach = at + (3.0 - at) * snap(g * 1.2);
    ink = max(ink, v * step(r, reach) * smoothstep(at - px, at + px, r));
  }
  ink = max(ink, smoothstep(0.022 + px, 0.022 - px, r));
  float g, m = pose(1.0, g);
  if (dice(m, 90.0) < 0.10 + 0.22 * uEnergy) ink = 1.0 - ink;
  return uBg + mix(uC, uA * 1.6, hot) * ink;
}
