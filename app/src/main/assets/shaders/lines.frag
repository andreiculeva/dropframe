// Black and white: a shaft of girders and light, cut to pieces on the beat.
vec3 scene(vec2 p) {
  float px = pix(), f, n = pose(2.0, f), k = snap(f * 1.5);
  p = rot(floor(dice(n, 1.0) * 1.3) * PI * 0.25 * k) * p;
  vec2 size = vec2(1.0, mix(1.0, 0.62, hop(4.0, 2.0)));
  vec2 m = abs(p) / size;
  float d = max(m.x, m.y), z = 1.0 / max(d, 0.004);
  bool side = m.x > m.y;
  float across = (side ? p.y / size.y : p.x / size.x) / max(d, 0.004);     // -1..1 over the wall
  float travel = uTravel * 0.9 + ticks(1.0) * 0.5, zz = z + travel;
  float aw = 1.2 * px * z, az = fwidth(z) + 1e-4, ink = 0.0;
  // Stripes along the shaft
  for (int i = 0; i < 2; i++) {
    float many = i == 0 ? 7.0 : 23.0, u = (abs(across) * 0.5 + 0.004) * many, id = floor(u), h = dice(floor(uBeat * (i == 0 ? 1.0 : 2.0)), id + float(i) * 40.0 + 10.0);
    float w = (i == 0 ? 0.36 : 0.20) * h * step(0.45, h), e = aw * many * 0.5;
    float dash = step(0.35, hash(vec2(floor(zz * (0.6 + h)), id + 3.0)));
    ink = max(ink, smoothstep(w + e, w - e, abs(fract(u) - 0.5)) * dash);
  }
  // Girders across it
  float id = floor(zz * 1.5), fz = fract(zz * 1.5), hz = hash(vec2(id, floor(uSeed.x * 99.0))), wz = 0.06 + 0.34 * hz * hz;
  ink = max(ink, smoothstep(wz + az * 1.5, wz - az * 1.5, abs(fz - 0.5)) * step(0.35, hz));
  ink *= smoothstep(26.0, 9.0, z);
  // Bars standing in front, at depths of their own
  float bars = 0.0;
  for (int i = 0; i < 5; i++) {
    float h = float(i) * 7.0 + 30.0, x0 = pow(hop(0.5, h), 1.6) * 1.5, w = 0.004 + 0.12 * pow(hop(1.0, h + 1.0), 4.0);
    float q = dice(floor(uBeat), h + 2.0) < 0.5 ? abs(p.x) : abs(p.y) * 1.5;
    bars = max(bars, smoothstep(w + px, w - px, abs(q - x0)));
  }
  ink = max(ink, bars * step(0.25, uEnergy + 0.2));
  // A window in the middle shows the opposite
  float g, w1 = pose(1.0, g), open_ = dice(w1, 60.0);
  if (open_ < 0.45) { float s = mix(0.12, 0.85, dice(w1, 61.0)) * mix(1.0, 1.15, snap(g)); ink = abs(ink - fillIn(max(abs(p.x) - s, abs(p.y) - s * mix(0.6, 1.1, dice(w1, 62.0))))); }
  float hot = exp(-9.0 * length(p)) * (0.3 + 1.2 * uKick);
  return uBg + uC * (ink + hot);
}
