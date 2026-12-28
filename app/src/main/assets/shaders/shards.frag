// The rock behind the crystals of shards.solid, and the light at the end of the passage.
vec3 scene(vec2 p) {
  vec4 s = solid(p); float r = length(p), a = atan(p.y, p.x), z = 1.6 / max(r, 0.05);
  // Rough walls, folded, with small crystals glittering in them
  vec2 w = vec2(abs(a) * 2.6, z + uTravel * 0.28); float rock = fbm(w * 1.7), grit = noise(w * 9.0), e = rock - fbm(w * 1.7 + vec2(0.06, 0.10));
  vec3 c = uBg + mix(uB, uA, rock) * (0.03 + 0.55 * max(e, 0.0) * 4.0 * (0.25 + 0.5 * uKick)) * smoothstep(0.1, 0.7, r) + mix(uA, uC, 0.4) * smoothstep(0.86, 0.95, grit) * 0.35 * smoothstep(0.2, 0.8, r) * (0.3 + uHat);
  c += mix(uA, uC, 0.35) * exp(-r * 3.4) * (0.10 + 0.55 * uKick);
  c = mix(c, s.rgb, s.a);
  float ray = noise(vec2(a * 7.0 + 30.0, uTravel * 0.10)) * noise(vec2(a * 17.0 + 60.0, 4.0 - uTravel * 0.07));
  return c + mix(uB, uA, 0.6) * ray * ray * exp(-r * 1.2) * 0.9 * uKick;
}
