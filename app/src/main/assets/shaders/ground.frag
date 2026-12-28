// The streets: asphalt that shines after the rain, cars in both colours, light from the shops.
uniform sampler2D uStreets;   // sky, which way the street runs, how far from its middle
in vec3 vPos;
out vec4 oCol;
void main() {
  vec3 v = uEye - vPos; float far = length(v); v /= far;
  // The map repeats: a river on both sides, and the next district beyond it
  const vec2 AREA = vec2(3560.0, 3700.0); vec2 a = vPos.xz, home = floor((a - vec2(-1780.0, -1200.0)) / AREA); a -= home * AREA; vec2 u = (a - vec2(-1600.0, -1200.0)) / vec2(3200.0, 3700.0);
  vec3 street = mix(uA, warm(), 0.45), c = vec3(0.0); float px = fwidth(vPos.x) + fwidth(vPos.z);
  if (u.x > 0.0 && u.x < 1.0 && u.y > 0.0 && u.y < 1.0) {
    vec4 t = texture(uStreets, u); float kind = texelFetch(uStreets, ivec2(u * vec2(textureSize(uStreets, 0))), 0).g, off = (t.r * 255.0 - 128.0) * 0.25; bool ave = kind > 0.75, crossing = kind > 0.6 && !ave, st = kind > 0.4 && kind < 0.6;
    float s = ave ? vPos.z : vPos.x, o = off, road = ave ? 9.5 : 4.6, line = floor((ave ? vPos.x : vPos.z) / 40.0), way = hash(vec2(line, ave ? 3.0 : 5.0)) < 0.5 ? -1.0 : 1.0;
    float dry = 0.05 + 0.02 * noise(vPos.xz * 0.7) + 0.03 * smoothstep(road, road + 0.6, abs(o));
    c = dry * (street * 2.6 + skyglow(vec3(0.0, 1.0, 0.0)) * 3.0 * t.b);
    // The wet road stretches every light towards the eye
    float wet = 0.05 + 0.9 * pow(1.0 - max(v.y, 0.0), 4.0); c += street * wet * (0.20 + 0.45 * noise(vec2(s * 0.05, o * 0.8))) * (0.8 + 0.4 * uKick);
    if (ave || st) {
      // Lamps on both sides, one every thirty metres
      float l = abs(fract(s / 30.0) - 0.5) * 30.0, e = length(vec2(l, abs(o) - road - 1.0)); c += mix(warm(), uA, 0.35) * (0.55 / (1.0 + e * e * 0.10)) * 0.80 + warm() * 1.6 * exp(-e * e * 1.2);
      float shop = smoothstep(road + 1.0, road + 4.5, abs(o)); float h = hash(vec2(floor(s / 9.0), line + step(0.0, o) * 50.0)); c += (h < 0.4 ? uA : h < 0.65 ? uB : warm()) * shop * 0.55 * (0.6 + 0.6 * uKick) * (0.5 + 0.8 * noise(vec2(s * 0.4, o)));
      // Cars: two lamps each, white ahead, red behind
      float lanes = ave ? 4.0 : 1.0, lw = ave ? 4.2 : 6.0, k = floor(o / lw + lanes * 0.5); 
      if (abs(o) < road) for (int j = 0; j < 2; j++) {
        float m = float(j), gap = 17.0 + 6.0 * hash(vec2(k, line)), run = s - way * (uTravel * 9.0 + uBeat * 5.0) * (0.75 + 0.5 * hash(vec2(k + 7.0, line))) + m * gap * 0.5, id = floor(run / gap), here = step(hash(vec2(id, k * 9.0 + line * 3.0 + m * 77.0)), ave ? 0.62 : 0.30);
        float along = (fract(run / gap) - 0.5) * gap, side = o - (k - lanes * 0.5 + 0.5) * lw, r = 0.22 + px * 0.55; float d = length(vec2(along, abs(side) - 0.72));
        vec3 dir = (ave ? vec3(0, 0, 1) : vec3(1, 0, 0)) * way; float toward = dot(dir, v); vec3 lamp = toward > 0.0 ? vec3(1.0, 0.95, 0.85) * 3.4 : mix(vec3(1.0, 0.06, 0.03), uA, 0.25) * 2.2;
        c += lamp * here * exp(-d * d / (r * r)) * min(1.0, 0.36 / r) + lamp * here * 0.10 * exp(-length(vec2(along * 0.22 - way * 1.6 * sign(toward), side)) * 1.1);
        // Its light on the wet road, drawn out
        c += lamp * here * wet * 0.35 * exp(-abs(side) * 1.4) * exp(-abs(along) * 0.18);
      }
      c += vec3(0.5) * dry * step(abs(fract(o / lw + lanes * 0.5) - 0.5), 0.02) * 0.0;
    } else if (crossing) {
      // Where two streets meet: signals changing from green to red, light from all four corners
      vec2 z = abs(fract(vPos.xz * 0.9) - 0.5); float go = step(0.5, fract(uBeat * 0.125 + hash(floor(vPos.xz / 60.0)))), q = noise(vPos.xz * 0.35);
      c += street * (0.16 + 0.30 * q) + mix(warm(), mix(vec3(1.0, 0.08, 0.04), vec3(0.05, 1.0, 0.45), go), 0.30) * 0.30 * q * q + vec3(0.10) * step(z.x, 0.22) * smoothstep(0.35, 0.05, px);
    } else {
      // Squares and parks: treetops, and paths with a lamp here and there
      float tree = noise(vPos.xz * 0.16) * noise(vPos.xz * 0.45 + 9.0); vec2 g = vPos.xz / 23.0, k = floor(g), q = fract(g) - 0.5 - (vec2(hash(k), hash(k + 50.0)) - 0.5) * 0.7; float r = dot(q, q) * 529.0;
      c = c * 0.22 + street * 0.030 * tree + warm() * step(0.35, hash(k + 9.0)) * (1.1 * exp(-r * 1.2) + 0.10 / (1.0 + r * 0.12));
    }
    c *= 0.55 + 0.45 * t.b;
    // Beyond the last houses that are drawn, their windows remain as a carpet of lights
    if (kind < 0.1) { vec2 g = vPos.xz / 15.0, k = floor(g), q = fract(g) - 0.5; float h = hash(k), r = 0.16 + px / 15.0; c = (h < 0.86 ? warm() : h < 0.93 ? uA : uB) * step(0.40, h) * 1.7 * exp(-dot(q, q) / (r * r)) * min(1.0, 0.05 / (r * r)) * smoothstep(3000.0, 3900.0, far); }
  } else {
    // The river: dark water that draws out the lights of both banks
    float shore = abs(a.x) - 1600.0, near_ = exp(-shore / 70.0), wave = noise(vec2(a.y * 0.11, shore * 0.020 + uBeat * 0.03)), lampy = noise(vec2(a.y * 0.045 + 40.0, 3.0));
    c = skyglow(reflect(-v, vec3(0, 1, 0))) * (0.7 + 0.5 * wave) + mix(warm(), hash(vec2(floor(a.y / 40.0), 2.0)) < 0.3 ? uA : warm(), 0.6) * near_ * smoothstep(0.35, 0.9, lampy) * (0.25 + 0.9 * wave) * 0.55;
    c += warm() * 0.9 * exp(-shore * shore * 0.02) * smoothstep(0.30, 0.0, abs(fract(a.y / 28.0) - 0.5) - 0.06);
  }
  // From above the streets are rivers of light
  c *= 1.0 + 1.1 * smoothstep(120.0, 420.0, uEye.y) - 0.6 * smoothstep(550.0, 900.0, uEye.y);
  c = mix(c, air(vPos), haze(far, 0.0));
  oCol = vec4(sqrt(clamp(c, 0.0, 4.0) * 0.25), 1.0);
}
