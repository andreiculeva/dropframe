// What lies behind the machines of devices.solid: threads and a light.
vec3 scene(vec2 p) {
  vec4 s = solid(p); float r = length(p), a = atan(p.y, p.x);
  vec3 c = uBg + uB * exp(-r * 2.6) * (0.08 + 0.35 * uKick);
  float t = abs(sin(a * 12.0 + (hash(vec2(floor(r * 6.0), 3.0)) - 0.5) * 0.6)) * r;
  c += mix(uA, uB, step(0.5, fract(r * 1.5))) * hair(t, 0.002) * 0.16;
  c += mix(uA, uC, 0.6) * (0.0020 / (r * r + 0.0030)) * (0.2 + uKick);
  return mix(c, s.rgb, s.a);
}
