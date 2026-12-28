// Dust and a soft light behind the net of wire.solid.
vec3 scene(vec2 p) {
  vec4 s = solid(p); float r = length(p); vec3 c = uBg + mix(uB, uA, 0.4) * exp(-r * 2.4) * (0.02 + 0.16 * uKick);
  for (int i = 0; i < 2; i++) {
    float k = float(i), n = 5.0 + 6.0 * k; vec2 g = rot(0.02 * uTravel * (k + 1.0)) * p * n + vec2(0.05 * uTravel, k * 7.0), id = floor(g); float h = hash(id + k * 40.0);
    c += mix(uA, uC, 0.5) * smoothstep(0.07, 0.0, length(fract(g) - 0.5 - 0.35 * (vec2(h, hash(id + 9.0)) - 0.5))) * step(0.75, h) * (0.25 + 0.6 * uHigh);
  }
  return mix(c, s.rgb, s.a);
}
