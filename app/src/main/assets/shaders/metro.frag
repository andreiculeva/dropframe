precision highp sampler2DArray;
uniform highp sampler2DArray uWalls;   // light behind the glass, where the glass is, how bright the stone is
uniform sampler2D uLamps;               // which windows are lit, one dot each
in vec3 vPos; in vec2 vWin; in float vSky;
flat in vec3 vN; flat in vec4 vB;
out vec4 oCol;

void main() {
  vec3 v = uEye - vPos; float far = length(v); v /= far; vec3 n = vN; float y = vPos.y, id = vB.x, tall = vB.z, r1 = hash(vec2(id, 1.0)), r2 = hash(vec2(id, 2.0)), r3 = hash(vec2(id, 3.0));
  vec3 street = mix(uA, warm(), 0.45), amb = skyglow(vec3(n.x, 0.45, n.z)) * 1.3 * vSky, c;
  float low = 0.8 * exp(-y * 0.075) + 0.22 * exp(-y * 0.018), top = smoothstep(tall - 0.16 * tall, tall, y);
  // Tall houses carry their floodlights in the party's colours
  vec3 flood = (r2 < 0.5 ? uA : uB) * step(130.0, tall) * step(0.45, r3) * top * top * (0.5 + 1.6 * uKick);
  if (vB.w > 0.5) {
    vec3 t = texture(uWalls, vec3(vWin * 0.25 + r1 * 7.0, 4.0)).rgb; float lamp = t.r;
    c = t.b * (amb * 1.6 + street * low * 0.35 + flood * 0.25 + mix(uA, warm(), 0.5) * 0.010);
    c += uA * lamp * 5.0 * step(0.5, fract(uBeat * 0.5 + r1));
  } else {
    vec2 w = vWin, cell = floor(w), f = fract(w), fw = max(fwidth(w), 1e-5); float size = max(fw.x, fw.y);
    vec3 t = texture(uWalls, vec3(w * 0.25 + floor(vec2(r1, r2) * 4.0) * 0.25, vB.y)).rgb;
    vec3 lit = texture(uLamps, (cell + 0.5 + floor(vec2(r3, r1) * 255.0)) / 256.0).rgb, far_ = textureGrad(uLamps, (w + floor(vec2(r3, r1) * 255.0)) / 256.0, dFdx(w) / 640.0, dFdy(w) / 640.0).rgb;
    lit = mix(lit, far_, smoothstep(0.35, 0.9, size)) * 1.4;
    // Homes and offices keep their own light; it only leans towards the palette
    vec3 tint = mix(vec3(1.0), mix(uA, uC, 0.55) * 1.5, 0.35 + 0.25 * step(0.6, r1)); float glass = t.g, room = t.r * 1.5;
    if (size < 0.10) {   // close enough to look in: a room behind every pane
      vec3 d = -v; vec3 tan_ = vec3(-n.z, 0.0, n.x); vec3 q = vec3(dot(d, tan_), d.y, -dot(d, n)); q.xy *= vec2(1.0 / 2.6, 1.0 / 3.7); q.z /= 5.5;
      vec2 o = f; vec3 k = vec3(q.x > 0.0 ? (1.0 - o.x) / q.x : -o.x / min(q.x, -1e-4), q.y > 0.0 ? (1.0 - o.y) / max(q.y, 1e-4) : -o.y / min(q.y, -1e-4), 1.0 / max(q.z, 1e-3)); float m = min(k.x, min(k.y, k.z)); vec3 h = vec3(o, 0.0) + q * m; float rr = hash(cell + id);
      float in_ = m == k.z ? 0.42 + 0.25 * step(abs(h.x - 0.3 - 0.4 * rr), 0.14) * step(abs(h.y - 0.55), 0.16) : m == k.y ? (q.y > 0.0 ? 0.55 + 2.6 * step(abs(fract(h.x * 2.0) - 0.5), 0.20) * step(abs(fract(h.z * 2.0) - 0.5), 0.36) : 0.16) : 0.34 * (1.0 - 0.4 * h.z);
      room = mix(room, in_ * step(0.05, t.r) * (0.35 + 0.65 * smoothstep(0.0, 0.5, t.r)) * 1.35, smoothstep(0.10, 0.03, size));
    }
    // Some houses dance: storeys light up to the height of the beat
    float dance = step(0.965, r2) * step(60.0, tall), level = tall * (0.12 + 0.88 * mix(hash(vec2(id, floor(uBeat) - 1.0)), hash(vec2(id, floor(uBeat))), snap(fract(uBeat)))), up = smoothstep(level + 2.0, level - 2.0, y);
    lit = mix(lit * tint, (0.25 + lit) * (r1 < 0.5 ? uA : uB) * (0.10 + 1.9 * up), dance);
    // Some storeys at work until late, some houses nearly empty
    lit *= 0.35 + 1.5 * r3 * r3 + 0.9 * step(0.93, hash(vec2(id, cell.y)));
    float run = exp(-0.0004 * pow(length(vPos.xz - uEye.xz) - 1500.0 * fract(uBeat * 0.125), 2.0)); lit *= 1.0 + 1.6 * run;
    vec3 body = t.b * mix(vec3(1.0), vec3(1.0, 0.86, 0.72), r2) * (vB.y == 2.0 ? 0.5 : 0.75);
    c = body * (amb + street * low * 0.62 * (0.5 + 0.5 * vSky) + flood * (0.6 + 0.5 * (1.0 - glass)) + mix(uA, warm(), 0.5) * 0.012);
    c += lit * room * 3.1;
    // The panes mirror the evening and the lights across the street
    vec3 r = reflect(-v, n); float fr = 0.045 + 0.95 * pow(1.0 - max(dot(n, v), 0.0), 5.0); vec3 mir = skyglow(r) * (0.35 + 0.65 * vSky);
    vec2 a = vec2(atan(r.z, r.x) * 14.0 + dot(vPos, vec3(-n.z, 0.0, n.x)) * 0.12, r.y * 26.0 + y * 0.22); mir += textureLod(uLamps, (a + id) / 256.0, 2.0).rgb * smoothstep(0.45, 0.05, r.y) * 0.55 * (1.0 - 0.5 * vSky);
    c += mir * fr * glass * 1.3;
    // Shops along the pavement, screens around Times Square
    float side = dot(vPos, vec3(-n.z, 0.0, n.x)), shop = smoothstep(5.4, 4.8, y); vec2 g = vec2(floor(side / 7.0), 0.0); float h = hash(g + id); vec3 sign_ = h < 0.35 ? uA : h < 0.6 ? uB : warm();
    float z0 = fract(side / 7.0), sf = smoothstep(1.2, 0.2, fwidth(side)), win = mix(0.45, smoothstep(0.06, 0.09, z0) * smoothstep(0.94, 0.91, z0) * smoothstep(0.5, 0.8, y) * smoothstep(3.5, 3.3, y) * (0.35 + 0.9 * noise(vec2(side * 1.7, y * 1.3) + id) ) , sf), board = step(3.7, y) * step(0.35, h) * mix(0.5, step(0.42, noise(vec2(side * 3.1, floor(y * 2.0) * 7.0 + h * 50.0))) , sf);
    c = mix(c, (mix(warm(), vec3(1.0, 0.95, 0.88), hash(g + id + 4.0)) * win * 0.9 + sign_ * board * 1.6 * (0.7 + 0.5 * uKick)) * step(0.22, hash(g + id + 9.0)) + body * street * 0.6, shop);
    vec2 ts = vec2(vPos.x + 380.0, vPos.z - 880.0) / vec2(230.0, 330.0); float square = smoothstep(1.0, 0.8, length(ts)) * smoothstep(52.0, 46.0, y) * step(6.5, y);
    if (square > 0.0) {
      vec2 s = vec2(side / 17.0, y / 11.0), k = floor(s), z = fract(s) - 0.5; float w0 = hash(k + id), on = step(0.40, w0) * step(max(abs(z.x), abs(z.y)), 0.46); vec2 led = fract(vec2(side, y) * 5.0) - 0.5;
      float pic = w0 < 0.6 ? step(0.5, fract(length(z) * 3.0 - uBeat)) : w0 < 0.8 ? step(0.5, fract(z.x * 3.0 + z.y * 2.0 + uBeat)) : noise(vec2(z * 7.0 + floor(uBeat * 2.0) * 3.0));
      c = mix(c, mix(w0 < 0.7 ? uA : uB, uC, 0.25) * (0.25 + 2.3 * pic) * mix(0.75, 1.0 - dot(led, led) * 1.6, smoothstep(1.0, 0.3, fwidth(side) * 5.0)), square * on);
    }
  }
  float f = haze(far, y); c *= 1.0 + 0.25 * smoothstep(120.0, 420.0, uEye.y); c = mix(c, air(vPos), f);
  oCol = vec4(sqrt(clamp(c, 0.0, 4.0) * 0.25), 1.0);
}
