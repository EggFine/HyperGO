package com.eggfine.hypergo.alive.gl

/** Shader text for all series. Written for this project; only the numbers follow the original. */
internal object Shaders {
    const val HEAD = "#version 300 es\nprecision highp float;\nprecision highp int;\n"

    /** Breaks up the steps in slow gradients. */
    const val GRAIN = """
float grain(vec2 at) { return fract(sin(dot(at, vec2(12.9898, 78.233))) * 43758.5453) - .5; }
"""

    /** Value noise on a unit grid, and how it pushes the surface of a ball in and out. */
    private const val SURFACE = """
float cell(float n) { return fract(sin(n) * 753.5453123); }
float bump(vec3 p, vec3 shift) {
    // Whole and broken parts are added separately to keep precision when the shift is large.
    vec3 part = fract(p) + fract(shift);
    vec3 base = floor(p) + floor(shift) + floor(part);
    vec3 f = fract(part);
    f = f * f * (3. - 2. * f);
    float n = base.x + base.y * 157. + base.z * 113.;
    vec4 low = vec4(cell(n), cell(n + 157.), cell(n + 113.), cell(n + 270.));
    vec4 high = vec4(cell(n + 1.), cell(n + 158.), cell(n + 114.), cell(n + 271.));
    vec4 x = mix(low, high, f.x);
    vec2 y = mix(x.xz, x.yw, f.y);
    return mix(y.x, y.y, f.z);
}
vec3 pushed(vec3 p, float time, float amount) { return p * (1. + bump(p, vec3(time)) * .35 * amount); }
vec3 sideways(vec3 v) {
    return normalize(abs(v.x) > abs(v.z) ? vec3(-v.y, v.x, 0.) : vec3(0., -v.z, v.y));
}
vec3 slope(vec3 p, float time, float amount) {
    vec3 a = sideways(p);
    vec3 b = normalize(cross(p, a));
    vec3 here = pushed(p, time, amount);
    return normalize(cross(pushed(p + a * 1e-4, time, amount) - here, pushed(p + b * 1e-4, time, amount) - here));
}
vec3 threeWay(vec3 one, vec3 two, vec3 three, vec3 n) {
    return mix(mix(one, two, clamp(n.y, 0., 1.)), three, clamp(n.z, 0., 1.));
}
"""

    const val SCREEN_VERTEX = HEAD + """
in vec3 aPosition; in vec2 aCoord; out vec2 vCoord;
void main() { vCoord = aCoord; gl_Position = vec4(aPosition, 1.); }
"""

    /** Two colours along the line from the upper left corner to the middle of the lower edge. */
    const val GRADIENT = HEAD + GRAIN + """
in vec2 vCoord; out vec4 color;
uniform vec3 uFrom, uTo;
void main() {
    vec2 at = vec2(vCoord.x, 1. - vCoord.y), line = vec2(.5, 1.);
    float along = max(dot(at, line), 0.) / dot(line, line);
    color = vec4(mix(uFrom, uTo, along) + grain(at) * 2. / 255., 1.);
}
"""

    const val COSMIC_VERTEX = HEAD + SURFACE + """
in vec3 aPosition;
uniform vec2 uTurn; uniform vec4 uPlace; uniform vec3 uView; uniform float uTime, uNoise;
out vec3 vBall, vPoint, vNormal;
void main() {
    vBall = aPosition;
    vPoint = pushed(aPosition, uTime * .45, uNoise);
    vNormal = slope(aPosition, uTime * .45, 1.);
    // The eye looks along -x, so the picture's right is -z.
    vec3 p = vPoint * uPlace.w;
    p = vec3(uTurn.y * p.x - uTurn.x * p.z, p.y, uTurn.x * p.x + uTurn.y * p.z);
    gl_Position = vec4((uPlace.x - p.z) / uView.x, (uPlace.y + p.y) / uView.y, -p.x / uView.z, 1.);
}
"""

    const val COSMIC_FRAGMENT = HEAD + SURFACE + """
in vec3 vBall, vPoint, vNormal; out vec4 color;
uniform vec3 uEye, uBase, uLine1, uLine2, uLine3, uShine; uniform float uTime, uSpread, uLineWidth, uShineWidth, uShineForce, uAlpha;
void main() {
    vec3 ray = normalize(uEye - vPoint);
    vec3 moved = vBall + bump(vBall * 1.5, vec3(0., 0., sin(uTime * .15))) * uSpread;
    float edge = 1. - abs(dot(ray, slope(moved, uTime * .45, 1. + 19. * uSpread)));
    vec3 c = mix(uBase, threeWay(uLine1, uLine2, uLine3, vNormal), pow(max(edge, 0.), uLineWidth));
    float rim = pow(max(1. - abs(dot(ray, vNormal)), 0.), uShineWidth);
    color = vec4(mix(c, uShine, rim * uShineForce), uAlpha);
}
"""

