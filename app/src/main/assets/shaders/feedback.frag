// Compression-style smearing: blocks refuse to update and drag the old picture along.
uniform vec2 uRes;
uniform sampler2D uCur, uPrev;
uniform float uSmear, uTime, uT;
out vec4 oCol;

float hash(ivec2 v) {
  uvec2 q = uvec2(v) * uvec2(1597334677u, 3812015801u);
  uint n = q.x ^ q.y;
  n = (n ^ (n >> 15)) * 2246822519u;
  n = (n ^ (n >> 13)) * 3266489917u;
  return float((n ^ (n >> 16)) >> 8) / 16777216.0;
}
float luma(vec3 c) { return dot(c, vec3(0.3, 0.6, 0.1)); }

void main() {
  vec2 uv = gl_FragCoord.xy / uRes;
  vec3 cur = texture(uCur, uv).rgb;
  if (uSmear < 0.004) { oCol = vec4(cur, 1.0); return; }
  float block = floor(min(uRes.x, uRes.y) / 45.0);
  ivec2 id = ivec2(gl_FragCoord.xy / block);
  ivec2 big = id / 4;
  vec2 mid = (vec2(id) + 0.5) * block / uRes;
  // Motion comes from the brightness slope of the new picture at the block centre
  vec2 e = 2.0 * block / uRes;
  float l = luma(texture(uCur, mid - vec2(e.x, 0)).rgb), r = luma(texture(uCur, mid + vec2(e.x, 0)).rgb);
  float d = luma(texture(uCur, mid - vec2(0, e.y)).rgb), u = luma(texture(uCur, mid + vec2(0, e.y)).rgb);
  vec2 move = vec2(r - l, u - d) * 0.045;
  move += (vec2(hash(big + 5), hash(big + 91)) - 0.5) * 0.012;
  move.x *= uRes.y / uRes.x;
  vec3 old = texture(uPrev, uv + move * uSmear * 1.6).rgb;
  float stick = mix(hash(id + 17), hash(big + 43), 0.6);
  float keep = smoothstep(stick - 0.30, stick + 0.30, uSmear * 1.25);
  keep *= 0.55 + 0.42 * min(1.0, uSmear * 1.6);
  oCol = vec4(mix(cur, old, keep), 1.0);
}
