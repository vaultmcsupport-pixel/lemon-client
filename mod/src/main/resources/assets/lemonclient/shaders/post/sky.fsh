#version 330

// Lemon Client custom skies. Drawn in place of the vanilla sky, so terrain, clouds and weather
// still draw over it. Everything is procedural and moves with Time (seconds).
// Styles: 0 purple storm, 1 crimson storm, 2 thunderstorm, 3 windy clouds, 4 sunset,
// 5 aurora, 6 black hole, 7 galaxy.

layout(std140) uniform LemonSky {
    mat4 InvViewProj;
    vec4 Params;   // time, style, flash, wind speed
    vec4 Bolt;     // azimuth, seed, life 0..1, elevation of the cloud base
};

in vec2 texCoord;
out vec4 fragColor;

#define TIME  Params.x
#define STYLE int(Params.y + 0.5)
#define FLASH Params.z
#define WIND  Params.w
const float PI = 3.14159265;

float hash1(float n) { return fract(sin(n) * 43758.5453123); }
float hash3(vec3 p) { p = fract(p * 0.3183099 + 0.1); p *= 17.0; return fract(p.x * p.y * p.z * (p.x + p.y + p.z)); }
vec3 hash33(vec3 p) {
    p = vec3(dot(p, vec3(127.1, 311.7, 74.7)), dot(p, vec3(269.5, 183.3, 246.1)), dot(p, vec3(113.5, 271.9, 124.6)));
    return fract(sin(p) * 43758.5453123);
}
float noise2(vec2 x) {
    vec2 i = floor(x), f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    float n = i.x + i.y * 57.0;
    return mix(mix(hash1(n), hash1(n + 1.0), f.x), mix(hash1(n + 57.0), hash1(n + 58.0), f.x), f.y);
}
float noise3(vec3 x) {
    vec3 i = floor(x), f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash3(i), hash3(i + vec3(1, 0, 0)), f.x), mix(hash3(i + vec3(0, 1, 0)), hash3(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash3(i + vec3(0, 0, 1)), hash3(i + vec3(1, 0, 1)), f.x), mix(hash3(i + vec3(0, 1, 1)), hash3(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}
float fbm(vec2 p) {
    float s = 0.0, a = 0.5;
    mat2 r = mat2(0.8, 0.6, -0.6, 0.8);
    for (int i = 0; i < 6; i++) { s += a * noise2(p); p = r * p * 2.03 + 1.7; a *= 0.5; }
    return s;
}
float fbm3(vec3 p) {
    float s = 0.0, a = 0.5;
    for (int i = 0; i < 5; i++) { s += a * noise3(p); p = p * 2.02 + 3.1; a *= 0.5; }
    return s;
}

// Round, twinkling stars from a 3D cell grid on the sky sphere.
vec3 stars(vec3 d, float density, float t) {
    vec3 col = vec3(0.0);
    for (int layer = 0; layer < 2; layer++) {
        float sc = layer == 0 ? 180.0 : 420.0;
        vec3 p = d * sc;
        vec3 i = floor(p), f = fract(p);
        vec3 h = hash33(i + float(layer) * 31.0);
        if (h.x > 1.0 - density) {
            vec3 c = 0.25 + 0.5 * hash33(i + 7.0);
            float dist = length(f - c);
            float size = layer == 0 ? 0.11 : 0.07;
            float tw = 0.65 + 0.35 * sin(t * (1.5 + 3.0 * h.y) + h.z * 40.0);
            vec3 tint = mix(vec3(0.75, 0.85, 1.0), vec3(1.0, 0.85, 0.7), h.y);
            col += tint * smoothstep(size, 0.0, dist) * tw * (layer == 0 ? 1.4 : 0.8);
        }
    }
    return col;
}

// Cloud layer seen from below: a flat plane above the camera, moving with the wind.
// Returns density and how lit the edge facing the light is.
vec2 cloudLayer(vec3 d, float scale, float coverage, vec2 wind, float stretch) {
    if (d.y <= 0.0) return vec2(0.0);
    vec2 uv = d.xz / (d.y + 0.08) * scale;
    uv.x /= stretch;
    uv += wind;
    vec2 warp = vec2(fbm(uv * 0.6 + TIME * 0.03), fbm(uv * 0.6 - 3.7 - TIME * 0.02));
    float n = fbm(uv + warp * 1.4);
    float dens = smoothstep(1.0 - coverage, 1.0 - coverage + 0.32, n);
    float n2 = fbm(uv + warp * 1.4 + vec2(0.18, 0.12));
    float lit = clamp((n - n2) * 4.0 + 0.5, 0.0, 1.0);
    float fade = smoothstep(0.0, 0.22, d.y);
    return vec2(dens * fade, lit);
}

float wrapAngle(float a) { return mod(a + PI, 2.0 * PI) - PI; }

// A forked lightning bolt hanging from the cloud base at Bolt.x azimuth.
float bolt(float az, float el) {
    if (Bolt.z <= 0.0) return 0.0;
    float top = Bolt.w;
    if (el > top || el < -0.02) return 0.0;
    float s = Bolt.y;
    float y = (top - el) / top; // 0 at the cloud, 1 at the horizon
    float path = (fbm(vec2(el * 9.0, s)) - 0.5) * 0.16 + (noise2(vec2(el * 55.0, s * 3.0)) - 0.5) * 0.035;
    float dx = abs(wrapAngle(az - Bolt.x - path)) * cos(el);
    float w = 0.0026 + 0.0018 * (1.0 - y);
    float core = smoothstep(w, 0.0, dx);
    float glow = exp(-dx * 60.0) * 0.75;
    // one branch that splits off part way down
    float split = top * (0.45 + 0.25 * hash1(s));
    float b = 0.0;
    if (el < split && el > split - top * 0.35) {
        float k = (split - el) / (top * 0.35);
        float bp = path + k * (hash1(s + 2.0) > 0.5 ? 0.09 : -0.09) + (noise2(vec2(el * 70.0, s * 5.0)) - 0.5) * 0.03;
        float bx = abs(wrapAngle(az - Bolt.x - bp)) * cos(el);
        b = (smoothstep(w * 0.7, 0.0, bx) + exp(-bx * 120.0) * 0.4) * (1.0 - k);
    }
    float flicker = 0.6 + 0.4 * step(0.5, fract(Bolt.z * 7.0));
    return (core + glow + b) * Bolt.z * flicker;
}

vec3 storm(vec3 d, vec3 zenith, vec3 horizon, vec3 cloudDark, vec3 cloudLit, vec3 flashTint, float speed) {
    float el = asin(clamp(d.y, -1.0, 1.0));
    float az = atan(d.z, d.x);
    vec3 col = mix(horizon, zenith, pow(clamp(d.y, 0.0, 1.0), 0.6));
    if (d.y < 0.0) col = horizon * (1.0 + d.y * 0.6);
    vec2 wind = vec2(TIME * 0.11, TIME * 0.04) * speed;
    vec2 c1 = cloudLayer(d, 0.9, 0.78, wind, 1.0);
    vec2 c2 = cloudLayer(d, 2.2, 0.55, wind * 1.7 + 11.0, 1.0);
    // light from the bolt: strongest near it, a soft wash everywhere
    float near = exp(-abs(wrapAngle(az - Bolt.x)) * 2.2) * Bolt.z;
    float flash = FLASH * (0.35 + 0.65 * near);
    vec3 cl = mix(cloudDark, cloudLit, c1.y * 0.7);
    cl += flashTint * flash * (0.6 + c1.y);
    col = mix(col, cl, c1.x * 0.95);
    vec3 cl2 = mix(cloudDark * 0.8, cloudLit * 0.9, c2.y);
    cl2 += flashTint * flash * 0.5;
    col = mix(col, cl2, c2.x * 0.55);
    col += flashTint * FLASH * 0.18;
    float b = bolt(az, el);
    col += mix(flashTint, vec3(1.0), 0.6) * b;
    return col;
}

vec3 windy(vec3 d) {
    vec3 zenith = vec3(0.36, 0.56, 0.84), horizon = vec3(0.82, 0.88, 0.93);
    vec3 col = mix(horizon, zenith, pow(clamp(d.y, 0.0, 1.0), 0.5));
    if (d.y < 0.0) col = horizon * (1.0 + d.y * 0.4);
    vec2 wind = vec2(TIME * 0.32, TIME * 0.05) * WIND;
    vec2 c1 = cloudLayer(d, 0.8, 0.62, wind, 2.6);            // long streaks pulled by the wind
    vec2 c2 = cloudLayer(d, 1.9, 0.48, wind * 1.6 + 5.0, 3.2);
    vec3 white = vec3(0.98, 0.98, 1.0), shade = vec3(0.66, 0.72, 0.8);
    col = mix(col, mix(shade, white, c1.y), c1.x);
    col = mix(col, mix(shade * 1.08, white, c2.y), c2.x * 0.7);
    return col;
}

vec3 sunset(vec3 d) {
    vec3 sunDir = normalize(vec3(0.0, 0.06, -1.0));
    float h = clamp(d.y, -0.2, 1.0);
    vec3 col = mix(vec3(1.0, 0.52, 0.28), vec3(0.98, 0.72, 0.5), smoothstep(0.0, 0.08, h));
    col = mix(col, vec3(0.42, 0.36, 0.62), smoothstep(0.08, 0.35, h));
    col = mix(col, vec3(0.1, 0.14, 0.32), smoothstep(0.35, 0.9, h));
    if (d.y < 0.0) col = mix(vec3(0.55, 0.3, 0.28), vec3(1.0, 0.52, 0.28), exp(d.y * 12.0));
    float sd = max(dot(d, sunDir), 0.0);
    col += vec3(1.0, 0.6, 0.3) * pow(sd, 12.0) * 0.6 + vec3(1.0, 0.85, 0.6) * pow(sd, 300.0) * 2.0;
    col += vec3(1.0, 0.95, 0.85) * smoothstep(0.9993, 0.9996, sd);
    vec2 wind = vec2(TIME * 0.04, TIME * 0.015) * WIND;
    vec2 c = cloudLayer(d, 1.1, 0.5, wind, 1.8);
    vec3 cc = mix(vec3(0.38, 0.24, 0.42), vec3(1.0, 0.62, 0.48), c.y * 0.6 + pow(sd, 4.0) * 0.6);
    col = mix(col, cc, c.x * 0.85);
    col += stars(d, 0.012, TIME) * smoothstep(0.35, 0.8, d.y) * 0.6;
    return col;
}

vec3 aurora(vec3 d) {
    vec3 col = mix(vec3(0.03, 0.06, 0.1), vec3(0.0, 0.01, 0.03), clamp(d.y, 0.0, 1.0));
    col += stars(d, 0.03, TIME) * smoothstep(-0.02, 0.15, d.y);
    if (d.y > 0.0) {
        vec3 acc = vec3(0.0);
        for (int i = 0; i < 6; i++) {
            float fi = float(i);
            float hgt = 0.25 + fi * 0.06;
            vec2 uv = d.xz / (d.y + 0.25) * hgt * 1.6;
            float wave = fbm(vec2(uv.x * 0.9 + TIME * 0.05 * WIND, fi * 1.7 + TIME * 0.02));
            float band = exp(-abs(uv.y + 0.6 - wave * 1.8 - fi * 0.08) * 7.0);
            float rays = 0.6 + 0.4 * noise2(vec2(uv.x * 18.0 + TIME * 0.4, fi));
            vec3 c = mix(vec3(0.15, 1.0, 0.55), vec3(0.65, 0.25, 1.0), fi / 5.0);
            acc += c * band * rays * (1.0 - fi / 7.0);
        }
        col += acc * 0.55 * smoothstep(0.0, 0.2, d.y);
    }
    col += vec3(0.02, 0.05, 0.06) * exp(-abs(d.y) * 8.0);
    return col;
}

vec3 nebula(vec3 d) {
    float n = fbm3(d * 2.5 + vec3(0.0, TIME * 0.004, 0.0));
    float m = fbm3(d * 5.0 - 2.0);
    vec3 c = mix(vec3(0.12, 0.03, 0.22), vec3(0.02, 0.12, 0.25), m);
    return c * smoothstep(0.35, 0.85, n) * 1.2;
}

vec3 galaxy(vec3 d) {
    vec3 axis = normalize(vec3(0.3, 0.6, 0.74));
    float band = exp(-abs(dot(d, axis)) * 6.0);
    vec3 col = vec3(0.006, 0.008, 0.02);
    col += nebula(d) * 0.8;
    float dust = fbm3(d * 9.0 + 4.0);
    col += mix(vec3(0.55, 0.45, 0.7), vec3(0.95, 0.8, 0.6), dust) * band * (0.25 + 0.6 * smoothstep(0.45, 0.75, dust)) * 0.45;
    col *= 1.0 - 0.6 * band * smoothstep(0.55, 0.7, fbm3(d * 14.0)); // dark lanes
    col += stars(d, 0.04 + band * 0.08, TIME);
    return col;
}

vec3 blackHole(vec3 d) {
    vec3 C = normalize(vec3(0.35, 0.32, -1.0));
    vec3 X = normalize(cross(vec3(0.0, 1.0, 0.0), C));
    vec3 Y = cross(C, X);
    float rs = 0.085;                               // shadow radius (radians)
    float a = acos(clamp(dot(d, C), -1.0, 1.0));
    vec3 perp = d - C * cos(a);
    float pl = length(perp);
    vec3 pd = pl > 1e-5 ? perp / pl : X;
    vec2 q = vec2(dot(d, X), dot(d, Y));            // flat coordinates around the hole

    // background: stars and nebula seen through the bent light
    float bendA = a - rs * rs * 1.6 / max(a, 1e-4);
    vec3 bd = normalize(C * cos(bendA) + pd * sin(bendA));
    vec3 col = vec3(0.004, 0.004, 0.01) + nebula(bd) * 0.7 + stars(bd, 0.035, TIME);
    col *= smoothstep(rs * 0.98, rs * 1.25, a);    // the event horizon swallows it

    // accretion disk, tilted so it reads as a band in front and a lensed arc over the top
    float tilt = 0.16;
    float swirl = TIME * 0.35;
    // front disk: an ellipse across the middle
    vec2 e = vec2(q.x, q.y / tilt);
    float r = length(e);
    float ang = atan(e.y, e.x);
    float inner = rs * 1.45, outer = rs * 4.2;
    float ring = smoothstep(inner, inner * 1.12, r) * smoothstep(outer, outer * 0.55, r);
    float streak = fbm(vec2(ang * 3.0 - swirl * (rs * 3.0 / max(r, 1e-3)) * 6.0, r * 40.0));
    float doppler = 0.65 + 0.5 * (-e.x / max(r, 1e-3)); // the side spinning toward you is brighter
    float temp = clamp(1.0 - (r - inner) / (outer - inner), 0.0, 1.0);
    vec3 hot = mix(vec3(0.85, 0.22, 0.04), vec3(1.0, 0.78, 0.38), temp);
    hot = mix(hot, vec3(1.0, 0.97, 0.9), temp * temp);
    float vis = q.y < 0.0 ? 1.0 : smoothstep(rs, rs * 1.3, a); // the half behind the hole is hidden by it
    vec3 disk = hot * ring * (0.4 + 1.1 * streak) * doppler * 1.6;
    col = col * (1.0 - ring * 0.85 * vis) + disk * vis;

    // the far side of the disk bent over and under the hole (the Interstellar halo)
    float halo = a / rs;
    float arcAng = atan(q.y, q.x);
    float arc = smoothstep(1.05, 1.25, halo) * smoothstep(2.3, 1.35, halo);
    float arcStreak = fbm(vec2(arcAng * 4.0 + swirl * 3.0, halo * 9.0));
    float topBottom = 0.45 + 0.55 * abs(sin(arcAng));
    vec3 arcCol = mix(vec3(0.95, 0.4, 0.1), vec3(1.0, 0.86, 0.55), smoothstep(2.0, 1.2, halo));
    col += arcCol * arc * (0.35 + 0.9 * arcStreak) * topBottom * (0.7 + 0.3 * (0.5 - 0.5 * q.x / max(a, 1e-3)));

    // photon ring
    col += vec3(1.0, 0.86, 0.6) * exp(-abs(halo - 1.06) * 40.0) * 1.2;
    // soft glow around it all
    col += vec3(0.9, 0.45, 0.15) * exp(-a / rs * 0.9) * 0.18;
    return col;
}

void main() {
    vec4 p = InvViewProj * vec4(texCoord * 2.0 - 1.0, 0.0, 1.0);
    vec3 d = normalize(p.xyz / p.w);
    int s = STYLE;
    vec3 col;
    if (s == 0) col = storm(d, vec3(0.05, 0.02, 0.1), vec3(0.24, 0.1, 0.36), vec3(0.09, 0.04, 0.15), vec3(0.42, 0.24, 0.62), vec3(0.78, 0.55, 1.0), WIND);
    else if (s == 1) col = storm(d, vec3(0.07, 0.01, 0.01), vec3(0.32, 0.07, 0.05), vec3(0.11, 0.03, 0.03), vec3(0.55, 0.16, 0.1), vec3(1.0, 0.55, 0.4), WIND);
    else if (s == 2) col = storm(d, vec3(0.07, 0.08, 0.1), vec3(0.27, 0.3, 0.35), vec3(0.12, 0.13, 0.16), vec3(0.4, 0.44, 0.5), vec3(0.75, 0.82, 1.0), WIND);
    else if (s == 3) col = windy(d);
    else if (s == 4) col = sunset(d);
    else if (s == 5) col = aurora(d);
    else if (s == 6) col = blackHole(d);
    else col = galaxy(d);
    // a touch of grain so the gradients never band
    col += (hash3(vec3(gl_FragCoord.xy, fract(TIME))) - 0.5) / 255.0;
    fragColor = vec4(max(col, 0.0), 1.0);
}
