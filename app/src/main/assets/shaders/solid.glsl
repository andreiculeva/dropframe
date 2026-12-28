// Worlds made of solid blocks. Each world says where its blocks are (place), where the camera is
// (camera) and what a surface looks like (surface). No models: every block is worked out on the spot.
uniform vec2 uView;            // how far the picture reaches from the middle: a little more than the frame, less when the camera is close
const float NEAR = 0.05, FAR = 160.0;

#ifdef VERT
void place(int id, out vec3 at, out vec3 size, out mat3 turn, out vec4 info);
void camera(out vec3 eye, out vec3 to, out float roll, out float lens);
out vec3 vPos, vLocal;
flat out vec3 vSize, vNormal, vFace, vEye;
flat out vec4 vInfo;
flat out float vTaper;
float taper = 1.0;             // set by place(): how wide the top of a block is, 0 for a point

void main() {
  int v = gl_VertexID % 36, face = v / 6, axis = face / 2, k = v % 6;
  float s = float(face % 2) * 2.0 - 1.0;
  vec2 c = vec2(k == 1 || k == 2 || k == 4 ? 1.0 : -1.0, k == 2 || k == 4 || k == 5 ? 1.0 : -1.0);
  if (s < 0.0) c = c.yx;
  vec3 n = axis == 0 ? vec3(s, 0, 0) : axis == 1 ? vec3(0, s, 0) : vec3(0, 0, s);
  vec3 q = axis == 0 ? vec3(s, c) : axis == 1 ? vec3(c.y, s, c.x) : vec3(c, s);
  vec3 at, size, eye, to; mat3 turn; vec4 info; float roll, lens;
  place(gl_InstanceID, at, size, turn, info);
  camera(eye, to, roll, lens);
  vLocal = q * size * vec3(q.y > 0.0 ? taper : 1.0, 1.0, q.y > 0.0 ? taper : 1.0);
  if (axis != 1) n = normalize(n + vec3(0.0, (1.0 - taper) * (axis == 0 ? size.x : size.z) * 0.5 / max(size.y, 1e-4), 0.0));
  vTaper = taper;
  vPos = at + turn * vLocal;
  vSize = size; vFace = vec3(axis == 0, axis == 1, axis == 2); vNormal = turn * n; vEye = eye; vInfo = info;
  vec3 f = normalize(to - eye), r = normalize(cross(f, abs(f.y) > 0.995 ? vec3(0, 0, 1) : vec3(0, 1, 0))), u = cross(r, f);
  float cr = cos(roll), sr = sin(roll);
  vec3 d = vPos - eye;
  vec2 xy = vec2(dot(d, r * cr + u * sr), dot(d, u * cr - r * sr)) * lens;
  float z = dot(d, f);
  gl_Position = size.x <= 0.0 ? vec4(2.0, 2.0, 2.0, 1.0) : vec4(xy / uView, (z * (FAR + NEAR) - 2.0 * FAR * NEAR) / (FAR - NEAR), z);
}
#else
in vec3 vPos, vLocal;
flat in vec3 vSize, vNormal, vFace, vEye;
flat in vec4 vInfo;
flat in float vTaper;
out vec4 oCol;
vec3 surface(vec3 pos, vec3 n, vec3 eye, float far);

// The two directions along this face, from -size to size
vec2 along() { return vFace.x > 0.5 ? vLocal.zy : vFace.y > 0.5 ? vLocal.xz : vLocal.xy; }
vec2 extent() {
  float w = mix(1.0, vTaper, clamp(vLocal.y / max(vSize.y, 1e-4) * 0.5 + 0.5, 0.0, 1.0));
  return vFace.x > 0.5 ? vec2(vSize.z * w, vSize.y) : vFace.y > 0.5 ? vSize.xz * w : vec2(vSize.x * w, vSize.y);
}
// A line along the edges, never thinner than a pixel
float edges(float w) {
  vec2 d = extent() - abs(along()), a = fwidth(along()) * 0.9 + 1e-5;
  vec2 hi = max(vec2(w), a) + a, lo = max(vec2(w), a) - a * 0.3, l = clamp((hi - d) / (hi - lo), 0.0, 1.0) * min(vec2(1.0), vec2(0.3) + w / a);
  return max(l.x, l.y);
}
// Polished metal: a dark body that mirrors a studio of light strips
vec3 metal(vec3 n, vec3 v, vec3 lo, vec3 hi) {
  vec3 r = reflect(-v, n);
  float strip = smoothstep(0.55, 0.95, sin(r.y * 5.0 + r.x * 2.0) * 0.5 + 0.5) + 0.8 * smoothstep(0.90, 0.99, abs(r.x));
  float f = 0.12 + 0.88 * pow(1.0 - max(dot(n, v), 0.0), 4.0);
  return mix(lo, hi, 0.5 + 0.5 * r.y) * (0.10 + strip) * f;
}
void main() {
  vec3 c = surface(vPos, normalize(vNormal), vEye, length(vPos - vEye));
  oCol = vec4(sqrt(clamp(c, 0.0, 4.0) * 0.25), 1.0);
}
#endif
