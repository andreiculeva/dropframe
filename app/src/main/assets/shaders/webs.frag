// Threads of light folded into stars, with lamps at the knots.
vec3 scene(vec2 p) {
  float f, n = pose(4.0, f), many = uSeed.x < 0.4 ? 4.0 : uSeed.x < 0.7 ? 6.0 : uSeed.x < 0.9 ? 8.0 : 5.0;
  p = rot(ticks(4.0) * PI / many * step(0.5, uSeed.y) + 0.006 * uTravel) * p;
  float r = length(p), px = pix(), out_ = uTravel * 0.10;
  vec2 q = fold(p, many), e = vec2(cos(PI / many), sin(PI / many));
  vec3 c = vec3(0.0);
  // Zigzag rings that grow outwards. Their corners slide in and out on the beat.
  for (int i = 0; i < 9; i++) {
    float id = floor(out_) - float(i) + 9.0, z = float(i) + fract(out_), s = 0.10 * exp(z * 0.42);
    float h = mix(hash(vec2(id, 1.0)), hop(2.0, id + 5.0), 0.6), g = hash(vec2(id, 2.0));
    vec2 a = vec2(1.0, 0.0) * s * (0.75 + 0.7 * h), b = e * s * (0.75 + 0.7 * hash(vec2(id, 3.0))), m = mix(a, b, 0.5) * (0.80 + 0.5 * hop(1.0, id + 9.0));
    float d = min(seg(q, a, m), seg(q, m, b)), w = 0.0016 + 0.0035 * s;
    float lit = 0.42 + 1.3 * exp(-2.5 * abs(fract(uBeat * 0.5) * 9.0 - z));
    float fade = smoothstep(0.0, 0.8, z) * smoothstep(9.0, 8.0, z);
    vec3 t = g < 0.6 ? uA : g < 0.85 ? uB : uC;
    c += t * (hair(d, w) * 1.9 + 0.0007 / (d * d + 0.0007) * 0.45) * lit * fade;
    if (g > 0.35) c += t * hair(abs(d) - w * 5.0, w * 0.5) * 0.5 * lit * fade;
    // Lamps, out of focus
    float R = (0.030 + 0.075 * h * s) * (1.0 + 0.5 * uKick), l1 = length(q - m), l2 = length(q - a);
    float blur = mix(0.25, 0.9, hash(vec2(id, 6.0)));
    c += mix(t, uC, 0.30) * (smoothstep(R, R * (1.0 - blur), l1) * 1.3 + 0.0010 / (l1 * l1 + 0.0010)) * lit * fade * step(0.30, h) * mix(0.35, 1.0, smoothstep(1.0, 4.5, z));
    c += mix(t, uC, 0.55) * (0.0009 / (l2 * l2 + 0.0006)) * lit * fade * 1.4 * smoothstep(0.5, 4.0, z);
  }
  // A finer web behind it, slowly turning the other way
  { vec2 u = fold(rot(-0.02 * uTravel - ticks(4.0) * PI / many) * p, many * 2.0); float l = log(max(u.x, 0.01)) * 5.0 - uTravel * 0.12, k = fract(l) - 0.5, id = floor(l), h = hash(vec2(id, 12.0)); float d = abs(k) / 5.0 * u.x;
    c += (h < 0.5 ? uA : uB) * (hair(d, 0.0010) * 0.55 + smoothstep(0.016 + px, 0.012, length(vec2(d, u.y))) * 1.2) * smoothstep(0.1, 0.6, r) * (0.35 + 0.9 * exp(-1.5 * abs(mod(id - uBeat * 4.0, 16.0) - 3.0))); c += uB * hair(u.y, 0.0010) * 0.30 * smoothstep(0.1, 0.5, r); }
  // Long threads from the middle to the edge
  float a = abs(mod(atan(p.y, p.x) + 0.5 * PI / many, PI / many) - 0.5 * PI / many) * r;
  c += uB * hair(a, 0.0014) * 0.35 * smoothstep(0.05, 0.6, r);
  c += mix(uA, uC, 0.5) * 0.004 / (r * r + 0.006) * (0.2 + uKick);
  return uBg + c;
}
