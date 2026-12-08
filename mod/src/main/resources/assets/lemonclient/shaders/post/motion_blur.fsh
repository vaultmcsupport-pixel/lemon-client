#version 330

// Lemon Client motion blur: this frame blended with the image of the frames before it.
// Blend is how much of the old image is kept this frame, already scaled by frame time.

uniform sampler2D MainSampler;
uniform sampler2D HistorySampler;

layout(std140) uniform LemonBlur {
    float Blend;
};

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec4 now = texture(MainSampler, texCoord);
    vec3 old = texture(HistorySampler, texCoord).rgb;
    fragColor = vec4(mix(now.rgb, old, clamp(Blend, 0.0, 0.95)), now.a);
}
