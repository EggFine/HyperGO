package com.eggfine.hypergo.alive.gl

internal object WordShaders {
    /** Up to five colours from top to bottom, or from a point outwards to the farthest corner. */
    const val BACK = Shaders.HEAD + Shaders.GRAIN + """
in vec2 vCoord; out vec4 color;
uniform vec3 uColor[5]; uniform float uStop[5]; uniform vec3 uCenter; uniform vec2 uSize; uniform float uLight;
void main() {
    vec2 at = vec2(vCoord.x, 1. - vCoord.y);
    float t = at.y;
    if (uCenter.z > .5) {
        vec2 far = max(uCenter.xy, 1. - uCenter.xy) * uSize;
        t = length((at - uCenter.xy) * uSize) / length(far);
    }
    vec3 c = uColor[0];
    for (int i = 1; i < 5; i++) c = mix(c, uColor[i], clamp((t - uStop[i - 1]) / max(uStop[i] - uStop[i - 1], 1e-4), 0., 1.));
    color = vec4(c * uLight + grain(at) / 255. * uLight, 1.);
}
"""

    /** A part of a character. Positions are in pixels from the top left corner. */
    const val PIECE_VERTEX = Shaders.HEAD + """
in vec3 aPosition; in vec2 aCoord;
uniform vec4 uRect, uHome; uniform vec2 uSize; uniform float uZoom;
out vec2 vAt, vHome; out float vY;
void main() {
    vAt = vec2(aCoord.x, 1. - aCoord.y);
    vec2 p = uRect.xy + vAt * uRect.zw;
    vHome = uHome.xy + vAt * uHome.zw;
    vY = p.y;
    p = (p - uSize * .5) * uZoom / (uSize * .5);
    gl_Position = vec4(p.x, -p.y, 0., 1.);
}
"""

    /**
     * Draws the text look and the stroke look of a part at once. The mask holds the sharp shape in
     * red and the soft one in green. The strokes fade out towards the upper and lower edge.
     */
    const val PIECE_FRAGMENT = Shaders.HEAD + """
in vec2 vAt, vHome; in float vY; out vec4 color;
uniform sampler2D uMask; uniform vec4 uFrom, uTo; uniform vec2 uInset, uSize; uniform float uText, uStroke, uEdge;
uniform vec3 uInk[5]; uniform float uInks, uAcross;
void main() {
    vec2 mask = texture(uMask, vAt).rg;
    float along = clamp((vAt.y - uInset.x) / uInset.y, 0., 1.);
    vec4 c = mix(uFrom, uTo, along);
    float keep = clamp(vY / uEdge, 0., 1.) * clamp((uSize.y - vY) / uEdge, 0., 1.);
    float stroke = c.a * mask.g * uStroke * keep, text = mask.r * uText;
    float t = clamp(mix(vHome.y, 1. - vHome.x, uAcross), 0., 1.) * (uInks - 1.);
    vec3 ink = uInk[0];
    for (int i = 1; i < 5; i++) ink = mix(ink, uInk[i], clamp(t - float(i - 1), 0., 1.) * step(float(i), uInks - .5));
    color = vec4(ink * text + c.rgb * stroke * (1. - text), text + stroke * (1. - text));
}
"""
}