    /** The relief comes from a small picture: g bends the lookup of r, and b flattens the ends. */
    const val PHOENIX_VERTEX = HEAD + SURFACE + """
in vec3 aPosition; in vec2 aCoord;
uniform sampler2D uRelief; uniform vec4 uCamera; uniform vec4 uDrift; uniform vec3 uShape; uniform vec2 uView; uniform float uTime, uNoise;
out vec3 vBall, vPoint, vNormal, vSoft, vMove;
void main() {
    vBall = aPosition;
    vPoint = pushed(aPosition, .45, uNoise);
    vSoft = slope(aPosition, .45, 1.);
    vNormal = vec3(-aPosition.x, aPosition.zy);
    float bend = texture(uRelief, aCoord + uTime * (uDrift.z + uDrift.w)).g;
    float height = texture(uRelief, aCoord * .5 + bend * uShape.x + uDrift.xy * uTime).r;
    float keep = mix(texture(uRelief, aCoord).b, 1., uShape.z);
    vMove = (keep * height - .5) * uShape.y * vNormal;
    vec3 p = aPosition * 300. + vMove * 100.;
    // Quarter turn: the pole of the ball looks at the camera on the +x side.
    vec3 world = vec3(p.z, p.y, -p.x);
    gl_Position = vec4((uCamera.z - world.z) / uView.x, (world.y - uCamera.y) / uView.y, -world.x / 4000., 1.);
}
"""

    const val PHOENIX_FRAGMENT = HEAD + SURFACE + """
in vec3 vBall, vPoint, vNormal, vSoft, vMove; out vec4 color;
uniform vec3 uBase, uLine1, uLine2, uLine3, uShine, uFlow, uFlow1, uFlow2, uFlow3;
uniform vec4 uFlowShape; uniform float uTime, uSpread, uLineWidth, uShineWidth, uShineForce, uAlpha;
vec3 lifted(vec3 p, float force) { return p * (1. + force); }
void main() {
    vec3 ray = normalize(vec3(0., 0., 1000.) - vPoint);
    // A slow veil of colour that multiplies the light on the edge.
    vec3 moved = vBall + bump(vBall * 1.5, vec3(0., 0., sin(uTime * uFlowShape.z))) * uFlowShape.x;
    float veil = 1. - abs(dot(ray, slope(moved, uTime * uFlowShape.w, 1. + 19. * uFlowShape.x)));
    vec3 flow = mix(uFlow, threeWay(uFlow1, uFlow2, uFlow3, vSoft), pow(max(veil, 0.), uFlowShape.y));
    // The body, lit from the front.
    vec3 p = vBall + vMove, a = sideways(p), b = normalize(cross(p, a));
    float force = dot(vMove, vMove) * .35 * (1. + 19. * uSpread);
    vec3 here = lifted(p, force);
    vec3 n = normalize(cross(lifted(p + a * 1e-4, force) - here, lifted(p + b * 1e-4, force) - here));
    float shade = .5 + .5 * dot(ray, n);
    vec3 c = mix(uBase, threeWay(uLine1, uLine2, uLine3, vNormal), pow(max(shade, 0.), uLineWidth));
    float rim = pow(max(1. - abs(dot(ray, vNormal)), 0.), uShineWidth);
    c += mix(c, uShine, rim * uShineForce) * flow;
    color = vec4(c, uAlpha);
}
"""

    const val BUBBLE_VERTEX = HEAD + """
in vec3 aPosition;
uniform vec4 uPlace, uLight1, uLight2, uLight3; uniform vec3 uReach; uniform vec2 uView;
out vec4 vLight;
float glow(vec3 p, vec4 light, float reach) { return 2. * light.w * (1. - clamp(distance(light.xyz, p) / reach, 0., 1.)); }
void main() {
    vec3 p = aPosition * uPlace.w + uPlace.xyz;
    vLight = vec4(glow(p, uLight1, uReach.x), glow(p, uLight2, uReach.y), glow(p, uLight3, uReach.z),
        1. + dot(normalize(aPosition), normalize(uLight1.xyz - p)));
    gl_Position = vec4((p.xy - vec2(512., 1080.)) / uView, 0., 1.);
}
"""

    const val BUBBLE_FRAGMENT = HEAD + """
in vec4 vLight; out vec4 color;
uniform vec4 uBody, uColor1, uColor2, uColor3; uniform float uAlpha;
void main() {
    vec4 c = mix(mix(mix(uBody, uColor1, vLight.x), uColor2, vLight.y), uColor3, vLight.z);
    color = vec4(c.rgb, c.a * vLight.w * uAlpha);
}
"""

