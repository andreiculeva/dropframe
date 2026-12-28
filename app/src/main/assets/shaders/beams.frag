// Laser fans crossing in smoke. Every beam is a line in space, so they pass in front of each other.
vec3 scene(vec2 p) {
  vec2 full = uRes / min(uRes.x, uRes.y);
  float f, n = pose(4.0, f), px = pix();
  vec3 c = vec3(0.0), glow = vec3(0.0);
  float smoke = fbm(p * 1.8 + vec2(uBeat * 0.07, -uBeat * 0.05)) * 1.3 + 0.35 * noise(p * 7.0 + uBeat * 0.2);
  float mirror = dice(n, 1.0) < 0.6 ? 1.0 : 0.0;
  vec2 q = vec2(mirror > 0.5 ? abs(p.x) : p.x, p.y);
  for (int v = 0; v < 4; v++) {
    float k = float(v) * 11.0 + 20.0;
    vec2 o = v == 0 ? vec2(0.0, -full.y * 1.08) : v == 1 ? vec2(full.x * 1.05, full.y * 0.8) : v == 2 ? vec2(full.x * 1.05, -full.y * 0.9) : vec2(0.35, full.y * 1.08);
    float aim = v == 0 ? PI * 0.5 : v == 1 ? PI * 1.18 : v == 2 ? PI * 0.82 : -PI * 0.5;
    aim += (hop(1.0, k) - 0.5) * 1.3;
    float spread = mix(0.25, 1.9, hop(2.0, k + 1.0)), on = mix(0.30, 1.0, step(0.28, dice(floor(uBeat), k + 2.0))) * (0.45 + 1.0 * blink(1.0, 1.5));
    vec3 tint = v % 2 == 0 ? uA : uB;
    vec2 e = q - o; float r = length(e), a = atan(e.y, e.x);
    float M = 5.0 + 2.0 * floor(dice(n, k + 5.0) * 3.0);
    float t = mod(a - aim + PI, 2.0 * PI) - PI, u = (t / spread + 0.5) * (M - 1.0), id = clamp(floor(u + 0.5), 0.0, M - 1.0);
    float d = abs(sin(t - (id / (M - 1.0) - 0.5) * spread)) * r;
    if (cos(t - (id / (M - 1.0) - 0.5) * spread) < 0.0) continue;
    float w = 0.0016 + 0.0010 * r, line = smoothstep(w + px, 0.0, d), halo = 0.00022 / (d * d + 0.00022);
    float dust = 0.35 + 1.1 * smoothstep(0.35, 1.05, smoke) ;
    c += (tint * (line * 2.0 + halo * 0.40 * dust)) * on * (1.0 - 0.18 * r);
    // The sheet of light between the beams shows where the smoke is
    float sheet = smoothstep(0.02, 0.0, abs(t) - spread * 0.5) * smoothstep(0.35, 1.0, smoke);
    glow += tint * sheet * 0.05 * on;
    c += (uC * 0.6 + tint) * (0.0022 / (r * r + 0.0016)) * on;
  }
  // Behind them two rows of moving heads, above and below: wide soft cones that fill the hall
  for (int i = 0; i < 12; i++) {
    float k = float(i), top = i < 6 ? 1.0 : -1.0, x0 = (mod(k, 6.0) - 2.5) * full.x * 0.38, sweep = (hop(4.0, 40.0 + floor(k / 6.0)) - 0.5) * 1.5 * (dice(n, 50.0) < 0.5 ? sign(x0) : 1.0) + 0.10 * sin(uBeat * PI * 0.125 + k);
    vec2 e = p - vec2(x0, top * (full.y + 0.05)), dir = vec2(sin(sweep), -top * cos(sweep)); float l = dot(e, dir), side = abs(e.x * dir.y - e.y * dir.x), w = 0.012 + 0.085 * max(l, 0.0);
    float cone = exp(-side * side / (w * w)) * smoothstep(0.0, 0.1, l) / (0.7 + 1.1 * max(l, 0.0));
    vec3 tint = mod(k + floor(k / 6.0) + floor(uBeat * 0.25), 2.0) < 1.0 ? uA : uB; float lit = 0.45 + 0.55 * step(0.4, dice(floor(uBeat * 0.5), k + 60.0));
    glow += tint * cone * lit * (0.10 + 0.34 * smoothstep(0.30, 1.0, smoke)) * (0.7 + 0.8 * uKick) + mix(tint, uC, 0.7) * 0.0012 / (dot(e, e) + 0.0012) * lit;
  }
  return uBg + c + glow + mix(uA, uB, 0.5) * smoke * smoke * 0.030;
}
