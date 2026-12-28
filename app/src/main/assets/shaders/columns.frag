// The haze over the field of columns.solid: a horizon lit from below, with beams crossing in it.
vec3 scene(vec2 p) {
  vec4 s = solid(p); float smoke = fbm(p * vec2(1.2, 2.4) + vec2(uTravel * 0.04, 0.0));
  vec3 c = uBg + mix(uB, uA, 0.35) * (0.05 + 0.10 * uKick) * (0.4 + 1.2 * smoke);
  for (int i = 0; i < 5; i++) {
    float k = float(i), x = (k - 2.0) * 0.55 + 0.2 * sin(k * 7.0), a = (hop(2.0, k + 30.0) - 0.5) * 1.5, d = abs((p.x - x) * cos(a) - (p.y + 0.6) * sin(a)), l = max((p.y + 0.6) * cos(a) + (p.x - x) * sin(a), 0.0), w = 0.02 + 0.07 * l;
    c += (i % 2 == 0 ? uA : uB) * exp(-d * d / (w * w)) * (0.25 + 1.2 * smoke * smoke) * 0.65 * exp(-l * 0.5) * (0.25 + 0.9 * uKick);
  }
  return mix(c, s.rgb, s.a);
}