    /** Simplex noise by Ian McEwan and Stefan Gustavson, Ashima Arts, MIT licence. */
    const val SIMPLEX = """
vec3 mixUp(vec3 x) { return mod((x * 34. + 1.) * x, 289.); }
float simplex(vec2 v) {
    vec2 i = floor(v + dot(v, vec2(.366025403784439)));
    vec2 a = v - i + dot(i, vec2(.211324865405187));
    vec2 o = a.x > a.y ? vec2(1., 0.) : vec2(0., 1.);
    vec2 b = a - o + .211324865405187, c = a - .577350269189626;
    i = mod(i, 289.);
    vec3 p = mixUp(mixUp(i.y + vec3(0., o.y, 1.)) + i.x + vec3(0., o.x, 1.));
    vec3 m = max(.5 - vec3(dot(a, a), dot(b, b), dot(c, c)), 0.);
    m *= m; m *= m;
    vec3 x = 2. * fract(p * .024390243902439) - 1.;
    vec3 h = abs(x) - .5, g = x - floor(x + .5);
    m *= 1.79284291400159 - .85373472095314 * (g * g + h * h);
    return 130. * dot(m, vec3(g.x * a.x + h.x * a.y, g.y * b.x + h.y * b.y, g.z * c.x + h.z * c.y));
}
"""

    /** Six colours stacked along a wide strip. Where they meet wanders with the time. */
    const val STRIP_VERTEX = HEAD + SIMPLEX + """
in vec3 aPosition; in vec2 aCoord;
uniform vec3 uA[6], uB[6]; uniform vec2 uTurn, uView; uniform float uTime, uPhase;
out vec3 vC0, vC1, vC2, vC3, vC4, vC5; out vec4 vStop; out float vAcross;
const float TWO_PI = 6.283185307;
void main() {
    float x = aCoord.x;
    float wave = .1 * simplex(vec2(x + uTime * .15, 43.4));
    float middle = .5 + wave + .1 * sin((x + wave) * 1.45 * TWO_PI + uPhase);
    float inner = abs(.2 * (1.6 + 1.5 * sin((x + uTime * .03 + .0225 * simplex(vec2(x * 2.8 + uTime * .08 + 35.8, 114.8))) * 1.595 * TWO_PI)));
    float outer = abs(.1 * (simplex(vec2(x * 2.743, uTime * .057 + 392.3)) * .5 + .5));
    float low = middle * (1. - inner) * .8, high = middle + (1. - middle) * inner;
    vStop = vec4(max(low - outer * 5., .01), low, high, min(high + outer * 5., .99));
    float blend = .5 + .5 * sin((x * .25 + uTime * .08 + 53.89) * TWO_PI);
    float dense = mix(1., .3, smoothstep(0., .5, abs(high - low)));
    vC0 = mix(uA[0], uB[0], blend); vC1 = mix(uA[1], uB[1], blend); vC2 = mix(uA[2], uB[2], blend);
    vC5 = mix(uA[5], uB[5], blend);
    vC3 = mix(vC5, mix(uA[3], uB[3], blend), dense); vC4 = mix(vC5, mix(uA[4], uB[4], blend), dense);
    vAcross = aCoord.y;
    vec2 p = mat2(uTurn.y, uTurn.x, -uTurn.x, uTurn.y) * aPosition.xy;
    gl_Position = vec4(p / uView, 0., 1.);
}
"""

    const val STRIP_FRAGMENT = HEAD + GRAIN + """
in vec3 vC0, vC1, vC2, vC3, vC4, vC5; in vec4 vStop; in float vAcross; out vec4 color;
uniform vec4 uCorner; uniform vec2 uSize;
void main() {
    vec3 c = mix(vC4, vC5, smoothstep(vStop.w, 1., vAcross));
    c = mix(vC3, c, smoothstep(vStop.z, vStop.w, vAcross));
    c = mix(vC2, c, smoothstep(vStop.y, vStop.z, vAcross));
    c = mix(vC1, c, smoothstep(vStop.x, vStop.y, vAcross));
    c = mix(vC0, c, smoothstep(0., vStop.x, vAcross));
    vec2 at = gl_FragCoord.xy / uSize;
    c = mix(c, uCorner.rgb, smoothstep(.3, 1.1, length(1.01 * (at - .5))) * uCorner.a);
    color = vec4(c + grain(at) / 255., 1.);
}
"""

