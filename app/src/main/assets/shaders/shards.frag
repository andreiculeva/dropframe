// Light streaming out from behind the crystal of shards.solid.
vec3 scene(vec2 p) {
  vec4 s = solid(p); float r = length(p), a = atan(p.y, p.x), ray = noise(vec2(a * 7.0 + 30.0, uTravel * 0.10)) * noise(vec2(a * 17.0 + 60.0, 4.0 - uTravel * 0.07));
  vec3 c = uBg + mix(uB, uA, noise(vec2(a * 2.0 + 9.0, 1.0))) * (ray * ray * 1.8 * exp(-r * 0.9) + 0.10 * exp(-r * 1.8)) * (0.15 + 1.0 * uKick);
  return mix(c, s.rgb, s.a) + mix(uA, uC, 0.5) * 0.0030 / (r * r + 0.010) * uKick * 0.8;
}
