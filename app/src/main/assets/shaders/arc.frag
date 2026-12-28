// A storm from inside: lightning crosses the whole frame and lights the clouds it runs through.
float bolt(vec2 p, float seed, float rough) {
  float x = p.x * 2.2, y = 0.0, a = 0.62;
  for (int i = 0; i < 6; i++) { y += a * (noise(vec2(x, seed * 17.0 + float(i) * 3.0)) - 0.5); x *= 2.1; a *= rough; }
  return abs(p.y - y * 1.7);
}
vec3 scene(vec2 p) {
  p = rot(floor(uSeed.x * 4.0) * PI * 0.25 + 0.25 * (uSeed.w - 0.5)) * p;
  float b = floor(uBeat * 2.0), f = fract(uBeat * 2.0), px = pix();
  // Two layers of cloud, the nearer one drifting faster; its slope catches the light
  vec2 q0 = p * 1.25 + vec2(uTravel * 0.05, uTravel * 0.02); float far = fbm(q0 + 5.0), near = fbm(q0 * 1.7 + vec2(uTravel * 0.05, 9.0) + 0.6 * far), edge = near - fbm(q0 * 1.7 + vec2(uTravel * 0.05, 9.0) + 0.6 * far + vec2(0.05, 0.09));
  float body = smoothstep(0.25, 0.80, near); vec3 col = mix(uB, uA, smoothstep(0.35, 0.65, far)) * body * (0.05 + 0.9 * max(edge, 0.0)) * (0.5 + 0.8 * uBass);
  int n = 3 + int(uSeed.y * 3.0);
  for (int i = 0; i < n; i++) {
    float fi = float(i), lane = (fi - float(n - 1) * 0.5) * 0.62; vec2 q = p - vec2(0.0, lane);
    // Two strikes overlap, so one fades while the next grows
    float s0 = hash(vec2(b, fi)), s1 = hash(vec2(b - 1.0, fi)), d0 = bolt(q, s0 + uTravel * 0.02, 0.56), d1 = bolt(q, s1 + uTravel * 0.02, 0.56);
    float a0 = smoothstep(0.0, 0.2, f) * step(0.30, hash(vec2(b, fi + 9.0))), a1 = (1.0 - f) * step(0.30, hash(vec2(b - 1.0, fi + 9.0)));
    // A thinner branch leaves each of them
    float e0 = bolt(rot(0.55 * (s0 - 0.5) + 0.35) * (q - vec2(s0 * 2.0 - 1.0, 0.0)), s0 + 3.0, 0.62) + 0.02 * step(p.x, s0 * 2.0 - 1.0) + step(p.x, s0 * 2.0 - 1.0);
    float l = a0 * (0.009 / (d0 + 0.003) + 0.0035 / (e0 + 0.003)) + a1 * (0.009 / (d1 + 0.003)), halo = a0 * exp(-d0 * 4.5) + a1 * exp(-d1 * 4.5), wide = a0 * exp(-d0 * 1.7) + a1 * exp(-d1 * 1.7);
    vec3 c = mod(fi, 2.0) < 1.0 ? uA : uB;
    col += (mix(c, uC, 0.60) * min(l, 2.4) * 0.80 + c * halo * 0.13 + c * (wide * body * (0.09 + 2.6 * max(edge, 0.0)))) * (0.50 + 1.0 * uKick + 0.4 * uHat);
  }
  return uBg + col;
}
