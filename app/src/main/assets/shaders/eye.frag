// A real eye, very close: a wet ball between two lids, an iris that sits behind a lens, lashes, pores.
float fiber(float a, float many, float y) { float x = (a / (2.0 * PI) + 0.5) * many, i = floor(x), f = x - i; f = f * f * (3.0 - 2.0 * f); return mix(noise(vec2(mod(i, many) * 3.7, y)), noise(vec2(mod(i + 1.0, many) * 3.7, y)), f); }

vec3 iris(vec2 q, float pr, float slit, out float hole) {
  float R = 0.40, r = length(q), a = atan(q.y, q.x);
  hole = length(q * vec2(mix(1.0, 3.6, slit), mix(1.0, 0.62, slit))) - pr;
  float k = clamp((r - pr) / (R - pr), 0.0, 1.0), warp = 0.10 * (noise(vec2(a * 3.0 + 9.0, r * 9.0)) - 0.5);
  // Threads from the pupil to the rim, in two layers, one casting shade on the other
  float f1 = fiber(a + warp, 150.0, r * 7.0), f2 = fiber(a + warp * 2.0 + 0.02, 64.0, r * 5.0 + 9.0), f3 = fiber(a, 360.0, r * 18.0);
  float body = 0.06 + 0.62 * pow(f1, 2.4) + 0.50 * pow(f2, 2.6) + 0.22 * (f3 - 0.5);
  float zone = 0.30 + 0.05 * (fiber(a, 22.0, 2.0) - 0.5) * 2.0;                                  // the frill round the pupil
  body *= mix(1.15, 0.80, smoothstep(zone - 0.02, zone + 0.05, k)); body += 0.30 * exp(-pow((k - zone) * 13.0, 2.0)) * (0.2 + f2 * f2 * 1.6);
  body *= 1.0 - 0.75 * smoothstep(0.52, 0.80, fiber(a + 0.3, 19.0, r * 11.0)) * smoothstep(0.25, 0.45, k) * smoothstep(0.95, 0.7, k);   // pits
  body *= 1.0 - 0.85 * smoothstep(0.80, 1.0, k); body *= 0.55 + 0.45 * smoothstep(0.0, 0.10, k);
  vec3 c = mix(mix(uA, uC, 0.18), mix(uB, uC, 0.35), smoothstep(0.45, 0.05, k) * 0.7) * body;
  // On the kick a ring of light runs through it
  c += mix(uA, uC, 0.5) * exp(-pow((k - fract(uBeat) * 1.3) * 7.0, 2.0)) * (0.2 + 1.3 * f1) * uKick;
  // Light falls in from the upper left and gathers on the far side, the way it does through a lens
  c *= 0.45 + 0.95 * smoothstep(-0.9, 1.0, dot(normalize(q + 1e-4), normalize(vec2(0.55, -0.8)))) * smoothstep(0.1, 0.7, k) + 0.25 * (1.0 - k);
  return c * smoothstep(-0.004, 0.020, hole);
}

