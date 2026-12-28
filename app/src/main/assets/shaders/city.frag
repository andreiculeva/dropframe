// The sky over the towers of city.solid.
vec3 scene(vec2 p) {
  vec4 s = solid(p);
  float f, n = pose(8.0, f), kind = dice(n, 40.0), r = length(p - vec2(0.0, 0.25)), px = pix();
  vec3 sky = uBg + uA * 0.04 * exp(-abs(p.y + 0.1) * 2.5);
  if (kind < 0.35) { float d = (p.x * 0.55 + p.y) * 13.0 + uTravel * 0.25; sky += uA * smoothstep(0.02 + 6.5 * px, -6.5 * px, abs(fract(d) - 0.5) - 0.17) * 0.75; }
  else if (kind < 0.60) { float k = fract(uBeat * 0.25); for (int i = 0; i < 4; i++) { float R = 0.35 + 0.55 * (float(i) + k); sky += uA * hair(r - R, 0.004 + 0.012 * exp(-3.0 * k)) * 1.3 * exp(-0.5 * R); } sky += uA * exp(-r * 2.0) * 0.18; }
  else if (kind < 0.78) { float a = atan(p.y + 0.3, p.x) * 24.0 / PI + uTravel * 0.05; sky += uA * smoothstep(-0.1, 0.1, sin(a * PI)) * 0.22 * smoothstep(0.0, 0.9, r); }
  else { vec2 g = p * 14.0 + vec2(uTravel * 0.2, 0.0); vec2 id = floor(g); float h = hash(id); sky += mix(uA, uC, 0.5) * smoothstep(0.06, 0.0, length(fract(g) - 0.5 - (vec2(h, hash(id + 7.0)) - 0.5) * 0.6)) * step(0.6, h) * (0.4 + uKick) * 1.5; }
  return mix(sky, s.rgb, s.a);
}
