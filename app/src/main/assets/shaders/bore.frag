// The light at the end of the tube of bore.solid.
vec3 scene(vec2 p) {
  vec4 s = solid(p); float r = length(p);
  vec3 c = mix(uBg + mix(uA, uC, 0.4) * (0.15 + 0.7 * uKick), s.rgb, s.a);
  return c + mix(uA, uC, 0.4) * exp(-r * 3.2) * (0.03 + 0.20 * uKick);
}
