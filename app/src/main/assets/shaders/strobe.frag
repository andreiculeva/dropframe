// Black and white: hard shapes that shoot out of the middle on the beat, over a pattern that covers everything.
float shape(vec2 p, float k) {
  if (k < 1.0) return sq(p);
  if (k < 2.0) return dia(p);
  if (k < 3.0) return ngon(p, 8.0);
  if (k < 4.0) return length(p);
  if (k < 5.0) return ngon(p, 3.0);
  return ngon(p, 6.0);
}
float cover(float d, float w) { return smoothstep(w + pix(), w - pix(), d); }

vec3 scene(vec2 p) {
  float full = length(uRes) / min(uRes.x, uRes.y), ink = 0.0, tint = 0.0;
  // What they shoot out of: outlines without end, stripes, a wall of small shapes or a bent chessboard
  { float g, m = pose(8.0, g), w = dice(m, 90.0), kind = dice(m, 91.0) * 6.0; vec2 q = rot(ticks(4.0) * PI * 0.25 * step(0.5, dice(m, 92.0))) * p;
    if (w < 0.36) { float d = shape(q, kind) * 3.6 - uBeat * 0.5; ink = cover(abs(fract(d) - 0.5) / 3.6, 0.014 + 0.030 * dice(floor(d), 93.0)); }
    else if (w < 0.56) { float x = (rot(floor(dice(m, 94.0) * 4.0) * PI * 0.25) * p).x; ink = cover((abs(fract(x * 5.0 + ticks(1.0) * 0.5) - 0.5) - 0.25) / 5.0, 0.0); }
    else if (w < 0.80) { vec2 c = p * 3.0 + vec2(0.0, 0.5), id = floor(c + 0.5); float s = 0.16 + 0.24 * exp(-3.0 * fract(uBeat - length(id) * 0.12)); ink = cover((abs(shape(rot(ticks(1.0) * PI * 0.25) * (c - id), kind) - s) - 0.045) / 3.0, 0.0); }
    else { vec2 c = p * (2.6 + 0.9 * sin(length(p) * 2.2 - uBeat * PI * 0.25)); c.y += ticks(2.0); vec2 e = fwidth(c) * 0.7 + 1e-4, z = clamp((abs(fract(c) - 0.5) - 0.25) / e, -1.0, 1.0); ink = 0.5 - 0.5 * z.x * z.y; }
  }
  // Each voice launches a shape on its own beat; it leaves the frame before the next one starts
  for (int v = 0; v < 3; v++) {
    float every = v == 0 ? 1.0 : v == 1 ? 2.0 : 4.0, b = uBeat / every + (v == 1 ? 0.25 : 0.0), n = floor(b), f = b - n, k = float(v) * 20.0;
    if (dice(n, k + 9.0) < (v == 0 ? 0.12 : 0.4) - 0.3 * uEnergy) continue;
    float grow = mix(0.0, full * 1.9, pow(f, 1.6 + 1.5 * dice(n, k)));
    float turn = dice(n, k + 1.0) < 0.5 ? 0.0 : (f - 0.3) * PI * 0.5 * (dice(n, k + 2.0) < 0.5 ? 1.0 : -1.0);
    vec2 q = rot(turn) * p;
    // Some come as a row of three or a wall of twelve
    float many = dice(n, k + 3.0);
    if (many > 0.72) { float c = many > 0.88 ? 0.95 : 1.42; q = mod(q + c * 0.5, c) - c * 0.5; grow *= 0.45; }
    float kind = dice(n, k + 4.0) * 6.0, d = shape(q, kind) - grow;
    float w = mix(0.03, 0.42, dice(n, k + 5.0)) * (0.25 + 0.75 * f);
    float style = dice(n, k + 6.0), a;
    if (style < 0.40) a = cover(abs(d) - w * 0.5, 0.0);                                        // one thick outline
    else if (style < 0.62) a = cover(abs(d) - w * 0.5, 0.0) + cover(abs(d + w * 1.4) - w * 0.18, 0.0);     // a thick and a thin one
    else if (style < 0.82) {                                                                 // a band of fine rings
      float g = abs(fract(d * 18.0) - 0.5) / 18.0;
      a = cover(g, 0.012) * cover(abs(d + 0.22) - 0.22, 0.0);
    } else {                                                                                  // quarters hatched crosswise
      vec2 h = abs(q);
      float s = (q.x * q.y > 0.0 ? q.x : q.y) * 16.0;
      a = cover(abs(fract(s) - 0.5) / 16.0, 0.016) * cover(d, 0.0) * step(0.0, sq(q) - grow * 0.42);
    }
    ink = abs(ink - clamp(a, 0.0, 1.0));
  }
  // A frame that keeps turning through it all
  float f, n = pose(4.0, f);
  if (dice(n, 70.0) < 0.75) {
    float t = ticks(1.0) * PI * (dice(n, 71.0) < 0.5 ? 0.25 : -0.25) + 0.05 * uTravel, s = 0.50 + 0.10 * hop(1.0, 72.0) + 0.05 * uKick;
    float d = abs((dice(n, 73.0) < 0.6 ? sq(rot(t) * p) : ngon(rot(t) * p, 3.0)) - s) - 0.020;
    ink = max(ink * smoothstep(0.03, 0.05, d), cover(d, 0.0));
    tint = cover(d, 0.0) * step(0.55, dice(n, 74.0));
  }
  // The whole picture turns negative now and then, for one beat
  float g, m = pose(1.0, g);
  if (dice(m, 80.0) < 0.16 * uEnergy + 0.25 * uDrop) ink = 1.0 - ink;
  return uBg + mix(uC, mix(uA, uC, 0.2) * 1.5, tint) * ink;
}
