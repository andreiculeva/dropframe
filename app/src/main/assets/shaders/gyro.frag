// The haze between the frames of gyro.solid and the light in their middle.
vec3 scene(vec2 p) {
  vec4 s = solid(p); float r = length(p), smoke = fbm(p * 2.0 + vec2(uTravel * 0.03, 0.0));
  vec3 c = uBg + mix(uB, uA, smoke) * (exp(-r * 1.3) * (0.05 + 0.16 * uKick) * (0.5 + smoke) + smoke * smoke * 0.03);
  c = mix(c, s.rgb, s.a);
  return c + mix(uA, uC, 0.7) * (0.0045 / (r * r + 0.0035)) * (0.20 + 1.1 * uKick);
}
