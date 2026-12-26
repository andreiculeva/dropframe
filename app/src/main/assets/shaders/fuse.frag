// Two scenes made into one picture.
uniform vec2 uRes;
uniform sampler2D uFrom, uTo;
uniform int uKind;
uniform float uRand, uBeat;
uniform vec3 uGlowCol;
out vec4 oCol;
vec3 dec(vec3 e) { return e * e * 4.0; }
vec3 enc(vec3 c) { return sqrt(clamp(c, 0.0, 4.0) * 0.25); }
float luma(vec3 c) { return dot(c, vec3(0.3, 0.6, 0.1)); }
void main() {
  vec2 uv = gl_FragCoord.xy / uRes, asp = vec2(uRes.x / uRes.y, 1.0);
  float px = 1.0 / min(uRes.x, uRes.y);
  vec3 a = dec(texture(uFrom, uv).rgb), b = dec(texture(uTo, uv).rgb), c;
  if (uKind == 1) {                        // the second scene shows through the bright parts of the first
    float l = sqrt(luma(a) / (1.0 + luma(a)));
    float k = smoothstep(0.30, 0.42, l);
    c = mix(a * 0.6, b * 1.15, k) + uGlowCol * smoothstep(0.05, 0.0, abs(l - 0.36)) * 0.10;
  } else if (uKind == 2) {                 // the first scene seen through glass shaped like the second
    vec2 e = vec2(6.0 * px, 0.0);
    float x = luma(texture(uTo, uv + e.xy / asp).rgb) - luma(texture(uTo, uv - e.xy / asp).rgb);
    float y = luma(texture(uTo, uv + e.yx).rgb) - luma(texture(uTo, uv - e.yx).rgb);
    vec2 g = vec2(x, y); float m = length(g);
    vec2 u = uv + g * 0.34 / asp;
    c = dec(texture(uFrom, 1.0 - abs(1.0 - abs(u))).rgb) * (0.85 + 0.6 * m) + b * 0.10 + uGlowCol * pow(max(0.0, dot(normalize(vec3(-g * 5.0, 1.0)), normalize(vec3(-0.5, 0.6, 0.7)))), 26.0) * m * 0.9;
  } else if (uKind == 3) {                 // a big shape cut out of one, filled with the other
    vec2 p = (uv * 2.0 - 1.0) * uRes / min(uRes.x, uRes.y);
    float t = floor(uRand * 4.0), ang = uRand * 9.0 + 0.10 * uBeat, r = length(p);
    vec2 q = mat2(cos(ang), sin(ang), -sin(ang), cos(ang)) * p;
    float an = mod(atan(q.x, q.y) + 1.0472, 2.0944) - 1.0472;
    float d = t < 1.0 ? r - 0.66 : t < 2.0 ? max(abs(q.x), abs(q.y)) - 0.56 : t < 3.0 ? r * cos(an) - 0.38 : abs(q.y) - 0.36;
    float w = 2.5 * px;
    c = mix(b, a * 0.75, smoothstep(-w, w, d)) + uGlowCol * smoothstep(0.010 + w, 0.010, abs(d)) * 0.9;
  } else {                                 // double exposure
    vec3 x = a / (1.0 + a), y = b / (1.0 + b);
    vec3 s = 1.0 - (1.0 - x) * (1.0 - y * 0.85);
    s = mix(s, abs(x - y) * 1.3, 0.55);
    c = s / max(1.0 - s, 0.08);
  }
  oCol = vec4(enc(c), 1.0);
}
