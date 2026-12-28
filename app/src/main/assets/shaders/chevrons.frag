// Arrows of light rushing out of a burning diamond.
vec3 scene(vec2 p) {
  float style = uSeed.x, px = pix();
  if (uSeed.y > 0.8) p = p.yx;
  vec2 m = abs(p);
  float d = m.x + m.y * (style < 0.6 ? 1.0 : 0.62), move = uTravel * 0.42, c0 = 0.30 + 0.06 * uKick;
  vec3 c = vec3(0.0);
  // Arrows in three layers, each with its own size and speed
  for (int i = 0; i < 3; i++) {
    float k = float(i), gap = i == 0 ? 0.34 : i == 1 ? 0.21 : 0.55, x = d / gap - move * (1.0 + 0.6 * k) / gap * 0.4, id = floor(x), h = hash(vec2(id, k + 3.0));
    float w = gap * (i == 0 ? 0.16 : i == 1 ? 0.045 : 0.10), a = abs(fract(x) - 0.5) * gap * 0.707;
    // Cut into strips: near the tips, or all along
    float along = (m.y - m.x) * 0.707, cut = floor(along * (i == 1 ? 6.0 : 3.0) + h * 5.0), on = step(0.30 + 0.25 * k * 0.5, hash(vec2(cut + 9.0, id)));
    on *= smoothstep(0.03, 0.05, abs(fract(along * (i == 1 ? 6.0 : 3.0) + h * 5.0) - 0.5) < 0.46 ? 1.0 : 0.0);
    float lit = 0.20 + 1.9 * exp(-1.8 * abs(d - 0.2 - 2.6 * fract(uBeat * 0.5))) * (0.4 + uEnergy);
    float side = i == 0 ? smoothstep(0.35, 0.55, m.x) : 1.0;
    vec3 t = i == 0 ? uA : i == 1 ? uB : mix(uB, uC, 0.12);
    c += tube(a, w, t) * on * side * lit * smoothstep(c0 * 1.15, c0 * 1.5, d) * exp(-0.35 * d);
  }
  // The diamond in the middle: thin while it waits, white-hot on the kick
  float pulse_ = 0.25 + 1.3 * uKick, dd = (m.x + m.y) * 0.707;
  c += tube(dd - c0 * 0.62, 0.012 + 0.022 * uKick, mix(uB, uC, 0.25 + 0.5 * uKick)) * (0.6 + 1.6 * pulse_);
  c += tube(dd - c0 * 0.40, 0.006, uA) * pulse_;
  c += tube(dd - c0 * 0.86 - 0.05 * blink(1.0, 3.0), 0.005, uB) * 0.7;
  // Flare: streaks through the corners and light on the lens
  float flare = pulse_ * (0.0016 / (abs(p.y) + 0.0016)) * exp(-m.x * 2.2) + pulse_ * 0.5 * (0.0016 / (abs(p.x) + 0.0016)) * exp(-m.y * 4.0);
  c += mix(uB, uC, 0.35) * flare * 1.2;
  c += uB * exp(-dd * 3.0) * 0.14 * pulse_;
  return uBg + c;
}
