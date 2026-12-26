// Shared by every scene. Scenes return linear light, 0 to about 4.
// Coordinates: p is centred, and the short side of the frame spans -1 to 1.
uniform vec2 uRes;
uniform float uT;        // beats since this scene was cut in
uniform float uBeat;     // beats since the start of the track
uniform float uTravel;   // distance covered, pushed forward by kicks
uniform float uKick, uBass, uMid, uHigh, uHat, uEnergy, uBuild, uDrop;
uniform float uZoom;
uniform vec2 uShake;
uniform vec4 uSeed;      // four random numbers, new for every cut
uniform vec3 uBg, uA, uB, uC; // background, main, second, highlight
out vec4 oCol;

const float PI = 3.14159265;

float hash(ivec2 v) {
  uvec2 q = uvec2(v) * uvec2(1597334677u, 3812015801u);
  uint n = q.x ^ q.y;
  n = (n ^ (n >> 15)) * 2246822519u;
  n = (n ^ (n >> 13)) * 3266489917u;
  return float((n ^ (n >> 16)) >> 8) / 16777216.0;
}
float hash(vec2 v) { return hash(ivec2(floor(v))); }
float hash(float v) { return hash(ivec2(int(floor(v)), 7)); }

float noise(vec2 p) {
  vec2 i = floor(p), f = p - i;
  f = f * f * (3.0 - 2.0 * f);
  return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x),
             mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}
mat2 rot(float a) { float c = cos(a), s = sin(a); return mat2(c, s, -s, c); }

// Counts beats in smooth strides: rests, then glides to the next number, fastest right on the beat
float stepBeat(float every) {
  float len = 0.62 * pow(every, 0.8);            // length of the glide, in beats
  float b = (uBeat + len * 0.5) / every;
  return floor(b) + smoothstep(0.0, 1.0, fract(b) * every / len);
}
// Progress of a change that starts on the beat
float glide(float f) { return smoothstep(0.0, 0.55, f); }
// A hit that rises quickly instead of instantly, then fades at the given rate
float pulse(float f, float rate) { return smoothstep(0.0, 0.16, f) * exp(-rate * f) * (1.0 + 0.1 * rate); }

vec3 enc(vec3 c) { return sqrt(clamp(c, 0.0, 4.0) * 0.25); }

vec3 scene(vec2 p);

void main() {
  vec2 p = (gl_FragCoord.xy * 2.0 - uRes) / min(uRes.x, uRes.y);
  p = p / uZoom + uShake;
  oCol = vec4(enc(scene(p)), 1.0);
}
