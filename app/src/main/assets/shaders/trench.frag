// The sky at the end of the canyon of trench.solid.
vec3 scene(vec2 p) {
  vec4 s = solid(p); float smoke = fbm(p * 1.4 + vec2(uTravel * 0.02, 0.0));
  vec3 c = uBg + mix(uB, uA, smoothstep(0.6, -0.4, p.y)) * (0.015 + 0.05 * uKick) * (0.3 + smoke);
  c = mix(c, s.rgb, s.a);
  return c + mix(uA, uB, 0.3) * smoke * smoke * 0.015 * (0.5 + uKick);
}
