#version 330

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

#ifdef NO_LAYOUT
in vec3 Position;

flat out int shapeIndex;
#else
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec3 Position;

layout(location = 0) flat out int shapeIndex;
#endif

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position.xy, 0.0, 1.0);
    shapeIndex = int(Position.z);
}
