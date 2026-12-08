#version 330

// Lemon Client camera motion blur. Rebuilds each pixel's position from depth, finds where it was
// on screen last frame, and averages the image along that path. Jittered per pixel so a few
// samples read as smooth blur instead of copies.

uniform sampler2D MainSampler;
uniform sampler2D MainDepthSampler;

layout(std140) uniform LemonBlur {
    mat4 InvViewProj;
    mat4 PrevViewProj;
    vec3 CameraDelta;
    float Strength;
    int Samples;
};

in vec2 texCoord;
out vec4 fragColor;

vec2 previousUv(vec2 uv, float depth) {
    vec4 rel = InvViewProj * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    rel /= rel.w;                                   // position relative to this frame's camera
    vec4 prev = PrevViewProj * vec4(rel.xyz + CameraDelta, 1.0);
    return prev.xy / prev.w * 0.5 + 0.5;
}

float jitter(vec2 p) {
    return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715))));
}

void main() {
    vec4 base = texture(MainSampler, texCoord);
    float depth = texture(MainDepthSampler, texCoord).r;
    vec2 vel = (texCoord - previousUv(texCoord, depth)) * Strength;
    float len = length(vel);
    if (len < 0.0004) { fragColor = base; return; }
    if (len > 0.06) vel *= 0.06 / len;              // cap very fast flicks so they stay readable

    int n = clamp(Samples, 4, 64);
    float j = jitter(gl_FragCoord.xy);
    vec3 sum = vec3(0.0);
    float total = 0.0;
    for (int i = 0; i < n; i++) {
        float t = (float(i) + j) / float(n) - 0.5;
        vec2 uv = clamp(texCoord + vel * t, vec2(0.0005), vec2(0.9995));
        float w = 1.0 - abs(t);                     // a soft tent: the centre counts most
        sum += texture(MainSampler, uv).rgb * w;
        total += w;
    }
    fragColor = vec4(sum / total, base.a);
}