    /** Curved bands that overlap like cloth. [shades] is 2 when each colour runs from dark to light. */
    fun music(bands: Int, shades: Int) = HEAD + GRAIN + """
const int BANDS = $bands;
in vec2 vCoord; out vec4 color;
uniform vec4 uCurve[BANDS]; uniform float uWidth[BANDS]; uniform vec3 uCenter, uColor[${shades * 3}]; uniform float uZoom, uShift, uDark;
float curve(float t, vec4 b) {
    float r = 1. - t;
    return r * r * r * b.x + 3. * t * r * r * b.y + 3. * t * t * r * b.z + t * t * t * b.w;
}
float ease(float t) { return t * t * (3. - 2. * t); }
vec3 weights(int band, float x) {
    // The colours sit on a ring. A point takes the two nearest and leaves the far one out.
    float part = 1. / float(BANDS), along = ease(x);
    float at = (float(band) + (band % 2 == 0 ? along : 1. - along)) * part;
    vec3 d = abs(at - uCenter);
    d = min(d, 1. - d);
    if (d.x > d.y && d.x > d.z) { float k = ease(d.z / (d.y + d.z)); return vec3(0., k, 1. - k); }
    if (d.y > d.x && d.y > d.z) { float k = ease(d.z / (d.x + d.z)); return vec3(k, 0., 1. - k); }
    if (d.z > d.x && d.z > d.y) { float k = ease(d.y / (d.x + d.y)); return vec3(k, 1. - k, 0.); }
    return vec3(1. / 3.);
}
vec3 paint(int band, float x, float across) {
    vec3 w = weights(band, x);
""" + (if (shades == 2) """
    float k = pow(clamp(1. - across, 0., 1.), 6.);
    vec3 c = w.x * mix(uColor[0], uColor[1], k) + w.y * mix(uColor[2], uColor[3], k) + w.z * mix(uColor[4], uColor[5], k);
""" else """
    vec3 c = w.x * uColor[0] + w.y * uColor[1] + w.z * uColor[2];
""") + """
    c += grain(vCoord) / 255.;
    c *= 1. - .3 * uDark;
    return (c - .5) * (1. + .15 * uDark) + .5;
}
void main() {
    vec2 p = vec2(vCoord.x, 1. - vCoord.y) * uZoom + (1. - uZoom) * .5;
    p.y = mod(p.y + uShift + 10., 1.);
    // First the lowest two bands seen from above the edge, then all, then the top two from below.
    for (int turn = 0; turn < BANDS + 4; turn++) {
        int band = turn < 2 ? 1 - turn : turn < BANDS + 2 ? BANDS + 1 - turn : 2 * BANDS + 1 - turn;
        float y = p.y + (turn < 2 ? -1. : turn < BANDS + 2 ? 0. : 1.);
        float off = y - curve(p.x, uCurve[band]), w = uWidth[band];
        if (abs(off) < w) { color = vec4(paint(band, p.x, (off + w) / (2. * w)), 1.); return; }
    }
    // Where rounding leaves a gap, the nearest band reaches across it.
    float best = 9.; int nearest = 0;
    for (int band = 0; band < BANDS; band++) {
        float off = p.y - curve(p.x, uCurve[band]);
        off = abs(off - round(off)) - uWidth[band];
        if (off < best) { best = off; nearest = band; }
    }
    float off = p.y - curve(p.x, uCurve[nearest]);
    off -= round(off);
    color = vec4(paint(nearest, p.x, clamp((off / uWidth[nearest] + 1.) * .5, 0., 1.)), 1.);
}
"""

    /** One direction of a soft blur. uSoft holds the falloff and how many pixels to look at. */
    const val BLUR = HEAD + """
in vec2 vCoord; out vec4 color;
uniform sampler2D uPicture; uniform vec2 uStep, uSoft; uniform float uLevel;
void main() {
    vec4 sum = textureLod(uPicture, vCoord, uLevel);
    float all = 1.;
    for (float i = 1.; i <= uSoft.y; i++) {
        float w = exp(-i * i * uSoft.x);
        sum += w * (textureLod(uPicture, vCoord + uStep * i, uLevel) + textureLod(uPicture, vCoord - uStep * i, uLevel));
        all += 2. * w;
    }
    color = sum / all;
}
"""

    /** A picture that already carries its own alpha, laid over what is there. */
    const val LAYER = HEAD + """
in vec2 vCoord; out vec4 color;
uniform sampler2D uPicture; uniform float uAlpha;
void main() { color = texture(uPicture, vCoord) * uAlpha; }
"""

    /** A film frame that fills the screen without bending. */
    const val FILM = "#version 300 es\n#extension GL_OES_EGL_image_external_essl3 : require\nprecision highp float;\n" + """
in vec2 vCoord; out vec4 color;
uniform samplerExternalOES uFilm; uniform mat4 uMatrix; uniform vec2 uPart; uniform float uLight;
void main() {
    vec2 at = (vCoord - .5) * uPart + .5;
    color = vec4(texture(uFilm, (uMatrix * vec4(at, 0., 1.)).xy).rgb * uLight, 1.);
}
"""
}
