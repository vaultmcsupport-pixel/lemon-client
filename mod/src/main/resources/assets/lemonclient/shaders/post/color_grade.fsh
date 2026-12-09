#version 330

// Lemon Client colour saturation: saturation, contrast and brightness of the world.
// Vibrance raises saturation more for dull colours than for already strong ones.

uniform sampler2D MainSampler;

layout(std140) uniform LemonGrade {
    float Saturation;
    float Contrast;
    float Brightness;
    float Vibrance;
};

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec4 c = texture(MainSampler, texCoord);
    vec3 rgb = c.rgb * Brightness;
    rgb = (rgb - 0.5) * Contrast + 0.5;
    float l = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
    float sat = Saturation;
    if (Vibrance > 0.5) {
        float m = max(rgb.r, max(rgb.g, rgb.b)) - min(rgb.r, min(rgb.g, rgb.b));
        sat = mix(Saturation, 1.0, clamp(m * 1.5, 0.0, 1.0) * step(1.0, Saturation));
    }
    rgb = mix(vec3(l), rgb, sat);
    fragColor = vec4(clamp(rgb, 0.0, 1.0), c.a);
}
