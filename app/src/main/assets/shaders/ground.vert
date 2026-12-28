uniform vec2 uView;
uniform vec3 uRight, uUp, uAhead;
uniform float uLensLen;
out vec3 vPos;
void main() {
  vec2 q = vec2(gl_VertexID == 1 || gl_VertexID == 2 || gl_VertexID == 4 ? 1.0 : -1.0, gl_VertexID == 2 || gl_VertexID == 4 || gl_VertexID == 5 ? 1.0 : -1.0);
  vPos = vec3(q.x * 9000.0, 0.0, q.y * 9000.0 + 600.0);
  vec3 d = vPos - uEye; float z = dot(d, uAhead);
  gl_Position = vec4(vec2(dot(d, uRight), dot(d, uUp)) * uLensLen / uView, (z * 8002.0 - 32000.0) / 7998.0, z);
}