vec3 look(vec2 p, float seed) {
  float px = fwidth(p.x) + 1e-5, f, n = pose(4.0, f);
  float bl = mod(uBeat + seed * 8.0, 8.0), shut = exp(-pow((bl - 7.6) * 4.5, 2.0)), open_ = (1.0 - shut) * mix(0.80, 1.08, hop(4.0, 1.0));
  // Lid lines: the upper one arches more, the inner corner hangs lower
  float x = p.x + 0.04, w = clamp(1.0 - x * x / 1.10, 0.0, 1.0), up = 0.47 * pow(w, 0.72) * open_ - 0.03 * x - 0.02 + 0.10 * shut * -1.0, dn = -0.33 * pow(w, 0.85) * open_ - 0.03 * x - 0.02;
  float lid = min(up - p.y, p.y - dn);
  // The ball
  const float B = 0.92; float rr = dot(p, p); vec3 nrm = vec3(p, sqrt(max(B * B - rr, 0.05))) / B;
  vec2 gaze = vec2(hop(2.0, 2.0) - 0.5, (hop(2.0, 3.0) - 0.5) * 0.5) * 0.42;
  vec2 q = (p - gaze) * (1.0 + 0.22 * dot(gaze, gaze));
  float r = length(q), R = 0.40;
  float pr = mix(0.10, 0.20, hop(2.0, 4.0)) - 0.025 * uKick, slit = step(0.62, uSeed.y) , hole;
  // Behind the lens the iris is seen shifted
  vec2 deep = q + (q - (p * 0.25)) * 0.05 * (1.0 - r * r / (R * R));
  vec3 ir = iris(deep, pr, slit, hole);
  float veins = 1.0 - smoothstep(0.0, 0.035, abs(noise(p * vec2(9.0, 16.0) + 4.0 * noise(p * 5.0)) - 0.5)), away = smoothstep(R, 0.95, length(p - gaze));
  vec3 white = mix(uC, uA, 0.10) * (0.26 - 0.17 * away) * (1.0 - 0.45 * veins * away) * (0.55 + 0.45 * nrm.z);
  float rim = smoothstep(R + 0.035, R - 0.03, r);
  vec3 c = mix(white, ir, rim);
  c *= mix(1.0, 0.45, smoothstep(0.05, 0.0, abs(r - R)) * 0.8);
  // Shade of the lids and lashes on the ball
  c *= 0.10 + 0.90 * smoothstep(0.0, 0.30, up - p.y + 0.02 * noise(vec2(p.x * 40.0, 3.0))) * (0.4 + 0.6 * smoothstep(0.0, 0.12, p.y - dn));
  // The wet surface: a softbox, a window, a line of tears
  vec2 h = p - gaze * 0.75 - vec2(-0.13, 0.15); h += 0.05 * h.yx * h.x;
  vec2 sb = rot(0.16) * h; float soft = smoothstep(0.010, -0.004, box(sb, vec2(0.036, 0.050)) - 0.010) * smoothstep(0.0, 0.006, abs(sb.x) - 0.002) * smoothstep(0.0, 0.006, abs(sb.y - 0.004) - 0.002) * (0.7 + 0.6 * smoothstep(-0.05, 0.05, sb.y));
  c += uC * soft * 1.6;
  // The room and the lashes, faint, on the wet front
  float sky = smoothstep(0.02, 0.30, p.y - gaze.y) * smoothstep(R, R * 0.6, r); c += uC * 0.055 * sky * (0.4 + 0.6 * smoothstep(0.35, 0.6, noise(vec2(p.x * 26.0, p.y * 2.0))));
  vec2 h2 = p - gaze * 0.7 - vec2(0.17, -0.17); c += uC * 0.16 * smoothstep(0.05, 0.0, length(h2 * vec2(1.0, 2.2)));
  c += uC * 0.55 * smoothstep(0.016, 0.0, abs(p.y - dn - 0.012)) * (0.3 + 0.7 * noise(vec2(p.x * 26.0, 1.0)));
  // Skin
  float o = max(p.y - up, dn - p.y);
  vec2 s = p * 34.0; float pores = noise(s) * 0.6 + noise(s * 2.3) * 0.4, big = fbm(p * 3.0 + seed);
  float crease = exp(-pow((p.y - up - 0.135 - 0.03 * p.x * p.x) * 22.0, 2.0)) * step(p.y, 9.0) + 0.5 * exp(-pow((dn - p.y - 0.11) * 18.0, 2.0));
  float light = 0.21 * smoothstep(0.0, 0.12, o) * exp(-o * 1.05) + 0.03;
  light *= (0.45 + 1.05 * pores) * (0.75 + 0.5 * big) * (1.0 - 0.75 * crease) * (0.7 + 0.5 * smoothstep(0.9, -0.6, p.x));
  float ridge = exp(-o * 75.0) * 0.12 * (0.6 + 0.6 * noise(vec2(p.x * 30.0, 2.0)));                                                  // the wet edge of the lid
  vec3 skin = mix(uC, uA, 0.16) * (light + ridge);
  c = mix(skin, c, smoothstep(-px, px, lid));
  // Lashes: curved hairs, thick at the root
  float dark = 0.0;
  for (int side = 0; side < 2; side++) {
    float many = side == 0 ? 105.0 : 70.0, len = side == 0 ? 0.34 : 0.13, dirn = side == 0 ? 1.0 : -1.0, edge = side == 0 ? up : dn, y = (p.y - edge) * dirn;
    if (y < -0.02 || y > len * 1.2) continue;
    float t = y / len;
    for (int j = -4; j <= 4; j++) {
      float u = p.x - p.x * 0.42 * t * (side == 0 ? 1.0 : 0.8) - 0.10 * t * t * sign(p.x), id = floor(u * many * 0.5 + 0.5) + float(j), hh = hash(vec2(id, float(side) + seed * 40.0));
      float root = (id + (hh - 0.5) * 0.9) / (many * 0.5), bend = (hh - 0.5) * 0.16 * t * t, d = abs(u - root - bend), l = 0.55 + 0.6 * hash(vec2(id, 5.0));
      if (abs(root) > 1.0) continue;
      float wd = 0.0062 * (1.0 - t / l) * (0.6 + 0.6 * hh);
      dark = max(dark, smoothstep(wd + px, wd - px, d) * step(t, l));
    }
  }
  c = mix(c, vec3(0.004), dark * 0.95);
  return c;
}

vec3 scene(vec2 p) {
  float f, n = pose(8.0, f), wide = uSeed.x < 0.72 ? mix(0.40, 0.76, hop(8.0, 9.0)) - 0.03 * uKick : 0.0;
  if (uRes.y > uRes.x) wide *= 0.66;   // a tall frame goes closer, so that it is not all skin
  vec3 c;
  if (wide > 0.0) {
    // Close, from any side, and now and then mirrored into something else
    float m = dice(n, 10.0);
    vec2 q = p * wide;
    if (m > 0.80) { q.x = abs(q.x) - 0.05 - 0.10 * dice(n, 11.0); }
    else if (m > 0.66) q = rot(PI * 0.5) * q * 0.9;
    c = look(q + vec2(0.0, 0.02), 0.0);
  } else {
    vec2 g = p * 1.15 / vec2(1.55, 0.80); float row = floor(g.y + 0.5); g.x += 0.5 * mod(row, 2.0); vec2 id = floor(g + 0.5);
    c = look((g - id) * vec2(1.55, 0.80) * 1.10, hash(id + 3.0));
  }
  float v = dot(p, p); return uBg * 0.5 + c * (1.0 - 0.45 * smoothstep(0.4, 3.2, v)) * 1.35;
}
