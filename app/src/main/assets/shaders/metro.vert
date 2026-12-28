// Manhattan. Corners come in tenths of a metre; x runs across the avenues, z up them, y is height.
layout(location = 0) in vec4 aPos;     // x, y, z, building
layout(location = 1) in vec2 aWin;     // windows along the wall and storeys above the street, in 1/64
layout(location = 2) in vec4 aNorm;    // normal in 1/127, facade style
layout(location = 3) in vec4 aMore;    // how much sky this corner sees, height of the building / 2
uniform vec2 uView;
uniform vec3 uRight, uUp, uAhead;
uniform float uLensLen;
uniform float uReach;  // how far houses are drawn
uniform vec3 uShift;   // where this copy of the district stands, and how tall its houses are
out vec3 vPos; out vec2 vWin; out float vSky;
flat out vec3 vN; flat out vec4 vB;    // building number, style, height, roof or wall
void main() {
  vPos = aPos.xyz * 0.1; vPos.xz += uShift.xy; vWin = aWin / 64.0;
  // Far away the houses rise out of the haze instead of appearing all at once
  float grow = uShift.z * smoothstep(uReach - 180.0, uReach - 980.0, length(vPos.xz - uEye.xz)); vPos.y *= grow; if (aNorm.w < 3.5) vWin.y *= uShift.z; vSky = aMore.x; vN = aNorm.xyz / 127.0;
  vB = vec4(aPos.w < 0.0 ? aPos.w + 65536.0 : aPos.w, mod(aNorm.w, 4.0), aMore.y * 510.0 * uShift.z, step(3.5, aNorm.w));
  vec3 d = vPos - uEye; float z = dot(d, uAhead);
  gl_Position = vec4(vec2(dot(d, uRight), dot(d, uUp)) * uLensLen / uView, (z * 8002.0 - 32000.0) / 7998.0, z);
}
