// The dark behind the blocks of debris.solid, with a light far away in it.
vec3 scene(vec2 p) {
  vec4 s = solid(p);
  float r = length(p), smoke = fbm(p * 1.7 + uTravel * 0.03);
  vec3 c = uBg + mix(uA, uB, 0.35) * exp(-r * 1.8) * (0.06 + 0.16 * uKick) * (0.4 + smoke);
  c = mix(c, s.rgb, s.a);
  return c + uA * smoke * smoke * 0.022;
}
