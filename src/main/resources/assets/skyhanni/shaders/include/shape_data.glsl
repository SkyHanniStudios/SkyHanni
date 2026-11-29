uniform samplerBuffer SkyHanniShapeData;

vec4 shapeData(int index) {
    return texelFetch(SkyHanniShapeData, index);
}
