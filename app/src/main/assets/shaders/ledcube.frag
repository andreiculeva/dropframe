// Haze between the lights of ledcube.solid, lit from inside the block.
vec3 scene(vec2 p) {
  vec4 s = solid(p); float smoke = fbm(p * 1.6 + vec2(uTravel * 0.03, -uTravel * 0.02));
  vec3 c = uBg + mix(uB, uA, smoothstep(0.35, 0.7, smoke)) * smoke * smoke * (0.05 + 0.16 * uKick);
  for (int i = 0; i < 3; i++) {
    float k = float(i), g = 5.0 + 3.0 * k; vec2 q = rot(0.02 * uTravel * (k + 1.0)) * p * g + k * 9.0, id = floor(q); float h = hash(id + k * 31.0);
    float d = length(fract(q) - 0.5 - (vec2(h, hash(id + 71.0)) - 0.5) * 0.7);
    c += mix(uA, uC, 0.4) * smoothstep(i == 0 ? 0.13 : 0.05, i == 0 ? 0.08 : 0.0, d) * step(0.72, h) * (i == 0 ? 0.10 : 0.5) * (0.4 + uKick);
  }
  return mix(c, s.rgb, s.a);
}
