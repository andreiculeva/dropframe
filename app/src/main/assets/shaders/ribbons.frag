// Silk ribbons, hundreds of fine threads.
vec3 scene(vec2 p) {
  p = rot((uSeed.x - 0.5) * 2.2) * p;
  float t = uTravel * 0.30, px = pix();
  vec3 col = vec3(0.0);
  for (int b = 0; b < 3; b++) {
    float fb = float(b), sd = uSeed.y * 20.0 + fb * 7.3;
    const int N = 16;
    for (int i = 0; i < N; i++) {
      float u = float(i) / float(N - 1);
      float x = p.x * 1.2;
      float y = 0.55 * sin(x * 0.9 + t + sd) + 0.28 * sin(x * 2.1 - t * 1.3 + sd + u * 1.9)
              + (u - 0.5) * (0.55 + 0.55 * uBass) * sin(x * 1.3 + t * 0.7 + sd * 2.0 + u * 0.6);
      float dy = 1.2 * (0.495 * cos(x * 0.9 + t + sd) + 0.588 * cos(x * 2.1 - t * 1.3 + sd + u * 1.9));
      float d = abs(p.y - y) / sqrt(1.0 + dy * dy);
      float w = 0.0022 + 0.0035 * u * uKick;
      float l = smoothstep(w + px * 1.2, 0.0, d) + 0.10 * exp(-d * 45.0);
      vec3 c = b == 0 ? mix(uA, uB, u) : b == 1 ? mix(uB, uC, u * 0.7) : mix(uA, uC, u * 0.6);
      float run = pulse(fract(uBeat - x * 0.18 + fb * 0.33), 2.0);
      col += c * l * (0.30 + 0.35 * u + 1.0 * run * uEnergy);
    }
  }
  return uBg + col;
}
