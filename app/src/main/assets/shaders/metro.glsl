// The air over Manhattan: what the sky, the haze and the street lights look like from anywhere.
uniform vec3 uEye;
vec3 warm() { return vec3(1.0, 0.62, 0.32); }
vec3 skyglow(vec3 d) {
  float up = max(d.y, 0.0);
  // The last blue of the evening above, the city's own light along the horizon
  vec3 c = (uB * 0.030 + vec3(0.002, 0.004, 0.009)) * (0.30 + 0.70 * exp(-up * 3.0)) + mix(uA, warm(), 0.45) * 0.11 * exp(-up * 11.0) * (0.75 + 0.5 * uKick);
  return c;
}
float haze(float far, float y) { float h = 0.5 * (uEye.y + y); float k = far / 4300.0; return 1.0 - exp(-far * 0.00030 * exp(-max(h, 0.0) * 0.0022) - k * k * k); }
vec3 air(vec3 pos) { vec3 d = pos - uEye; float far = length(d); d /= far; return skyglow(vec3(d.x, abs(d.y) * 0.6, d.z)) * mix(0.45, 1.0, smoothstep(1800.0, 5200.0, far)); }
