// Haze in the hall of hall.solid, with beams standing in it.
vec3 scene(vec2 p) {
  vec4 s = solid(p); float r = length(p), smoke = fbm(p * 1.5 + vec2(uTravel * 0.06, -uBeat * 0.04));
  vec3 far = uBg + mix(uA, uB, 0.4) * (0.010 + 0.025 * uKick), c = mix(far, s.rgb, s.a);
  // A slab of light at the far end, breathing with the bass
  c += mix(uA, uC, 0.45) * (0.0075 / (r * r + 0.010)) * (0.25 + 1.1 * uKick) * (0.6 + 0.6 * smoke);
  for (int i = 0; i < 4; i++) {
    float k = float(i), x0 = (k - 1.5) * 0.10, a = (hop(2.0, k + 20.0) - 0.5) * 1.8 + (k - 1.5) * 0.35, u = p.y - 0.62;
    float d = abs((p.x - x0) * cos(a) + u * sin(a)), l = -u * cos(a) + (p.x - x0) * sin(a);
    float w = 0.010 + 0.10 * max(l, 0.0), b = exp(-d * d / (w * w)) * smoothstep(0.0, 0.05, l) / (0.6 + 3.0 * max(l, 0.0));
    c += (i % 2 == 0 ? uA : uB) * b * (0.25 + 0.9 * smoke) * 0.55 * (0.3 + 0.9 * blink(1.0, 2.0)) * step(0.3, dice(floor(uBeat), k + 30.0));
  }
  return c;
}
