#version 330

#ifdef NO_LAYOUT
flat in int shapeIndex;

out vec4 fragColor;
#else
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) flat in int shapeIndex;

layout(location = 0) out vec4 fragColor;
#endif

#include <skyhanni:shape_data.glsl>

const float tau = 6.2831853f;

void main() {
    vec4 roundedParams0 = shapeData(shapeIndex);
    vec4 roundedParams1 = shapeData(shapeIndex + 1);
    vec4 gradientParams0 = shapeData(shapeIndex + 2);
    vec4 startColor = shapeData(shapeIndex + 3);
    vec4 endColor = shapeData(shapeIndex + 4);

    float smoothness = roundedParams0.y;
    vec2 halfSize = roundedParams0.zw;
    vec2 centerPos = roundedParams1.xy;

    float angle = gradientParams0.x;
    float progress = gradientParams0.y;
    float phaseOffset = gradientParams0.z;
    bool reverse = gradientParams0.w > 0.5;

    float radius = min(halfSize.x, halfSize.y);

    vec2 adjusted = gl_FragCoord.xy - centerPos;
    float smoothed = 1.0 - smoothstep(pow(radius - smoothness, 2.0), pow(radius, 2.0), dot(adjusted, adjusted));
    if (smoothed <= 0.0) discard;

    float intAngle = atan(adjusted.y, adjusted.x);
    intAngle = mod(intAngle + tau, tau);

    float angularLength = progress * tau;
    float angleSoft = smoothness / radius;
    float angleOffset = mod(intAngle - angle + tau, tau);
    float angleAlpha = 1.0 - smoothstep(angularLength - angleSoft, angularLength, angleOffset);

    float finalAlpha = smoothed * angleAlpha;
    if (finalAlpha <= 0.0) discard;

    float factor = fract(angleOffset / tau + phaseOffset);
    if (reverse) factor = 1.0 - factor;

    vec4 color = mix(startColor, endColor, factor);
    fragColor = vec4(color.rgb, color.a * finalAlpha);
}
