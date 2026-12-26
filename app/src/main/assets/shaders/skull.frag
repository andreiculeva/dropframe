// A skull that nods and snaps its jaw on the beat.
float jaw;
float map(vec3 p) {
  vec3 q = vec3(abs(p.x), p.y, p.z);
  float d = length((p - vec3(0, 0.30, -0.12)) / vec3(0.72, 0.68, 0.84)) - 1.0;
  d *= 0.66;
  d = smin(d, box(p - vec3(0, -0.12, 0.30), vec3(0.26, 0.26, 0.20)) - 0.12, 0.28);          // face
  d = smin(d, seg(q, vec3(0.30, -0.06, 0.52), vec3(0.60, 0.00, 0.02)) - 0.075, 0.10);       // cheekbone
  d = smin(d, seg(q, vec3(0.10, 0.22, 0.66), vec3(0.42, 0.24, 0.52)) - 0.065, 0.10);        // brow
  d = smin(d, box(p - vec3(0, -0.42, 0.44), vec3(0.17, 0.09, 0.10)) - 0.05, 0.10);          // upper jaw
  float eye = length((q - vec3(0.265, 0.04, 0.70)) / vec3(1.05, 0.95, 1.4)) - 0.185;
  d = max(d, -eye);
  d = max(d, -(length((q - vec3(0.055, -0.20, 0.72)) / vec3(0.62, 1.25, 1.6)) - 0.095));    // nose
  d = max(d, -(length((q - vec3(0.62, -0.26, 0.20)) / vec3(1.0, 1.0, 1.6)) - 0.17));        // temple hollow
  // Teeth
  float ang = atan(p.x, p.z + 0.02), rr = length(vec2(p.x, p.z + 0.02));
  float k = 0.165, c = (fract(ang / k) - 0.5) * k * rr;
  float mask = abs(ang) - 0.62;
  float up = max(box(vec3(c, p.y + 0.535, rr - 0.585), vec3(0.034, 0.055, 0.028)) - 0.014, mask * 0.5);
  d = min(d, up);
  // Lower jaw swings from a hinge near the ears
  vec3 j = p - vec3(0, -0.10, 0.02);
  j.yz = rot(-jaw) * j.yz;
  j += vec3(0, -0.10, 0.02);
  vec3 aj = vec3(abs(j.x), j.y, j.z);
  float m = seg(aj, vec3(0.50, -0.14, 0.02), vec3(0.44, -0.62, 0.12)) - 0.065;
  m = smin(m, seg(aj, vec3(0.44, -0.62, 0.12), vec3(0.12, -0.82, 0.52)) - 0.085, 0.10);
  m = smin(m, length((j - vec3(0, -0.82, 0.54)) / vec3(1.5, 0.9, 0.9)) - 0.11, 0.08);
  float an2 = atan(j.x, j.z + 0.02), r2 = length(vec2(j.x, j.z + 0.02)), c2 = (fract(an2 / k + 0.5) - 0.5) * k * r2;
  m = min(m, max(box(vec3(c2, j.y + 0.665, r2 - 0.555), vec3(0.032, 0.060, 0.026)) - 0.013, (abs(an2) - 0.60) * 0.5));
  return min(d, m);
}

vec3 scene(vec2 p) {
  jaw = 0.05 + 0.30 * uKick + 0.08 * uMid;
  float nod = 0.12 * uKick;
  vec2 full = vec2(1.0);
  float many = step(0.7, uSeed.x);
  float flip = 1.0;
  if (many > 0.5) { p *= 1.9; float id = floor(p.x / 1.9 + 0.5); p.x -= id * 1.9; flip = mod(id, 2.0) < 1.0 ? 1.0 : -1.0; float iy = floor(p.y / 2.1 + 0.5); p.y -= iy * 2.1; flip *= mod(iy, 2.0) < 1.0 ? 1.0 : -1.0; }
  float yaw = ((uSeed.y - 0.5) * 1.5 + 0.5 * sin(uBeat * PI / 8.0)) * flip;
  vec3 ro = vec3(0, -0.12, 4.0), rd = normalize(vec3(p * vec2(1.0, 1.0), -3.1));
  ro.yz = rot(-nod - 0.08) * ro.yz; rd.yz = rot(-nod - 0.08) * rd.yz;
  ro.xz = rot(yaw) * ro.xz; rd.xz = rot(yaw) * rd.xz;
  float t = 2.6, d = 1.0;
  bool hit = false;
  for (int i = 0; i < 72; i++) { d = map(ro + rd * t); if (d < 0.0015) { hit = true; break; } t += d * 0.8; if (t > 6.0) break; }
  vec3 col = uB * 0.10 * exp(-dot(p, p) * 0.8) + uA * exp(-length(p) * 2.2) * (0.05 + 0.35 * uKick);
  if (hit) {
    vec3 q = ro + rd * t;
    vec2 e = vec2(0.003, 0);
    vec3 n = normalize(vec3(map(q + e.xyy) - d, map(q + e.yxy) - d, map(q + e.yyx) - d));
    float ao = clamp(map(q + n * 0.16) / 0.16, 0.0, 1.0) * clamp(0.3 + map(q + n * 0.4) / 0.5, 0.0, 1.0);
    vec3 v = -rd;
    vec3 l1 = normalize(vec3(-0.8, 0.9, 0.7)), l2 = normalize(vec3(1.0, -0.2, 0.1));
    l1.xz = rot(yaw) * l1.xz; l2.xz = rot(yaw) * l2.xz;
    vec3 bone = mix(uC, uA, 0.18);
    col = bone * (0.04 + 0.85 * max(0.0, dot(n, l1))) * ao;
    col += uA * 1.1 * max(0.0, dot(n, l2)) * ao;
    col += uB * pow(1.0 - max(0.0, dot(n, v)), 3.0) * 0.8 * (0.4 + ao);
    col += uC * pow(max(0.0, dot(reflect(-l1, n), v)), 24.0) * 0.35 * ao;
    vec3 s = vec3(abs(q.x), q.y, q.z);
    float inEye = smoothstep(0.24, 0.05, length(s - vec3(0.265, 0.04, 0.52)));
    col += uA * inEye * (0.15 + 2.2 * uKick);
  }
  return uBg + col;
}
