package com.example.render

import android.opengl.GLES30
import android.util.Log

/**
 * Compiles and links OpenGL ES 3.0 shaders cleanly with error diagnostics.
 */
class GlShaderProgram(vertexSrc: String, fragmentSrc: String, name: String) {
    val programId: Int

    init {
        val vs = compile(GLES30.GL_VERTEX_SHADER, vertexSrc, "$name.vert")
        val fs = compile(GLES30.GL_FRAGMENT_SHADER, fragmentSrc, "$name.frag")
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        val linked = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, linked, 0)
        if (linked[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(prog)
            GLES30.glDeleteProgram(prog)
            Log.e("GlShader", "Link error in $name: $log")
            throw IllegalStateException("Shader link failed for $name: $log")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        programId = prog
    }

    fun use() = GLES30.glUseProgram(programId)
    fun uniform(name: String): Int = GLES30.glGetUniformLocation(programId, name)
    fun dispose() = GLES30.glDeleteProgram(programId)

    private fun compile(type: Int, src: String, label: String): Int {
        val id = GLES30.glCreateShader(type)
        GLES30.glShaderSource(id, src)
        GLES30.glCompileShader(id)
        val ok = IntArray(1)
        GLES30.glGetShaderiv(id, GLES30.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(id)
            GLES30.glDeleteShader(id)
            Log.e("GlShader", "Compile error in $label: $log")
            throw IllegalStateException("Shader compile failed for $label: $log")
        }
        return id
    }
}

object FlightShaders {

