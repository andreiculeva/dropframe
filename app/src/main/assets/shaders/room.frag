// Inside a room whose walls, floor and ceiling are tiles of light. The camera looks around it.
vec3 tile(vec2 g, vec2 id, float seen, float aw, float far) {
  float f, n = pose(4.0, f), k = snap(f * 0.8);
  // Waves run over the room from a point that moves every bar
  vec2 from = (vec2(dice(n, 2.0), dice(n, 3.0)) - 0.5) * 14.0;
  float way = length(id - from) * 0.16 + hash(id) * 0.10, on = fract(uBeat * 0.5 - way);
  float d = sq(g), hit = exp(-3.2 * on);
  float size = mix(0.10, 0.36, smoothstep(0.0, 0.22, on) * smoothstep(1.0, 0.5, on));
  float a = aw * 1.2 + 0.004, w = 0.058;
  float outer = smoothstep(w + a, w - a, abs(d - 0.36)) , inner = smoothstep(w * 0.9 + a, w * 0.9 - a, abs(d - size * 0.62)), core = smoothstep(0.07 + a, 0.07 - a, d);
  float check = mod(id.x + id.y, 2.0);
  // Checkerboard, full wall, or only a few tiles in the dark
  float style = dice(n, 5.0), there = style < 0.45 ? check : style < 0.8 ? 1.0 : step(0.62, hash(id + n));
  vec3 lo = mix(uB, uA, smoothstep(0.25, 0.75, fract(way * 0.5 + uBeat * 0.125))), hi = mix(lo, uC, 0.75);
  vec3 c = lo * outer * (0.40 + 1.7 * hit) + mix(uA, uC, 0.25) * inner * (0.35 + 2.3 * hit) + hi * core * hit * 2.6;
  c += lo * 0.06 * hit;
  // Far away the tiles are smaller than a pixel: use their average
  float blurred = smoothstep(0.10, 0.45, aw);
  c = mix(c, (lo * 0.35 + uA * 0.18) * (0.3 + 1.4 * hit), blurred);
  return c * there * far;
}

vec3 shootAt(vec3 ro, vec3 rd, vec3 size, out vec3 at, out vec3 n) {
  vec3 t3 = (sign(rd) * size - ro) / rd;
  float t = min(t3.x, min(t3.y, t3.z));
  at = ro + rd * t;
  n = t == t3.x ? vec3(-sign(rd.x), 0.0, 0.0) : t == t3.y ? vec3(0.0, -sign(rd.y), 0.0) : vec3(0.0, 0.0, -sign(rd.z));
  vec2 u = n.x != 0.0 ? at.zy : n.y != 0.0 ? at.xz : at.xy;
  float cs = max(abs(dot(n, rd)), 0.03), aw = pix() * t * 0.62 / cs * 0.55;
  vec2 g = u * 1.0 + 0.5;
  return tile(fract(g) - 0.5, floor(g) + n.xy * 31.0 + n.z * 17.0, t, aw, exp(-t * 0.045));
}

vec3 scene(vec2 p) {
  vec3 size = vec3(8.5, 4.0 - 0.5 * step(0.5, uSeed.x), 11.0);
  float yaw = (hop(8.0, 10.0) - 0.5) * 3.0 + uTravel * 0.035 + uSeed.y * 6.28, pitch = (hop(4.0, 11.0) - 0.5) * 0.7;
  vec3 ro = vec3((hop(8.0, 12.0) - 0.5) * 7.0, (hop(4.0, 13.0) - 0.5) * 3.0, (hop(8.0, 14.0) - 0.5) * 9.0);
  vec3 rd = normalize(vec3(p, mix(0.85, 1.35, uSeed.z)));
  rd.yz = rot(pitch) * rd.yz;
  rd.xz = rot(yaw) * rd.xz;
  rd += 1e-5;
  vec3 at, n;
  vec3 c = shootAt(ro, rd, size, at, n);
  if (n.y > 0.5) {
    // The floor is polished: the room shows in it, a little rough
    vec3 r = reflect(rd, n), a2, n2;
    r.xz += (vec2(noise(at.xz * 9.0), noise(at.xz * 9.0 + 40.0)) - 0.5) * 0.05;
    float fres = 0.10 + 0.75 * pow(1.0 - max(dot(-rd, n), 0.0), 3.0);
    c = c * 0.8 + shootAt(at + n * 0.01, normalize(r + 1e-5), size, a2, n2) * fres;
  }
  // Air near the corners glows with the walls
  vec3 e = size - abs(at);
  float corner = min(max(e.x, e.y), min(max(e.y, e.z), max(e.x, e.z)));
  c += mix(uB, uA, 0.3) * exp(-corner * 2.6) * 0.10 * (0.4 + uKick);
  return uBg + c * (1.0 + 0.5 * uKick);
}
