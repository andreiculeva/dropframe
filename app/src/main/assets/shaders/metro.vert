// Manhattan. Corners come in tenths of a metre; x runs across the avenues, z up them, y is height.
layout(location = 0) in vec4 aPos;     // x, y, z, building
layout(location = 1) in vec2 aWin;     // windows along the wall and storeys above the street, in 1/64
layout(location = 2) in vec4 aNorm;    // normal in 1/127, facade style
layout(location = 3) in vec4 aMore;    // how much sky this corner sees, height of the building / 2
uniform vec2 uView;
uniform vec3 uRight, uUp, uAhead;
uniform float uLensLen;
out vec3 vPos; out vec2 vWin; out float vSky;
flat out vec3 vN; flat out vec4 vB;    // building number, style, height, roof or wall
void main() {
  vPos = aPos.xyz * 0.1; vWin = aWin / 64.0; vSky = aMore.x; vN = aNorm.xyz / 127.0;
  vB = vec4(aPos.w < 0.0 ? aPos.w + 65536.0 : aPos.w, mod(aNorm.w, 4.0), aMore.y * 510.0, step(3.5, aNorm.w));
  vec3 d = vPos - uEye; float z = dot(d, uAhead);
  gl_Position = vec4(vec2(dot(d, uRight), dot(d, uUp)) * uLensLen / uView, (z * 8002.0 - 32000.0) / 7998.0, z);
}