    /**
     * PBR-inspired World Shader:
     * Vertex layout (stride 12 floats = 48 bytes):
     *  loc 0: vec3 position
     *  loc 1: vec3 normal
     *  loc 2: vec3 albedo (linear-like RGB)
     *  loc 3: vec3 matParams (x=metallic, y=roughness, z=emissive)
     */
    const val PBR_VERT = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec3 aColor;
layout(location = 3) in vec3 aMat;

uniform mat4 uMVP;
uniform mat4 uModel;
uniform mat3 uNormalMat;

out vec3 vWorldPos;
out vec3 vNormal;
out vec3 vColor;
out vec3 vMat;

void main() {
    vec4 wp = uModel * vec4(aPos, 1.0);
    vWorldPos = wp.xyz;
    vNormal = normalize(uNormalMat * aNormal);
    vColor = aColor;
    vMat = aMat;
    gl_Position = uMVP * vec4(aPos, 1.0);
}
"""

    const val PBR_FRAG = """#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vNormal;
in vec3 vColor;
in vec3 vMat;

uniform vec3 uCamPos;
uniform vec3 uSunDir;       // direction TO sun
uniform vec3 uSunColor;
uniform vec3 uSkyColor;
uniform vec3 uGroundBounce;
uniform vec3 uFogColor;
uniform float uFogDensity;
uniform float uWetness;
uniform float uLightning;
uniform float uNightFactor;
uniform vec3 uLandingLightPos;
uniform vec3 uLandingLightDir;
uniform float uLandingLightOn;
uniform float uAlpha;

out vec4 fragColor;

float hash2(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
}

void main() {
    vec3 N = normalize(vNormal);
    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 L = normalize(uSunDir);
    vec3 H = normalize(L + V);

    float metallic = clamp(vMat.x, 0.0, 1.0);
    float roughness = clamp(vMat.y, 0.06, 1.0);
    float emissive = max(vMat.z, 0.0);

    // Procedural micro-grain + concrete/asphalt expansion joint variation for realistic ground planes
    float grain = (hash2(floor(vWorldPos.xz * 2.5)) - 0.5) * 0.048;
    float isHorizontal = smoothstep(0.88, 0.99, N.y);
    float seamX = smoothstep(0.06, 0.0, abs(fract(vWorldPos.x * 0.05) - 0.5) - 0.44);
    float seamZ = smoothstep(0.06, 0.0, abs(fract(vWorldPos.z * 0.05) - 0.5) - 0.44);
    float jointAO = 1.0 - max(seamX, seamZ) * isHorizontal * 0.08 * (1.0 - metallic);
    vec3 baseColor = clamp((vColor + grain * (1.0 - metallic) * (1.0 - min(emissive, 1.0))) * jointAO, 0.0, 1.0);

    // Subtle procedural building window grid reflection on tall vertical faces
    float isVertical = 1.0 - abs(N.y);
    if (isVertical > 0.85 && vWorldPos.y > 4.0 && metallic > 0.35 && emissive < 0.05) {
        float winRow = smoothstep(0.28, 0.34, fract(vWorldPos.y * 0.24));
        float winCol = smoothstep(0.20, 0.28, fract((vWorldPos.x + vWorldPos.z) * 0.16));
        float winMask = winRow * winCol;
        baseColor = mix(baseColor, baseColor * 1.28 + vec3(0.06, 0.10, 0.16), winMask * 0.35);
    }

    // Wet runway / apron darkening & mirror sheen modulation
    float wetAmt = uWetness * isHorizontal * (1.0 - metallic);
    baseColor *= (1.0 - wetAmt * 0.26);
    roughness = mix(roughness, 0.12, wetAmt * 0.88);

    // Fresnel (Schlick)
    vec3 F0 = mix(vec3(0.04), baseColor, metallic);
    float cosTheta = max(dot(N, V), 0.0);
    vec3 F = F0 + (1.0 - F0) * pow(1.0 - cosTheta, 5.0);

    // Diffuse + GGX-style specular highlight
    float NdotL = max(dot(N, L), 0.0);
    float specPower = mix(240.0, 8.0, roughness * roughness);
    float normFactor = (specPower + 8.0) / 25.1327;
    float spec = pow(max(dot(N, H), 0.0), specPower) * normFactor * 0.20;

    vec3 kD = (1.0 - F) * (1.0 - metallic);
    vec3 direct = (kD * baseColor * 0.86 + F * spec * 1.55) * uSunColor * NdotL;

    // Hemisphere ambient / sky GI + soft contact ground AO for buildings, gear & shoes
    float hemi = N.y * 0.5 + 0.5;
    float groundAO = mix(0.76, 1.0, smoothstep(0.0, 2.2, vWorldPos.y));
    if (isHorizontal > 0.9 && vWorldPos.y < 0.25) groundAO = 1.0;
    vec3 ambient = mix(uGroundBounce, uSkyColor, hemi) * baseColor * (0.68 + 0.25 * (1.0 - metallic)) * groundAO;

    // Metallic sky reflection, clearcoat & wet runway mirror sheen
    vec3 R = reflect(-V, N);
    float skyReflMix = clamp(R.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 envRefl = mix(uFogColor * 0.65, uSkyColor * 1.42 + uSunColor * pow(max(dot(R, L), 0.0), 36.0) * 0.52, skyReflMix);
    float clearcoat = smoothstep(0.18, 0.35, 1.0 - roughness) * 0.18;
    vec3 reflTerm = envRefl * (F + clearcoat) * (1.0 - roughness * 0.78) * (0.62 + metallic * 0.90 + wetAmt * 0.88);

    // Subtle atmospheric rim light for aircraft silhouette readability at dusk/night
    float rim = pow(1.0 - cosTheta, 3.0) * (0.20 + uNightFactor * 0.24);
    vec3 rimLight = mix(uSkyColor, uSunColor, 0.25) * rim * (0.5 + metallic * 0.55);

    // Aircraft landing light pool on ground/runway ahead
    vec3 spotLight = vec3(0.0);
    if (uLandingLightOn > 0.5) {
        vec3 toFrag = vWorldPos - uLandingLightPos;
        float dist = length(toFrag);
        if (dist < 180.0 && dist > 1.0) {
            vec3 dir = toFrag / dist;
            float cone = smoothstep(0.84, 0.96, dot(dir, normalize(uLandingLightDir)));
            float atten = 1.0 / (1.0 + dist * dist * 0.0012);
            spotLight = vec3(1.0, 0.96, 0.84) * cone * atten * (1.2 + uNightFactor * 2.2) * max(dot(N, -dir), 0.15) * baseColor;
        }
    }

    // Emissive lights boost cleanly at night without washing out day
    vec3 emis = baseColor * emissive * (1.1 + uNightFactor * 1.35);

    // Distant lightning illumination flash
    vec3 bolt = baseColor * vec3(0.75, 0.86, 1.0) * uLightning * 1.4;

    vec3 color = ambient + direct + reflTerm + rimLight + spotLight + emis + bolt;

    // Exponential squared atmospheric fog
    float distCam = length(uCamPos - vWorldPos);
    float fogFactor = 1.0 - exp(-pow(distCam * uFogDensity, 1.6));
    fogFactor = clamp(fogFactor, 0.0, 0.94);
    // Keep glowing emissive lights slightly sharper through fog for realism
    fogFactor *= mix(1.0, 0.32, clamp(emissive * 0.65, 0.0, 1.0));
    color = mix(color, uFogColor, fogFactor);

    // ACES-inspired filmic tone mapping so whites never blow out and nights stay rich
    color = (color * (2.51 * color + 0.03)) / (color * (2.43 * color + 0.59) + 0.14);
    color = clamp(pow(max(color, 0.0), vec3(1.0 / 1.05)), 0.0, 1.0);

    fragColor = vec4(color, uAlpha);
}
"""

    /**
     * Atmospheric Sky Dome Shader with sun disc, Mie scatter glow, horizon haze, moon & stars.
     */
    const val SKY_VERT = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
uniform mat4 uViewProjNoTrans;
out vec3 vDir;
void main() {
    vDir = normalize(aPos);
    vec4 clip = uViewProjNoTrans * vec4(aPos, 1.0);
    gl_Position = clip.xyww;
}
"""

    const val SKY_FRAG = """#version 300 es
precision highp float;
in vec3 vDir;
uniform vec3 uSunDir;
uniform vec3 uZenithColor;
uniform vec3 uHorizonColor;
uniform vec3 uSunGlowColor;
uniform float uNightFactor;
uniform float uCloudCoverage;
uniform float uTime;
uniform float uLightning;
out vec4 fragColor;

float hash2(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash2(i), hash2(i + vec2(1.0, 0.0)), u.x),
        mix(hash2(i + vec2(0.0, 1.0)), hash2(i + vec2(1.0, 1.0)), u.x),
        u.y
    );
}

float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * noise(p);
        p *= 2.04;
        a *= 0.5;
    }
    return v;
}

void main() {
    vec3 dir = normalize(vDir);
    float up = clamp(dir.y, -0.2, 1.0);
    float grad = pow(clamp(up, 0.0, 1.0), 0.52);
    vec3 col = mix(uHorizonColor, uZenithColor, grad);

    // Subtle below-horizon blend
    if (dir.y < 0.0) {
        col = mix(uHorizonColor, uHorizonColor * 0.62, clamp(-dir.y * 5.0, 0.0, 1.0));
    }

    // Sun glow & disc
    vec3 sunD = normalize(uSunDir);
    float sunDot = max(dot(dir, sunD), 0.0);
    float sunMie = pow(sunDot, 12.0) * 0.42 + pow(sunDot, 180.0) * 0.9;
    float sunDisc = smoothstep(0.9990, 0.9997, sunDot);
    float sunVis = smoothstep(-0.08, 0.12, sunD.y);
    col += uSunGlowColor * (sunMie + sunDisc * 2.2) * sunVis;

    // Moon glow at night
    vec3 moonD = normalize(vec3(-sunD.x, max(-sunD.y, 0.25), -sunD.z));
    float moonDot = max(dot(dir, moonD), 0.0);
    float moonDisc = smoothstep(0.9985, 0.9994, moonDot);
    col += vec3(0.75, 0.85, 1.0) * (pow(moonDot, 24.0) * 0.18 + moonDisc * 1.1) * uNightFactor;

    // Stars at night
    if (uNightFactor > 0.1 && dir.y > 0.05) {
        vec2 suv = dir.xz / (dir.y + 0.35) * 85.0;
        float star = pow(hash2(floor(suv)), 24.0);
        float twinkle = 0.65 + 0.35 * sin(uTime * 2.5 + hash2(floor(suv)) * 60.0);
        col += vec3(0.85, 0.92, 1.0) * star * twinkle * uNightFactor * smoothstep(0.05, 0.35, dir.y);
    }

    // Procedural dual-layer clouds (low cumulus + high wispy cirrus) blended smoothly across sky dome
    if (dir.y > 0.02 && uCloudCoverage > 0.05) {
        float fade = smoothstep(0.02, 0.20, dir.y);
        // Wispy cirrus layer
        vec2 cirrusUv = dir.xz / (dir.y + 0.28) * 2.6 + vec2(uTime * 0.008, -uTime * 0.003);
        float cHigh = smoothstep(0.54, 0.86, fbm(cirrusUv * vec2(1.4, 0.65))) * 0.32 * fade;
        vec3 cirrusCol = mix(vec3(0.95, 0.97, 1.0), uSunGlowColor * 1.15, pow(sunDot, 2.0) * 0.5);
        col = mix(col, cirrusCol, cHigh * (1.0 - uNightFactor * 0.75));

        // Billowing cumulus layer with directional sunlight rim
        vec2 cuv = dir.xz / (dir.y + 0.18) * 1.45 + vec2(uTime * 0.012, uTime * 0.005);
        float n = fbm(cuv);
        float edge = 1.0 - uCloudCoverage * 0.72;
        float cloud = smoothstep(edge - 0.12, edge + 0.28, n);
        float litGrad = smoothstep(edge - 0.05, edge + 0.35, fbm(cuv + sunD.xz * 0.08));
        vec3 cloudLit = mix(vec3(0.94, 0.96, 1.0), uSunGlowColor * 1.18, pow(sunDot, 3.0) * 0.48);
        vec3 cloudDark = mix(uHorizonColor * 0.72, vec3(0.16, 0.21, 0.30), uNightFactor * 0.75 + uCloudCoverage * 0.28);
        vec3 cloudCol = mix(cloudDark, cloudLit, clamp(0.32 + (1.0 - litGrad) * 0.38 + sunD.y * 0.55 + uLightning * 0.9, 0.16, 1.0));
        col = mix(col, cloudCol, cloud * fade * clamp(uCloudCoverage * 1.18, 0.0, 0.90));
    }

    // Lightning sky glow
    col += vec3(0.45, 0.6, 0.9) * uLightning * 0.65;

    fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
"""

    /**
     * Animated Ocean Shader with multi-octave wave normal perturbation, Fresnel reflection,
     * deep-to-shallow tint, and sparkling sun specular highlight.
     */
    const val OCEAN_VERT = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
uniform mat4 uMVP;
uniform mat4 uModel;
uniform float uTime;
out vec3 vWorldPos;
void main() {
    vec4 wp = uModel * vec4(aPos, 1.0);
    wp.y += sin(wp.x * 0.018 + uTime * 0.9) * 0.4 + cos(wp.z * 0.022 + uTime * 0.7) * 0.35;
    vWorldPos = wp.xyz;
    gl_Position = uMVP * wp;
}
"""

    const val OCEAN_FRAG = """#version 300 es
precision highp float;
in vec3 vWorldPos;
uniform vec3 uCamPos;
uniform vec3 uSunDir;
uniform vec3 uSunColor;
uniform vec3 uSkyColor;
uniform vec3 uFogColor;
uniform float uFogDensity;
uniform float uTime;
out vec4 fragColor;

void main() {
    vec2 p = vWorldPos.xz;
    // 4-octave directional Gerstner-inspired wave normals
    float w1 = cos(p.x * 0.055 + p.y * 0.018 + uTime * 1.45) * 0.068;
    float w2 = sin(p.y * 0.082 - p.x * 0.024 - uTime * 1.18) * 0.056;
    float w3 = cos((p.x + p.y) * 0.175 + uTime * 2.15) * 0.032;
    float w4 = sin((p.x * 0.29 - p.y * 0.24) - uTime * 2.85) * 0.018;
    vec3 N = normalize(vec3(w1 + w3 + w4, 1.0, w2 + w3 - w4));
    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 L = normalize(uSunDir);
    vec3 H = normalize(L + V);

    float fresnel = pow(1.0 - max(dot(N, V), 0.0), 4.2);
    vec3 deepWater = vec3(0.015, 0.09, 0.20);
    vec3 midWater = vec3(0.03, 0.19, 0.32);
    vec3 shallowWater = vec3(0.06, 0.32, 0.42);
    float distCenter = length(p);
    vec3 waterBase = mix(shallowWater, midWater, smoothstep(700.0, 2200.0, distCenter));
    waterBase = mix(waterBase, deepWater, smoothstep(2200.0, 5600.0, distCenter));

    // Coastal foam pulse + offshore wind whitecaps
    float coastFoam = smoothstep(0.90, 1.0, sin(distCenter * 0.08 - uTime * 1.8)) * smoothstep(2800.0, 1100.0, distCenter) * 0.22;
    float whitecap = smoothstep(0.115, 0.165, abs(w1) + abs(w2) + abs(w3)) * 0.16;

    vec3 col = mix(waterBase, uSkyColor * 0.88, clamp(fresnel * 0.82 + 0.08, 0.0, 0.94));
    float specBroad = pow(max(dot(N, H), 0.0), 42.0) * 0.22;
    float specSharp = pow(max(dot(N, H), 0.0), 220.0) * 1.85;
    col += uSunColor * (specBroad + specSharp) + vec3(0.82, 0.90, 0.96) * (coastFoam + whitecap);

    float fogFactor = 1.0 - exp(-pow(length(uCamPos - vWorldPos) * uFogDensity, 1.55));
    col = mix(col, uFogColor, clamp(fogFactor, 0.0, 0.96));
    fragColor = vec4(col, 0.94);
}
"""

    /**
     * Weather Particle Shader (Rain streaks, Snowflakes, Dust wisps).
     */
    const val PARTICLE_VERT = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
uniform mat4 uVP;
uniform float uPointSize;
void main() {
    gl_Position = uVP * vec4(aPos, 1.0);
    gl_PointSize = clamp(uPointSize / max(gl_Position.w * 0.04, 0.6), 1.5, 16.0);
}
"""

    const val PARTICLE_FRAG = """#version 300 es
precision highp float;
uniform vec4 uColor;
uniform float uStreak;
out vec4 fragColor;
void main() {
    vec2 uv = gl_PointCoord - 0.5;
    float shape = uStreak > 0.5
        ? smoothstep(0.14, 0.0, abs(uv.x)) * smoothstep(0.5, 0.0, abs(uv.y))
        : smoothstep(0.5, 0.1, length(uv));
    if (shape < 0.02) discard;
    fragColor = vec4(uColor.rgb, uColor.a * shape);
}
"""
}
