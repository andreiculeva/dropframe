// What lies behind the machines of devices.solid: a wall of cables and plates, and a light.
vec3 scene(vec2 p) {
  vec4 s = solid(p); float r = length(p), a = atan(p.y, p.x) / (2.0 * PI), l = log(max(r, 0.01)) * 2.2 - uTravel * 0.05, id = floor(l);
  float many = 24.0 + 12.0 * floor(hash(id) * 4.0), u = (a + 0.5) * many, cell = hash(vec2(floor(u), id)); vec2 q = abs(vec2(fract(u), fract(l)) - 0.5);
  float aw = many * pix() / (6.28 * max(r, 0.05)) + 0.01, plate = smoothstep(0.46, 0.46 - aw * 2.0, max(q.x, q.y));
  vec3 c = uBg + mix(uB, uA, step(0.6, cell)) * plate * (0.012 + 0.05 * cell) * (0.5 + uKick) + mix(uA, uB, step(0.5, hash(id + 9.0))) * smoothstep(0.10, 0.0, abs(q.x - 0.3)) * step(0.7, cell) * 0.25 * (0.3 + uHat);
  c += uB * exp(-r * 2.6) * (0.08 + 0.30 * uKick) + mix(uA, uC, 0.6) * (0.0020 / (r * r + 0.0030)) * (0.2 + uKick);
  return mix(c, s.rgb, s.a);
}
