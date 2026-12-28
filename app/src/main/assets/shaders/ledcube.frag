// Dust and haze around the lights of ledcube.solid, and their shine on the floor.
vec3 scene(vec2 p) {
  vec4 s = solid(p); float r = length(p);
  vec3 c = uBg + uB * exp(-r * 1.5) * (0.05 + 0.10 * uKick);
  vec4 m = solid(vec2(p.x + (noise(p * 18.0) - 0.5) * 0.03, -1.62 - p.y));
  c += m.rgb * 0.22 * smoothstep(-0.62, -1.0, p.y);
  for (int i = 0; i < 3; i++) {
    float k = float(i), g = 4.0 + 3.0 * k; vec2 q = rot(0.02 * uTravel * (k + 1.0)) * p * g + k * 9.0, id = floor(q); float h = hash(id + k * 31.0);
    float d = length(fract(q) - 0.5 - (vec2(h, hash(id + 71.0)) - 0.5) * 0.7);
    c += mix(uA, uC, 0.4) * smoothstep(i == 0 ? 0.13 : 0.05, i == 0 ? 0.08 : 0.0, d) * step(0.72, h) * (i == 0 ? 0.16 : 0.8) * (0.4 + uKick);
  }
  return mix(c, s.rgb, s.a);
}
