// Hands up in front of a laser rig.
float person(vec2 q, float h) {
  // q: feet out of frame, head near y = 0
  float d = length(q * vec2(1.15, 1.0)) - 0.115;
  d = smin(d, length((q + vec2(0.0, 0.52)) * vec2(1.75, 1.0)) - 0.36, 0.06);
  float wave = 0.10 * sin(uBeat * PI + h * 6.0);
  if (h > 0.35) {
    d = min(d, seg(q, vec2(0.17, -0.24), vec2(0.27 + wave, 0.02)) - 0.040);
    d = min(d, seg(q, vec2(0.27 + wave, 0.02), vec2(0.22 + wave * 1.6, 0.34)) - 0.033);
    d = min(d, length(q - vec2(0.22 + wave * 1.6, 0.38)) - 0.05);
  }
  if (h > 0.62) {
    d = min(d, seg(q, vec2(-0.17, -0.24), vec2(-0.27 + wave, 0.02)) - 0.040);
    d = min(d, seg(q, vec2(-0.27 + wave, 0.02), vec2(-0.20 + wave * 1.6, 0.32)) - 0.033);
    d = min(d, length(q - vec2(-0.20 + wave * 1.6, 0.36)) - 0.05);
  }
  return d;
}

vec3 scene(vec2 p) {
  vec3 col = vec3(0.0);
  float haze = 0.5 + 0.8 * fbm(p * 1.4 + vec2(uTravel * 0.12, 0.0));
  // Beams from up to three heads
  for (int k = 0; k < 3; k++) {
    float fk = float(k);
    vec2 o = vec2((fk - 1.0) * 0.95, 0.10 + 0.10 * hash(vec2(fk, uSeed.x * 40.0)));
    vec2 d = p - o;
    float a = atan(d.y, d.x), r = length(d);
    float n = 5.0 + floor(uSeed.y * 6.0);
    float fan = 0.35 + 0.55 * (0.5 + 0.5 * sin(stepBeat(2.0) * 2.1 + fk * 2.0));
    float tilt = 0.5 * PI + 0.7 * sin(stepBeat(2.0) * 1.3 + fk * 1.7 + uSeed.z * 6.0);
    float x = (a - tilt) / fan * n * 0.5;
    x = abs(a - tilt) < fan ? x : 9.0;
    float w = fwidth(a) * n / fan;
    float beam = smoothstep(0.045 + 0.02 / (r + 0.1) + w, 0.0, abs(fract(x + 0.5) - 0.5)) * step(abs(x), n);
    vec3 c = k == 1 ? uA : uB;
    col += c * beam * haze * (0.35 + 1.3 * uKick) * exp(-r * 0.35);
    col += mix(c, uC, 0.6) * exp(-r * 13.0) * (0.8 + 1.6 * uKick);
  }
  col += uA * exp(-abs(p.y - 0.05) * 3.0) * 0.10 * (0.6 + uBass);
  // Three rows of people, the nearest one biggest
  for (int k = 0; k < 3; k++) {
    float fk = float(k);
    float s = 0.55 + 0.42 * fk;
    vec2 q = p / s;
    q.x += fk * 0.31 + uSeed.w * 5.0;
    float cellW = 0.46;
    float d = 9.0;
    for (int j = -1; j <= 1; j++) {
      float id = floor(q.x / cellW) + float(j);
      float h = hash(vec2(id, fk + 20.0));
      float hop = 0.07 * abs(sin(uBeat * PI + h * 0.8)) * (0.4 + uEnergy);
      vec2 l = vec2(q.x - (id + 0.5) * cellW - 0.08 * (h - 0.5), q.y + 0.52 + 0.20 * fk + 0.10 * h - hop);
      d = min(d, person(l, hash(vec2(id, fk + 50.0))));
    }
    float px = pix() / s;
    vec3 body_ = uA * 0.012;
    float rim = smoothstep(0.035, 0.0, -d) * smoothstep(-1.1, 0.4, p.y);
    body_ += mix(uA, uB, 0.4) * rim * (0.5 - 0.13 * fk) * (0.5 + 1.2 * uKick);
    col = mix(col, body_, smoothstep(px, -px, d));
  }
  return uBg + col * 1.25;
}
