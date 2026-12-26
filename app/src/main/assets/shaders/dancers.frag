// Mannequins that dance on the beat.
vec3 J[12];

void pose(float ph, float style) {
  float b = ph * PI;
  float dip = 0.5 + 0.5 * cos(b * 2.0);          // down on the beat
  float sway = sin(b), tw = sin(b + 0.6);
  float hipY = 0.02 - 0.13 * dip;
  vec3 hip = vec3(0.12 * sway, hipY, 0.0);
  vec3 chest = hip + vec3(-0.07 * sway, 0.56 - 0.03 * dip, 0.07 * tw);
  J[0] = hip; J[1] = chest;
  J[2] = chest + vec3(0.05 * sway, 0.36, 0.05 * dip);  // head
  float up = style < 0.33 ? 1.0 : style < 0.66 ? 0.5 + 0.5 * sin(b * 0.5) : 0.25;
  for (int i = 0; i < 2; i++) {
    float s = i == 0 ? -1.0 : 1.0;
    float a = sin(b + (i == 0 ? 0.0 : PI));
    vec3 sh = chest + vec3(0.21 * s, 0.13, 0.0);
    float lift = mix(-0.5, 1.15, clamp(up + 0.35 * a, 0.0, 1.0));
    vec3 el = sh + 0.33 * normalize(vec3(s * (1.0 + 0.3 * a), lift, 0.35 + 0.3 * a));
    vec3 ha = el + 0.32 * normalize(vec3(s * (0.15 - 0.5 * a), 0.7 + lift, 0.5 - 0.5 * a));
    J[3 + i * 3] = sh; J[4 + i * 3] = el; J[5 + i * 3] = ha;
  }
}

float body(vec3 p, float ph) {
  float b = ph * PI, dip = 0.5 + 0.5 * cos(b * 2.0), sway = sin(b);
  float d = length((p - J[2]) * vec3(1.12, 0.92, 1.0)) - 0.125;
  d = smin(d, seg(p, J[2], J[1]) - 0.05, 0.05);
  d = smin(d, seg(p, J[1] + vec3(-0.15, 0.10, 0), J[1] + vec3(0.15, 0.10, 0)) - 0.085, 0.10);
  d = smin(d, seg(p, J[1] + vec3(0, 0.02, 0), J[0]) - 0.115, 0.14);
  for (int i = 0; i < 2; i++) {
    d = smin(d, seg(p, J[3 + i * 3], J[4 + i * 3]) - 0.052, 0.05);
    d = smin(d, seg(p, J[4 + i * 3], J[5 + i * 3]) - 0.042, 0.03);
    d = min(d, length(p - J[5 + i * 3]) - 0.062);
    float s = i == 0 ? -1.0 : 1.0;
    float step_ = max(0.0, s * sin(b)) * 0.16;
    vec3 h = J[0] + vec3(0.09 * s, -0.03, 0);
    vec3 f = vec3(0.19 * s, -0.98 + step_, 0.0);
    vec3 k = (h + f) * 0.5 + vec3(0.07 * s, 0.0, 0.10 + 0.20 * dip + 0.5 * step_);
    d = smin(d, seg(p, h, k) - 0.078, 0.07);
    d = smin(d, seg(p, k, f) - 0.055, 0.04);
    d = min(d, seg(p, f, f + vec3(0.02 * s, -0.02, 0.13)) - 0.048);
  }
  return d;
}

float gap;
float map(vec3 p) {
  if (gap > 0.0) { p.x -= gap * clamp(floor(p.x / gap + 0.5), -4.0, 4.0); float r = clamp(floor(p.z / 1.7 + 0.5), 0.0, 2.0); p.z -= 1.7 * r; }
  return body(p, uBeat * 0.5);
}

vec3 scene(vec2 p) {
  gap = uSeed.x < 0.45 ? 0.0 : 1.25;
  pose(uBeat * 0.5, uSeed.y);
  float an = (uSeed.z - 0.5) * 1.5 + 0.35 * sin(uBeat * PI / 16.0);
  float dist = gap > 0.0 ? 4.2 : mix(2.4, 3.3, uSeed.w);
  vec3 ro = vec3(sin(an) * dist, 0.15 - 0.5 * uSeed.w, cos(an) * dist);
  ro.z *= 1.0;
  vec3 ta = vec3(0, 0.02, 0), f = normalize(ta - ro), r = normalize(cross(f, vec3(0, 1, 0))), u = cross(r, f);
  vec3 rd = normalize(p.x * r + p.y * u + 1.9 * f);
  if (gap > 0.0) { ro.z = abs(ro.z); }
  float t = 1.0, d = 0.0, near = 1.0;
  bool hit = false;
  for (int i = 0; i < 64; i++) {
    vec3 q = ro + rd * t;
    q.z = gap > 0.0 ? -q.z : q.z;
    d = map(q);
    near = min(near, d / t);
    if (d < 0.0015 * t) { hit = true; break; }
    t += d * 0.9;
    if (t > 12.0) break;
  }
  // Room: a floor grid and a hot backdrop
  vec3 col = mix(uB, uA, 0.5) * 0.10 * exp(-abs(p.y + 0.1) * 1.3);
  col += uA * exp(-dot(p, p) * 1.1) * (0.10 + 0.40 * uKick);
  float fl = (-1.04 - ro.y) / rd.y;
  if (fl > 0.0 && (!hit || fl < t)) {
    vec3 q = ro + rd * fl;
    vec2 g = q.xz * 1.6, w = fwidth(g);
    vec2 c = floor(g);
    float on = pulse(fract(uBeat + 0.5 * hash(c)), 2.0) * step(0.45, hash(c + floor(uBeat) * 3.0));
    vec2 e = abs(fract(g) - 0.5);
    float tile = smoothstep(0.47, 0.47 - max(w.x, w.y), max(e.x, e.y));
    col = mix(uA, uB, hash(c + 5.0)) * tile * (0.05 + 1.1 * on) * exp(-fl * 0.22);
    hit = false;
  }
  if (hit) {
    vec3 q = ro + rd * t;
    q.z = gap > 0.0 ? -q.z : q.z;
    vec2 e = vec2(0.002, 0);
    vec3 n = normalize(vec3(map(q + e.xyy) - d, map(q + e.yxy) - d, map(q + e.yyx) - d));
    if (gap > 0.0) n.z = -n.z;
    float side = dot(n, normalize(vec3(-1.0, 0.35, 0.25))), other = dot(n, normalize(vec3(1.0, 0.1, -0.1)));
    float fres = pow(1.0 + dot(n, rd), 3.0);
    col = uA * (0.03 + 1.2 * max(0.0, side)) + uB * 0.9 * max(0.0, other) + mix(uA, uC, 0.6) * fres * (0.6 + 1.1 * uKick);
    col *= exp(-max(0.0, t - 3.0) * 0.18);
  } else col += uA * smoothstep(0.02, 0.0, near) * 0.35;
  return uBg + col;
}
