// Long-exposure traffic.
vec3 scene(vec2 p) {
  p = rot((uSeed.x - 0.5) * 1.4) * p; float px = pix(); vec3 col = mix(uB, uA, noise(p * vec2(0.6, 7.0) + vec2(uTravel * 0.06, 3.0))) * 0.05 * fbm(p * vec2(1.0, 6.0));
  for (int i = 0; i < 32; i++) {
    float f = float(i), h = hash(vec2(f, floor(uSeed.y * 80.0))), k = hash(vec2(f, 7.0)), dir = h < 0.5 ? 1.0 : -1.0;
    float amp = 0.16 + 0.55 * k, y = (f / 31.0 - 0.5) * (1.7 + 2.6 * smoothstep(-1.8, 1.8, p.x * (uSeed.z < 0.5 ? 1.0 : -1.0))) + amp * 0.35 * sin(p.x * 1.1 + uSeed.w * 6.0 + uTravel * 0.05) ;
    float d = abs(p.y - y), w = 0.0025 + 0.010 * k * k; float x = p.x * dir * 0.28 + k * 9.0 - uTravel * (0.10 + 0.16 * h);
    float s = fract(x), head = smoothstep(0.0, 0.5, s) * smoothstep(1.0, 0.985, s);
    vec3 c = dir > 0.0 ? mix(uA, uC, 0.15) : mix(uB, uC, 0.35);
    col += (mix(c, uC, 0.5 * head) * smoothstep(w + px, w * 0.4, d) + c * exp(-d * 60.0) * 0.10) * (0.13 + 1.35 * head * head) * (0.6 + 0.8 * uKick * k + 0.3 * uEnergy);
  }
  return uBg + col * 1.15;
}
