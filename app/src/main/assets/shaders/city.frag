// The evening over Manhattan; the city itself is drawn beforehand (metro.vert, metro.frag, ground.frag).
uniform vec3 uRight, uUp, uAhead;
uniform float uLensLen;
vec3 scene(vec2 p) {
  vec4 s = solid(p); if (s.a > 0.999) return s.rgb;
  vec3 d = normalize(uAhead * uLensLen + uRight * p.x + uUp * p.y), c = skyglow(d);
  // Clouds, lit from below by the city
  if (d.y > 0.0) { vec2 q = d.xz / (d.y + 0.12) * 1.3 + uTravel * 0.004; float k = smoothstep(0.38, 0.85, fbm(q) * 0.75 + 0.25 * fbm(q * 3.1 + 7.0)); c = mix(c, mix(mix(uA, warm(), 0.4) * 0.17, uB * 0.10, smoothstep(0.0, 0.6, d.y)) * (0.45 + 0.9 * k) * (0.8 + 0.5 * uKick), k * exp(-1.2 * d.y)); }
  return mix(c, s.rgb, s.a);
}
