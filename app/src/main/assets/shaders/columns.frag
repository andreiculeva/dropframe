// The dark over the columns of columns.solid.
vec3 scene(vec2 p) { vec4 s = solid(p); return mix(uBg + uB * 0.05 * exp(-abs(p.y - 0.5) * 3.0), s.rgb, s.a); }
