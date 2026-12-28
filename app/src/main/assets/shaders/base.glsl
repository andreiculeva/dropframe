// Shared by everything that draws a scene. Light is linear, 0 to about 4.
// Coordinates: p is centred, and the short side of the frame spans -1 to 1.
uniform vec2 uRes;
uniform float uT;        // beats since this scene was cut in
uniform float uBeat;     // beats since the start of the track
uniform float uTravel;   // distance covered, pushed forward by kicks
uniform float uKick, uBass, uMid, uHigh, uHat, uEnergy, uBuild, uDrop;
uniform float uZoom;     // the kick's push, about 1
uniform float uPull;     // how close the camera is for the whole view, 1 or more; it moves slowly
uniform float uAge;      // 0 to 1 through this view
uniform float uGone;     // distance covered since this view began
uniform float uHold;     // how much longer a scene's own camera rests, see hop(); 100 for the whole view
uniform vec2 uShake;
uniform vec4 uSeed;      // four random numbers, new for every cut
uniform vec3 uBg, uA, uB, uC; // background, main, second, highlight

// GLSL leaves smoothstep undefined when the first edge is larger. The scenes use that order a lot,
// so spell it out: this version works both ways on every chip.
float ease_(float a, float b, float x) { float w = b - a; if (abs(w) < 1e-7) return x < a ? 0.0 : 1.0; float t = clamp((x - a) / w, 0.0, 1.0); return t * t * (3.0 - 2.0 * t); }
#define smoothstep ease_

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
  ivec2 k = ivec2(i);
  return mix(mix(hash(k), hash(k + ivec2(1, 0)), f.x),
             mix(hash(k + ivec2(0, 1)), hash(k + ivec2(1, 1)), f.x), f.y);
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

// The same easing for any clock, for things that move on their own rhythm
float stride(float x) { return floor(x) + smoothstep(0.0, 1.0, fract(x) * 1.7); }

// ---- Choreography. Things hold a pose, snap to the next one on the beat, and hold again. ----
// Lands fast and settles softly: 0 at the start of the beat, 1 soon after
float snap(float f) { f = clamp(f, 0.0, 1.0); return 1.0 - exp2(-10.0 * f) * (1.0 - f); }
// Leaves softly and arrives fast, for things that shoot out of the frame
float shoot(float f) { f = clamp(f, 0.0, 1.0); return exp2(8.0 * (f - 1.0)) * f; }
// The number of the current pose and how far into it we are, in beats
float pose(float every, out float into) { float b = uBeat / every, n = floor(b); into = (b - n) * every; return n; }
// A random value that belongs to pose n of voice k in this shot
float dice(float n, float k) { return hash(ivec2(int(n) * 7 + int(k) * 131, int(uSeed.w * 8191.0) + int(k))); }
// A random value that jumps to a new one every so many beats, moving there in a snap. From a bar
// upwards it is what cameras use, and those rest longer the longer the scenes stay (uHold).
float hop(float every, float k) {
  float f, fast = 1.6;
  if (every > 3.9 && uHold > 1.5) { if (uHold > 99.0) return dice(0.0, k); every *= uHold; fast = 0.6; }
  float n = pose(every, f); return mix(dice(n - 1.0, k), dice(n, k), snap(f * fast));
}
// The same as a turn that keeps adding up: a whole number of steps, snapped
float ticks(float every) { float f, n = pose(every, f); return n + snap(f * 1.6) - 1.0; }
// Bright on the beat, dark before the next
float blink(float every, float rate) { float f; pose(every, f); return exp(-rate * f); }

float hash(ivec3 v) { return hash(ivec2(v.x + v.z * 1619, v.y + v.z * 31337)); }
float noise(vec3 p) {
  vec3 i = floor(p), f = p - i;
  f = f * f * (3.0 - 2.0 * f);
  ivec3 k = ivec3(i);
  float a = mix(mix(hash(k), hash(k + ivec3(1, 0, 0)), f.x), mix(hash(k + ivec3(0, 1, 0)), hash(k + ivec3(1, 1, 0)), f.x), f.y);
  float b = mix(mix(hash(k + ivec3(0, 0, 1)), hash(k + ivec3(1, 0, 1)), f.x), mix(hash(k + ivec3(0, 1, 1)), hash(k + ivec3(1, 1, 1)), f.x), f.y);
  return mix(a, b, f.z);
}
float fbm(vec2 p) {
  float v = 0.0, a = 0.5;
  for (int i = 0; i < 5; i++) { v += a * noise(p); p = mat2(1.6, 1.2, -1.2, 1.6) * p + 3.1; a *= 0.5; }
  return v;
}

float smin(float a, float b, float k) { float h = max(k - abs(a - b), 0.0) / k; return min(a, b) - h * h * k * 0.25; }
float seg(vec2 p, vec2 a, vec2 b) { vec2 d = b - a; return length(p - a - d * clamp(dot(p - a, d) / dot(d, d), 0.0, 1.0)); }
float seg(vec3 p, vec3 a, vec3 b) { vec3 d = b - a; return length(p - a - d * clamp(dot(p - a, d) / dot(d, d), 0.0, 1.0)); }
float box(vec2 p, vec2 b) { vec2 d = abs(p) - b; return length(max(d, 0.0)) + min(max(d.x, d.y), 0.0); }
float box(vec3 p, vec3 b) { vec3 d = abs(p) - b; return length(max(d, 0.0)) + min(max(d.x, max(d.y, d.z)), 0.0); }

