package com.example.ui.render3d

import android.opengl.GLES30
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer

object MedievalShaders {

    private const val TAG = "MedievalShaders"

    fun createFloatBuffer(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(data)
                position(0)
            }

    fun createIntBuffer(data: IntArray): IntBuffer =
        ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asIntBuffer()
            .apply {
                put(data)
                position(0)
            }

    fun uploadStaticFloatBuffer(data: FloatArray, target: Int = GLES30.GL_ARRAY_BUFFER): Pair<Int, Int> {
        val ids = IntArray(1)
        GLES30.glGenBuffers(1, ids, 0)
        val buf = createFloatBuffer(data)
        GLES30.glBindBuffer(target, ids[0])
        GLES30.glBufferData(target, data.size * 4, buf, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(target, 0)
        return ids[0] to data.size
    }

    fun uploadStaticIndexBuffer(indices: IntArray): Pair<Int, Int> {
        val ids = IntArray(1)
        GLES30.glGenBuffers(1, ids, 0)
        val buf = createIntBuffer(indices)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ids[0])
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, indices.size * 4, buf, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
        return ids[0] to indices.size
    }

    fun compileProgram(vertSrc: String, fragSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            Log.e(TAG, "Program link error: ${GLES30.glGetProgramInfoLog(prog)}")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }

    fun deleteProgram(programId: Int) {
        if (programId != 0 && hasValidGlContext() && GLES30.glIsProgram(programId)) {
            GLES30.glDeleteProgram(programId)
        }
    }

    private fun compileShader(type: Int, src: String): Int {
        val sh = GLES30.glCreateShader(type)
        GLES30.glShaderSource(sh, src)
        GLES30.glCompileShader(sh)
        val compiled = IntArray(1)
        GLES30.glGetShaderiv(sh, GLES30.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            Log.e(TAG, "Shader compile error ($type): ${GLES30.glGetShaderInfoLog(sh)}")
        }
        return sh
    }

    private const val GLSL_SKY_COMMON = """
        const float PI = 3.14159265;

        float hash21(vec2 p) {
            p = fract(p * vec2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        float valueNoise(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            vec2 u = f * f * (3.0 - 2.0 * f);
            float a = hash21(i);
            float b = hash21(i + vec2(1.0, 0.0));
            float c = hash21(i + vec2(0.0, 1.0));
            float d = hash21(i + vec2(1.0, 1.0));
            return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
        }

        float fbm2(vec2 p) {
            mat2 rot = mat2(0.80, -0.60, 0.60, 0.80);
            float v = 0.55 * valueNoise(p);
            v += 0.30 * valueNoise(rot * p * 2.04 + vec2(13.1, 7.7));
            return v;
        }

        float fbm3(vec2 p) {
            float v = 0.0;
            float amp = 0.5;
            mat2 rot = mat2(0.80, -0.60, 0.60, 0.80);
            for (int i = 0; i < 3; i++) {
                v += amp * valueNoise(p);
                p = rot * p * 2.04 + vec2(13.1, 7.7);
                amp *= 0.5;
            }
            return v;
        }

        float fbm4(vec2 p) {
            float v = 0.0;
            float amp = 0.5;
            mat2 rot = mat2(0.80, -0.60, 0.60, 0.80);
            for (int i = 0; i < 4; i++) {
                v += amp * valueNoise(p);
                p = rot * p * 2.03 + vec2(9.4, 17.2);
                amp *= 0.5;
            }
            return v;
        }

        vec3 acesToneMap(vec3 x) {
            const float a = 2.51;
            const float b = 0.03;
            const float c = 2.43;
            const float d = 0.59;
            const float e = 0.14;
            return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
        }
    """

    private const val GLSL_COMMON_FUNCTIONS = """
        $GLSL_SKY_COMMON

        float sampleShadowPcf4(highp sampler2D shadowTex, vec4 lightSpacePos, float ndotl) {
            vec3 proj = lightSpacePos.xyz / max(lightSpacePos.w, 0.0001);
            proj = proj * 0.5 + 0.5;
            if (proj.x < 0.01 || proj.x > 0.99 || proj.y < 0.01 || proj.y > 0.99 || proj.z > 0.999) {
                return 1.0;
            }
            float bias = max(0.0016 * (1.0 - abs(ndotl)), 0.00045);
            float curDepth = proj.z - bias;
            vec2 texel = 1.15 / vec2(textureSize(shadowTex, 0));
            float occ = 0.0;
            occ += (curDepth > texture(shadowTex, proj.xy + vec2(-0.78, -0.32) * texel).r) ? 1.0 : 0.0;
            occ += (curDepth > texture(shadowTex, proj.xy + vec2( 0.78,  0.32) * texel).r) ? 1.0 : 0.0;
            occ += (curDepth > texture(shadowTex, proj.xy + vec2(-0.32,  0.78) * texel).r) ? 1.0 : 0.0;
            occ += (curDepth > texture(shadowTex, proj.xy + vec2( 0.32, -0.78) * texel).r) ? 1.0 : 0.0;
            return 1.0 - (occ * 0.25) * 0.80;
        }

        vec3 perturbNormalTBN(vec3 N, vec3 worldPos, vec2 uv, highp sampler2DArray texArr, float layerIdx, float centerLuma, float strength) {
            if (strength <= 0.001) return N;
            vec3 dPosX = dFdx(worldPos);
            vec3 dPosY = dFdy(worldPos);
            vec2 dUvX = dFdx(uv);
            vec2 dUvY = dFdy(uv);

            float eps = 1.0 / 512.0;
            float hC = centerLuma;
            float hU = dot(texture(texArr, vec3(uv + vec2(eps, 0.0), layerIdx)).rgb, vec3(0.299, 0.587, 0.114));
            float hV = dot(texture(texArr, vec3(uv + vec2(0.0, eps), layerIdx)).rgb, vec3(0.299, 0.587, 0.114));
            float dHu = (hC - hU) * strength;
            float dHv = (hC - hV) * strength;

            vec3 dp2perp = cross(dPosY, N);
            vec3 dp1perp = cross(N, dPosX);
            vec3 T = dp2perp * dUvX.x + dp1perp * dUvY.x;
            vec3 B = dp2perp * dUvX.y + dp1perp * dUvY.y;
            float invmax = inversesqrt(max(dot(T, T), dot(B, B)) + 1e-8);
            return normalize(N + (T * dHu + B * dHv) * invmax);
        }

        vec3 pbrDirect(vec3 N, vec3 V, vec3 L, vec3 albedo, float metallic, float roughness, vec3 lightColor) {
            vec3 H = normalize(V + L);
            float NdotL = max(dot(N, L), 0.0);
            float NdotV = max(dot(N, V), 0.001);
            float NdotH = max(dot(N, H), 0.0);
            float VdotH = max(dot(V, H), 0.0);

            vec3 F0 = mix(vec3(0.04), albedo, metallic);
            vec3 F = F0 + (1.0 - F0) * pow(clamp(1.0 - VdotH, 0.0, 1.0), 5.0);

            float r = clamp(roughness, 0.08, 1.0);
            float a = r * r;
            float a2 = a * a;
            float denom = NdotH * NdotH * (a2 - 1.0) + 1.0;
            float D = a2 / (PI * denom * denom + 0.0001);

            float k = (r + 1.0);
            k = (k * k) / 8.0;
            float G = (NdotV / (NdotV * (1.0 - k) + k)) * (NdotL / (NdotL * (1.0 - k) + k));

            vec3 spec = (D * G * F) / max(4.0 * NdotV * NdotL, 0.001);
            vec3 kD = (1.0 - F) * (1.0 - metallic);
            return (kD * albedo / PI + spec) * lightColor * NdotL;
        }
    """

    class SkyProgram {
        val programId: Int
        val uInvVpLoc: Int
        val uSunDirLoc: Int
        val uZenithColorLoc: Int
        val uHorizonColorLoc: Int
        val uTimeLoc: Int

        init {
            val vert = """
                #version 300 es
                precision highp float;
                layout(location = 0) in vec2 aNdc;
                out vec2 vNdc;
                void main() {
                    vNdc = aNdc;
                    gl_Position = vec4(aNdc, 0.9999, 1.0);
                }
            """.trimIndent()
            val frag = """
                #version 300 es
                precision highp float;
                in vec2 vNdc;
                uniform mat4 uInvVp;
                uniform vec3 uSunDir;
                uniform vec3 uZenithColor;
                uniform vec3 uHorizonColor;
                uniform float uTime;
                out vec4 fragColor;
                $GLSL_SKY_COMMON
                void main() {
                    vec4 nearPt = uInvVp * vec4(vNdc, -1.0, 1.0);
                    vec4 farPt = uInvVp * vec4(vNdc, 1.0, 1.0);
                    vec3 ray = normalize(farPt.xyz / farPt.w - nearPt.xyz / nearPt.w);
                    vec3 sunDir = normalize(uSunDir);

                    vec3 zenithLin = pow(max(uZenithColor, vec3(0.01)), vec3(2.2));
                    vec3 horizonLin = pow(max(uHorizonColor, vec3(0.01)), vec3(2.2));

                    // Rayleigh & Mie sky scattering gradient
                    float elev = clamp(ray.y, 0.0, 1.0);
                    vec3 sky = mix(horizonLin, zenithLin, pow(elev, 0.48));

                    float sunDot = max(dot(ray, sunDir), 0.0);
                    vec3 sunTint = mix(vec3(1.0, 0.66, 0.36), vec3(1.0, 0.95, 0.86), clamp(sunDir.y * 1.8, 0.0, 1.0));
                    float mieScatter = pow(sunDot, 5.0) * 0.24 + pow(sunDot, 28.0) * 0.36;
                    float sunDisc = smoothstep(0.9985, 0.9996, sunDot);
                    sky += sunTint * mieScatter * (1.0 - elev * 0.45);

                    float cloudCover = 0.0;
                    if (ray.y > 0.012) {
                        vec2 uv = ray.xz / (ray.y + 0.14);
                        vec2 wind = vec2(uTime * 0.0085, uTime * 0.0032);
                        // Domain-warped volumetric cumulus deck
                        float warp = fbm3(uv * 0.42 + wind * 0.5);
                        vec2 cuv = uv * 0.58 + wind + vec2(warp * 0.45, -warp * 0.32);
                        float d0 = fbm4(cuv);
                        float dLit = fbm4(cuv + sunDir.xz * 0.14);
                        float horizonFade = smoothstep(0.015, 0.16, ray.y);
                        float density = smoothstep(0.46, 0.80, d0) * horizonFade;
                        float selfShadow = clamp((d0 - dLit) * 2.4 + 0.62, 0.18, 1.0);

                        vec3 cloudShadow = mix(horizonLin * 0.68, zenithLin * 0.62, 0.45);
                        vec3 cloudBright = mix(horizonLin * 1.32, sunTint * 1.55, 0.52) + sunTint * pow(sunDot, 7.0) * 0.45;
                        vec3 cloudCol = mix(cloudShadow, cloudBright, selfShadow);
                        sky = mix(sky, cloudCol, density * 0.78);
                        cloudCover = density * 0.82;

                        // Delicate high-altitude cirrus streaks
                        float cirrus = smoothstep(0.56, 0.86, fbm3(uv * 1.35 + wind * 1.4 + vec2(3.7, 1.2)));
                        sky = mix(sky, horizonLin * 1.28 + sunTint * 0.28, cirrus * horizonFade * 0.22);
                    }

                    // Add sun disc occluded softly by thick clouds
                    sky += sunTint * (sunDisc * 2.6 * (1.0 - cloudCover * 0.85));

                    // Distant hazy mountain & wooded ridge silhouette along the horizon
                    float azim = atan(ray.z, ray.x);
                    float ridgeNoise = fbm4(vec2(azim * 3.8 + 1.4, 2.3)) * 0.068
                                     + fbm3(vec2(azim * 9.5 - 3.1, 5.7)) * 0.022;
                    float ridgeH = 0.012 + ridgeNoise;
                    if (ray.y < ridgeH + 0.018 && ray.y > -0.08) {
                        float ridgeMask = smoothstep(ridgeH + 0.005, ridgeH - 0.006, ray.y);
                        float ridgeSlope = clamp((ridgeH - ray.y) / 0.045, 0.0, 1.0);
                        vec3 ridgeBase = mix(horizonLin * 0.60, horizonLin * 0.44, ridgeSlope);
                        vec3 ridgeMist = mix(ridgeBase, horizonLin, 0.70 - ridgeSlope * 0.12);
                        sky = mix(sky, ridgeMist, ridgeMask);
                    }

                    // Soft misty horizon veil matching ground atmospheric fog
                    float mistBand = exp(-max(ray.y, 0.0) * 14.0);
                    sky = mix(sky, horizonLin * (1.0 + sunTint * mieScatter * 0.35), mistBand * 0.65);

                    vec3 mapped = acesToneMap(sky);
                    fragColor = vec4(pow(mapped, vec3(1.0 / 2.2)), 1.0);
                }
            """.trimIndent()
            programId = compileProgram(vert, frag)
            uInvVpLoc = GLES30.glGetUniformLocation(programId, "uInvVp")
            uSunDirLoc = GLES30.glGetUniformLocation(programId, "uSunDir")
            uZenithColorLoc = GLES30.glGetUniformLocation(programId, "uZenithColor")
            uHorizonColorLoc = GLES30.glGetUniformLocation(programId, "uHorizonColor")
            uTimeLoc = GLES30.glGetUniformLocation(programId, "uTime")
        }
    }

    class ShadowInstancedProgram {
        val programId: Int
        val uLightVpLoc: Int
        val uTexArrayLoc: Int
        val uTimeLoc: Int

        init {
            val vert = """
                #version 300 es
                precision highp float;
                layout(location = 0) in vec3 aPos;
                layout(location = 2) in vec2 aUv;
                layout(location = 4) in float aMatLayer;
                layout(location = 5) in vec4 iM0;
                layout(location = 6) in vec4 iM1;
                layout(location = 7) in vec4 iM2;
                layout(location = 8) in vec4 iM3;
                layout(location = 10) in vec4 iFx;
                uniform mat4 uLightVp;
                uniform float uTime;
                out vec2 vUv;
                out float vMatLayer;
                void main() {
                    mat4 M = mat4(iM0, iM1, iM2, iM3);
                    vec3 lp = aPos;
                    bool swayFoliage = (abs(aMatLayer - 10.0) < 0.5 || abs(aMatLayer - 12.0) < 0.5 || abs(aMatLayer - 14.0) < 0.5);
                    if (swayFoliage) {
                        float sway = sin(uTime * 2.1 + iFx.z + lp.x * 1.4) * clamp(lp.y * 0.14, 0.0, 0.24);
                        lp.x += sway;
                    }
                    vUv = aUv;
                    vMatLayer = aMatLayer;
                    gl_Position = uLightVp * (M * vec4(lp, 1.0));
                }
            """.trimIndent()
            val frag = """
                #version 300 es
                precision highp float;
                precision highp sampler2DArray;
                in vec2 vUv;
                in float vMatLayer;
                uniform sampler2DArray uTexArray;
                void main() {
                    float layerIdx = floor(vMatLayer + 0.5);
                    if (abs(layerIdx - 13.0) < 0.5) discard;
                    bool isFoliage = (abs(layerIdx - 10.0) < 0.5 || abs(layerIdx - 12.0) < 0.5 || abs(layerIdx - 14.0) < 0.5);
                    if (isFoliage) {
                        float a = texture(uTexArray, vec3(vUv, layerIdx)).a;
                        if (a < 0.36) discard;
                    }
                }
            """.trimIndent()
            programId = compileProgram(vert, frag)
            uLightVpLoc = GLES30.glGetUniformLocation(programId, "uLightVp")
            uTexArrayLoc = GLES30.glGetUniformLocation(programId, "uTexArray")
            uTimeLoc = GLES30.glGetUniformLocation(programId, "uTime")
        }
    }

    /**
     * Multi-layer splatted medieval terrain shader:
     * aSplat = vec4(grassWeight, soilWeight, rockWeight, snowOrSandWeight)
     * Blends meadow grass, loamy soil/pebbles, stone/rock scree, and alpine snow/sand seamlessly
     * using world-space FBM breakup, height-weighted splat sharpening, and analytical micro-relief normals.
     */
    class TerrainProgram {
        val programId: Int
        val uVpLoc: Int
        val uLightVpLoc: Int
        val uCamPosLoc: Int
        val uSunDirLoc: Int
        val uSunColorLoc: Int
        val uAmbientSkyLoc: Int
        val uAmbientGroundLoc: Int
        val uFogColorLoc: Int
        val uFogDensityLoc: Int
        val uUvScaleLoc: Int
        val uTimeLoc: Int
        val uWaterLevelLoc: Int
        val uTexArrayLoc: Int
        val uShadowMapLoc: Int

        init {
            val vert = """
                #version 300 es
                precision highp float;
                layout(location = 0) in vec3 aPos;
                layout(location = 1) in vec3 aNorm;
                layout(location = 2) in vec3 aColor;
                layout(location = 3) in vec4 aSplat;

                uniform mat4 uVp;
                uniform mat4 uLightVp;

                out vec3 vWorldPos;
                out vec3 vNorm;
                out vec3 vColor;
                out vec4 vSplat;
                out vec4 vLightPos;

                void main() {
                    vWorldPos = aPos;
                    vNorm = aNorm;
                    vColor = aColor;
                    vSplat = aSplat;
                    vLightPos = uLightVp * vec4(aPos, 1.0);
                    gl_Position = uVp * vec4(aPos, 1.0);
                }
            """.trimIndent()

            val frag = """
                #version 300 es
                precision highp float;
                precision highp sampler2D;
                precision highp sampler2DArray;

                in vec3 vWorldPos;
                in vec3 vNorm;
                in vec3 vColor;
                in vec4 vSplat;
                in vec4 vLightPos;

                uniform vec3 uCamPos;
                uniform vec3 uSunDir;
                uniform vec3 uSunColor;
                uniform vec3 uAmbientSky;
                uniform vec3 uAmbientGround;
                uniform vec3 uFogColor;
                uniform float uFogDensity;
                uniform float uUvScale;
                uniform float uTime;
                uniform float uWaterLevel;
                uniform sampler2DArray uTexArray;
                uniform sampler2D uShadowMap;

                out vec4 fragColor;

                $GLSL_COMMON_FUNCTIONS

                vec3 sampleAntiTiled(vec2 uv, float layer) {
                    vec2 cell = floor(uv * 0.32);
                    float rnd = hash21(cell);
                    float ang = rnd * 6.283185;
                    float ca = cos(ang);
                    float sa = sin(ang);
                    vec2 uvB = vec2(uv.x * ca - uv.y * sa, uv.x * sa + uv.y * ca) * 1.17 + vec2(rnd * 0.43, rnd * 0.71);
                    float blend = smoothstep(0.22, 0.78, valueNoise(uv * 0.38 + 5.7));
                    vec3 texA = texture(uTexArray, vec3(uv, layer)).rgb;
                    vec3 texB = texture(uTexArray, vec3(uvB, layer)).rgb;
                    return mix(texA, texB, blend * 0.55);
                }

                void main() {
                    vec3 N = normalize(vNorm);
                    vec3 V = normalize(uCamPos - vWorldPos);
                    vec3 L = normalize(uSunDir);
                    vec3 fogLin = pow(max(uFogColor, vec3(0.01)), vec3(2.2));
                    float dist = length(uCamPos - vWorldPos);

                    // Realistic shallow-to-deep medieval ocean & river water
                    if (vWorldPos.y <= uWaterLevel + 0.35) {
                        float depth = max(uWaterLevel + 0.35 - vWorldPos.y, 0.0);
                        vec2 wUv1 = vWorldPos.xz * 0.052 + vec2(uTime * 0.22, uTime * 0.14);
                        vec2 wUv2 = vWorldPos.xz * 0.110 + vec2(-uTime * 0.17, uTime * 0.26);
                        float hC = fbm3(wUv1) * 0.6 + fbm3(wUv2) * 0.4;
                        float hX = fbm3(wUv1 + vec2(0.08, 0.0)) * 0.6 + fbm3(wUv2 + vec2(0.14, 0.0)) * 0.4;
                        float hZ = fbm3(wUv1 + vec2(0.0, 0.08)) * 0.6 + fbm3(wUv2 + vec2(0.0, 0.14)) * 0.4;
                        vec3 Nw = normalize(vec3((hC - hX) * 2.2, 1.0, (hC - hZ) * 2.2));

                        float fresnel = pow(1.0 - max(dot(Nw, V), 0.0), 4.2);
                        vec3 shallowCol = pow(vec3(0.16, 0.34, 0.38), vec3(2.2));
                        vec3 deepCol = pow(vec3(0.06, 0.16, 0.24), vec3(2.2));
                        vec3 waterBase = mix(shallowCol, deepCol, clamp(depth * 0.45, 0.0, 1.0));
                        vec3 skyReflect = mix(fogLin, uAmbientSky * 1.15, 0.62);
                        vec3 waterCol = mix(waterBase, skyReflect, clamp(fresnel * 0.85 + 0.08, 0.0, 0.92));

                        vec3 H = normalize(V + L);
                        float sunGlint = pow(max(dot(Nw, H), 0.0), 160.0) * 1.9;
                        float shoreFoam = smoothstep(0.65, 0.04, depth) * (0.28 + 0.20 * sin(uTime * 2.6 + vWorldPos.x * 0.14));
                        vec3 litWater = waterCol + uSunColor * sunGlint + vec3(shoreFoam) * (uAmbientSky + uSunColor * 0.3);

                        float fog = 1.0 - exp(-pow(dist * uFogDensity, 1.38));
                        litWater = mix(litWater, fogLin, clamp(fog, 0.0, 0.95));
                        fragColor = vec4(pow(acesToneMap(litWater), vec3(1.0 / 2.2)), 1.0);
                        return;
                    }

                    vec2 uv = vWorldPos.xz * uUvScale;

                    // World-space organic FBM breakup so soil, gravel & grass weave naturally
                    float macroPatch = fbm4(vWorldPos.xz * 0.016);
                    float mesoSoil = fbm3(vWorldPos.xz * 0.095 + vec2(4.2, -2.9));
                    float microDetail = valueNoise(vWorldPos.xz * 0.58);
                    float steep = smoothstep(0.32, 0.78, 1.0 - clamp(N.y, 0.0, 1.0));

                    // Start from vertex splats and break up transitions organically with FBM
                    float wGrass = vSplat.x;
                    float wSoil = vSplat.y;
                    float wRock = vSplat.z;
                    float wSnowSand = vSplat.w;

                    // Natural bare earth patches & thin turf in meadows
                    float naturalSoilReveal = smoothstep(0.56, 0.78, mesoSoil * 0.75 + macroPatch * 0.30) * wGrass;
                    wGrass = max(0.0, wGrass - naturalSoilReveal * 0.62);
                    wSoil += naturalSoilReveal * 0.62;

                    // Automatic craggy rock outcrop reveal on steeper hills & ridge lines
                    wRock += steep * 1.15;
                    wGrass *= (1.0 - steep * 0.85);
                    wSoil *= (1.0 - steep * 0.45);

                    // Sample dual-scale textures only for active splat layers
                    vec3 grassTex = (wGrass > 0.005) ? sampleAntiTiled(uv, 0.0) : vec3(0.0);
                    vec3 soilTex = (wSoil > 0.005) ? sampleAntiTiled(uv * 1.18, 1.0) : vec3(0.0);
                    vec3 rockTex = (wRock > 0.005 || wSnowSand > 0.005) ? sampleAntiTiled(uv * 0.82, 5.0) : vec3(0.0);
                    vec3 snowTex = (wSnowSand > 0.005) ? sampleAntiTiled(uv * 0.95, 6.0) : vec3(0.0);

                    // Height-blended splat sharpening (pebbles/rock poke through soil, grass roots hug low soil)
                    float hGrass = dot(grassTex, vec3(0.3, 0.55, 0.15));
                    float hSoil = dot(soilTex, vec3(0.4, 0.4, 0.2));
                    float hRock = dot(rockTex, vec3(0.33, 0.34, 0.33));
                    float hSnow = dot(snowTex, vec3(0.33, 0.34, 0.33));

                    float s0 = max(wGrass, 0.0) * (0.65 + hGrass * 0.65);
                    float s1 = max(wSoil, 0.0) * (0.65 + hSoil * 0.70);
                    float s2 = max(wRock, 0.0) * (0.65 + hRock * 0.75);
                    float s3 = max(wSnowSand, 0.0) * (0.65 + hSnow * 0.65);

                    float maxS = max(max(s0, s1), max(s2, s3));
                    float depthSharpen = 0.26;
                    s0 = max(s0 - (maxS - depthSharpen), 0.0);
                    s1 = max(s1 - (maxS - depthSharpen), 0.0);
                    s2 = max(s2 - (maxS - depthSharpen), 0.0);
                    s3 = max(s3 - (maxS - depthSharpen), 0.0);
                    float sumS = max(s0 + s1 + s2 + s3, 0.0001);
                    s0 /= sumS; s1 /= sumS; s2 /= sumS; s3 /= sumS;

                    // Blend soil-tinted base hues naturally (warm dry earth vs damp humus vs lush grass)
                    vec3 grassColored = grassTex * vColor * mix(vec3(0.84, 0.88, 0.72), vec3(1.06, 0.98, 0.78), smoothstep(0.35, 0.75, macroPatch));
                    vec3 soilColored = soilTex * mix(vec3(0.76, 0.68, 0.58), vec3(1.05, 0.96, 0.86), mesoSoil);
                    vec3 rockColored = rockTex * mix(vec3(0.78, 0.77, 0.73), vColor * 1.15, 0.35);
                    vec3 snowSandColored = mix(rockTex * vec3(1.12, 0.98, 0.74), snowTex, smoothstep(0.65, 0.92, hSnow * (vColor.b + 0.15)));

                    vec3 blendedSrgb = grassColored * s0 + soilColored * s1 + rockColored * s2 + snowSandColored * s3;
                    // Subtle micro-grit detail variation without darkening
                    blendedSrgb *= mix(0.88, 1.12, microDetail);
                    vec3 albedo = pow(clamp(blendedSrgb, 0.0, 1.0), vec3(2.2));

                    // Analytical micro-bump normal from world-space height + blended texture relief
                    float luma = dot(blendedSrgb, vec3(0.299, 0.587, 0.114));
                    float reliefStrength = mix(1.45, 2.65, clamp(s1 + s2 * 1.2, 0.0, 1.0));
                    vec3 texGrad = vec3(dFdx(luma), 0.0, dFdy(luma)) * reliefStrength;
                    float fbmE = 0.35;
                    float fC = fbm2(vWorldPos.xz * 0.42);
                    float fX = fbm2(vWorldPos.xz * 0.42 + vec2(fbmE, 0.0));
                    float fZ = fbm2(vWorldPos.xz * 0.42 + vec2(0.0, fbmE));
                    vec3 mesoGrad = vec3((fC - fX), 0.0, (fC - fZ)) * (0.28 + s1 * 0.45 + s2 * 0.55);
                    vec3 Nb = normalize(N - texGrad - mesoGrad);

                    // Realistic soil moisture & specular response
                    float dampMud = s1 * smoothstep(0.55, 0.82, 1.0 - mesoSoil);
                    float roughness = clamp(0.88 - s1 * 0.08 - dampMud * 0.34 - s3 * 0.18 + s0 * 0.06, 0.40, 0.94);

                    float ndotl = dot(Nb, L);
                    float shadow = sampleShadowPcf4(uShadowMap, vLightPos, ndotl);
                    vec3 direct = pbrDirect(Nb, V, L, albedo, 0.0, roughness, uSunColor) * shadow;

                    float hemi = Nb.y * 0.5 + 0.5;
                    float slopeAo = mix(0.82, 1.02, clamp(hemi, 0.0, 1.0));
                    vec3 ambient = albedo * mix(uAmbientGround, uAmbientSky, hemi) * slopeAo * mix(0.66, 1.0, shadow);
                    vec3 hdr = direct + ambient;

                    // Distance + low-lying atmospheric mist matching sky horizon
                    float distFog = 1.0 - exp(-pow(dist * uFogDensity, 1.28));
                    float valleyMist = exp(-max(vWorldPos.y, 0.0) * 0.030) * 0.24 * smoothstep(45.0, 280.0, dist);
                    float fog = clamp(distFog + valleyMist, 0.0, 0.95);
                    hdr = mix(hdr, fogLin, fog);

                    vec3 mapped = acesToneMap(hdr);
                    fragColor = vec4(pow(mapped, vec3(1.0 / 2.2)), 1.0);
                }
            """.trimIndent()

            programId = compileProgram(vert, frag)
            uVpLoc = GLES30.glGetUniformLocation(programId, "uVp")
            uLightVpLoc = GLES30.glGetUniformLocation(programId, "uLightVp")
            uCamPosLoc = GLES30.glGetUniformLocation(programId, "uCamPos")
            uSunDirLoc = GLES30.glGetUniformLocation(programId, "uSunDir")
            uSunColorLoc = GLES30.glGetUniformLocation(programId, "uSunColor")
            uAmbientSkyLoc = GLES30.glGetUniformLocation(programId, "uAmbientSky")
            uAmbientGroundLoc = GLES30.glGetUniformLocation(programId, "uAmbientGround")
            uFogColorLoc = GLES30.glGetUniformLocation(programId, "uFogColor")
            uFogDensityLoc = GLES30.glGetUniformLocation(programId, "uFogDensity")
            uUvScaleLoc = GLES30.glGetUniformLocation(programId, "uUvScale")
            uTimeLoc = GLES30.glGetUniformLocation(programId, "uTime")
            uWaterLevelLoc = GLES30.glGetUniformLocation(programId, "uWaterLevel")
            uTexArrayLoc = GLES30.glGetUniformLocation(programId, "uTexArray")
            uShadowMapLoc = GLES30.glGetUniformLocation(programId, "uShadowMap")
        }
    }

    class InstancedProgram {
        val programId: Int
        val uVpLoc: Int
        val uLightVpLoc: Int
        val uCamPosLoc: Int
        val uSunDirLoc: Int
        val uSunColorLoc: Int
        val uAmbientSkyLoc: Int
        val uAmbientGroundLoc: Int
        val uFogColorLoc: Int
        val uFogDensityLoc: Int
        val uTimeLoc: Int
        val uTexArrayLoc: Int
        val uShadowMapLoc: Int

        init {
            val vert = """
                #version 300 es
                precision highp float;
                layout(location = 0) in vec3 aPos;
                layout(location = 1) in vec3 aNorm;
                layout(location = 2) in vec2 aUv;
                layout(location = 3) in vec3 aColor;
                layout(location = 4) in float aMatLayer;

                layout(location = 5) in vec4 iM0;
                layout(location = 6) in vec4 iM1;
                layout(location = 7) in vec4 iM2;
                layout(location = 8) in vec4 iM3;
                layout(location = 9) in vec4 iTint;
                layout(location = 10) in vec4 iFx;

                uniform mat4 uVp;
                uniform mat4 uLightVp;
                uniform vec3 uCamPos;
                uniform float uTime;

                out vec3 vWorldPos;
                out vec3 vNorm;
                out vec2 vUv;
                out vec3 vColor;
                out float vMatLayer;
                out vec4 vTint;
                out vec4 vFx;
                out vec4 vLightPos;

                void main() {
                    mat4 M = mat4(iM0, iM1, iM2, iM3);
                    vec3 lp = aPos;
                    bool swayFoliage = (abs(aMatLayer - 10.0) < 0.5 || abs(aMatLayer - 12.0) < 0.5 || abs(aMatLayer - 14.0) < 0.5);
                    if (swayFoliage) {
                        float sway = sin(uTime * 2.1 + iFx.z + lp.x * 1.4) * clamp(lp.y * 0.14, 0.0, 0.24);
                        lp.x += sway;
                    } else if (abs(aMatLayer - 13.0) < 0.5) {
                        lp.x += sin(uTime * 1.1 + iFx.z + lp.y * 0.8) * 0.22;
                        lp.z += cos(uTime * 0.9 + iFx.z) * 0.14;
                    }
                    vec4 wp = M * vec4(lp, 1.0);
                    mat3 Nmat = mat3(M);
                    vWorldPos = wp.xyz;
                    vNorm = normalize(Nmat * aNorm);
                    vUv = aUv;
                    vColor = aColor;
                    vMatLayer = aMatLayer;
                    vTint = iTint;
                    vFx = iFx;
                    vLightPos = uLightVp * wp;
                    gl_Position = uVp * wp;
                }
            """.trimIndent()

            val frag = """
                #version 300 es
                precision highp float;
                precision highp sampler2D;
                precision highp sampler2DArray;

                in vec3 vWorldPos;
                in vec3 vNorm;
                in vec2 vUv;
                in vec3 vColor;
                in float vMatLayer;
                in vec4 vTint;
                in vec4 vFx;
                in vec4 vLightPos;

                uniform vec3 uCamPos;
                uniform vec3 uSunDir;
                uniform vec3 uSunColor;
                uniform vec3 uAmbientSky;
                uniform vec3 uAmbientGround;
                uniform vec3 uFogColor;
                uniform float uFogDensity;
                uniform sampler2DArray uTexArray;
                uniform sampler2D uShadowMap;

                out vec4 fragColor;

                $GLSL_COMMON_FUNCTIONS

                vec3 evalEnvProbe(vec3 R, vec3 L, float roughness, vec3 fogLin) {
                    float h = R.y * 0.5 + 0.5;
                    vec3 env = mix(uAmbientGround * 0.92, mix(fogLin, uAmbientSky * 1.38, clamp(R.y * 1.4, 0.0, 1.0)), h);
                    float sunSpec = pow(max(dot(R, L), 0.0), mix(96.0, 8.0, roughness));
                    return env + uSunColor * sunSpec * mix(0.78, 0.12, roughness);
                }

                void main() {
                    float layerIdx = floor(vMatLayer + 0.5);
                    vec4 texSample = texture(uTexArray, vec3(vUv, layerIdx));
                    vec3 fogLin = pow(max(uFogColor, vec3(0.01)), vec3(2.2));
                    float dist = length(uCamPos - vWorldPos);

                    float luma = dot(texSample.rgb, vec3(0.299, 0.587, 0.114));
                    float dLx = dFdx(luma);
                    float dLy = dFdy(luma);

                    bool isSmoke = (abs(layerIdx - 13.0) < 0.5);
                    if (isSmoke) {
                        float alpha = texSample.a * clamp(1.0 - vFx.w * 0.65, 0.14, 0.78);
                        if (alpha < 0.02) discard;
                        vec3 tintLin = pow(max(vTint.rgb, vec3(0.01)), vec3(2.2));
                        vec3 smokeBase = mix(pow(texSample.rgb, vec3(2.2)) * tintLin, fogLin, 0.28);
                        float fog = clamp(1.0 - exp(-pow(dist * uFogDensity, 1.28)), 0.0, 0.92);
                        vec3 col = mix(smokeBase * (0.55 + uAmbientSky * 0.65), fogLin, fog);
                        if (vFx.y > 0.05) {
                            col += tintLin * vFx.y * 2.4 * (1.0 - fog);
                        }
                        fragColor = vec4(pow(acesToneMap(col), vec3(1.0 / 2.2)), alpha);
                        return;
                    }

                    bool isFoliage = (abs(layerIdx - 10.0) < 0.5 || abs(layerIdx - 12.0) < 0.5 || abs(layerIdx - 14.0) < 0.5);
                    if (isFoliage && texSample.a < 0.34) {
                        discard;
                    }

                    vec3 N = normalize(vNorm);
                    if (!gl_FrontFacing) N = -N;

                    vec3 V = normalize(uCamPos - vWorldPos);
                    vec3 L = normalize(uSunDir);

                    // True view-independent tangent-space micro-bump from texture surface gradients
                    float bumpStrength = 0.0;
                    if (abs(layerIdx - 8.0) < 0.5) bumpStrength = 2.6;       // Deep chainmail ring relief
                    else if (abs(layerIdx - 15.0) < 0.5) bumpStrength = 3.2; // Crisp stepped lamellar scales & lacing
                    else if (abs(layerIdx - 16.0) < 0.5) bumpStrength = 1.9; // Stitched quilted gambeson channels
                    else if (abs(layerIdx - 17.0) < 0.5) bumpStrength = 1.8; // Supple pebbled leather & saddle stitches
                    else if (abs(layerIdx - 4.0) < 0.5) bumpStrength = 1.6;  // Seasoned ash/oak wood grain
                    else if (abs(layerIdx - 2.0) < 0.5) bumpStrength = 2.2;  // Weathered fortress stone masonry
                    else if (abs(layerIdx - 9.0) < 0.5) bumpStrength = 1.25; // Woven wool twill & fabric folds
                    else if (abs(layerIdx - 7.0) < 0.5) bumpStrength = 1.15; // Fine equine coat hair directional grain
                    else if (abs(layerIdx - 3.0) < 0.5) bumpStrength = 0.95; // Brushed & hammered forged steel
                    if (bumpStrength > 0.001 && dist < 72.0) {
                        N = perturbNormalTBN(N, vWorldPos, vUv, uTexArray, layerIdx, luma, bumpStrength);
                    }

                    float tintFactor = (abs(layerIdx - 9.0) < 0.5) ? vTint.a
                        : (abs(layerIdx - 16.0) < 0.5 ? vTint.a * 0.78
                        : (abs(layerIdx - 7.0) < 0.5 ? vTint.a * 0.90
                        : (abs(layerIdx - 17.0) < 0.5 ? vTint.a * 0.16
                        : (abs(layerIdx - 4.0) < 0.5 ? vTint.a * 0.10
                        : (abs(layerIdx - 15.0) < 0.5 ? vTint.a * 0.08 : 0.0)))));
                    vec3 baseSrgb = texSample.rgb * mix(vColor, vColor * vTint.rgb, tintFactor);
                    vec3 albedo = pow(clamp(baseSrgb, 0.0, 1.0), vec3(2.2));

                    float metallic = 0.0;
                    float roughness = 0.78;
                    float sssAmount = 0.0;
                    float sheenAmount = 0.0;

                    if (abs(layerIdx - 3.0) < 0.5) {
                        metallic = 0.94;
                        roughness = mix(0.20, 0.42, 1.0 - luma);
                    } else if (abs(layerIdx - 8.0) < 0.5) {
                        metallic = 0.86;
                        roughness = mix(0.56, 0.34, luma);
                    } else if (abs(layerIdx - 15.0) < 0.5) {
                        metallic = mix(0.10, 0.78, smoothstep(0.24, 0.58, luma));
                        roughness = mix(0.70, 0.28, smoothstep(0.24, 0.58, luma));
                    } else if (abs(layerIdx - 16.0) < 0.5) {
                        metallic = 0.0;
                        roughness = 0.84;
                        sheenAmount = 0.20;
                    } else if (abs(layerIdx - 9.0) < 0.5) {
                        metallic = 0.0;
                        roughness = 0.88;
                        sheenAmount = 0.18;
                    } else if (abs(layerIdx - 17.0) < 0.5) {
                        // Oiled saddle & boot leather with subtle waxy clearcoat sheen
                        metallic = 0.0;
                        roughness = mix(0.52, 0.36, luma);
                        sheenAmount = 0.12;
                    } else if (abs(layerIdx - 4.0) < 0.5) {
                        metallic = 0.0;
                        roughness = 0.66;
                    } else if (abs(layerIdx - 7.0) < 0.5) {
                        // Healthy groomed horse coat satin sheen
                        metallic = 0.0;
                        roughness = mix(0.54, 0.36, luma);
                        sheenAmount = 0.22;
                    } else if (abs(layerIdx - 11.0) < 0.5) {
                        metallic = 0.0;
                        roughness = 0.52;
                        sssAmount = 0.42;
                    } else if (abs(layerIdx - 2.0) < 0.5) {
                        metallic = 0.0;
                        roughness = 0.86;
                    } else if (isFoliage) {
                        metallic = 0.0;
                        roughness = 0.72;
                        sssAmount = 0.30;
                    }

                    float ndotl = dot(N, L);
                    float shadow = sampleShadowPcf4(uShadowMap, vLightPos, ndotl);
                    vec3 direct = pbrDirect(N, V, L, albedo, metallic, roughness, uSunColor) * shadow;

                    if (sssAmount > 0.0) {
                        float wrap = max(0.0, (ndotl + 0.38) / 1.38);
                        float backTrans = pow(max(dot(-V, L), 0.0), 3.0) * 0.45;
                        direct += albedo * uSunColor * (wrap * 0.28 + backTrans) * sssAmount * mix(0.35, 1.0, shadow);
                    }
                    if (sheenAmount > 0.0) {
                        float fres = pow(1.0 - max(dot(N, V), 0.0), 3.0);
                        direct += albedo * (uAmbientSky * 0.7 + uSunColor * 0.3) * fres * sheenAmount * 1.35;
                    }

                    float hemi = N.y * 0.5 + 0.5;
                    float cavityAo = mix(0.74, 1.06, smoothstep(-0.35, 0.78, N.y));
                    vec3 skyReflect = mix(uAmbientGround, uAmbientSky, hemi);
                    vec3 R = reflect(-V, N);
                    vec3 envSpec = evalEnvProbe(R, L, roughness, fogLin);
                    vec3 F0 = mix(vec3(0.04), albedo, metallic);
                    float NdotV = max(dot(N, V), 0.001);
                    vec3 Fenv = F0 + (max(vec3(1.0 - roughness), F0) - F0) * pow(1.0 - NdotV, 5.0);
                    float specOcc = mix(0.54, 1.0, shadow) * mix(0.78, 1.0, hemi);
                    vec3 ambient = albedo * (1.0 - metallic) * skyReflect * cavityAo * mix(0.62, 1.0, shadow)
                                 + Fenv * envSpec * mix(0.38, 1.15, metallic) * specOcc;

                    vec3 hdr = direct + ambient;

                    if (vFx.x > 0.01) {
                        hdr = mix(hdr, vec3(1.1, 0.25, 0.18), vFx.x * 0.65);
                    }
                    if (vFx.y > 0.01) {
                        float rim = pow(1.0 - NdotV, 2.5);
                        hdr += vTint.rgb * rim * vFx.y * 0.65;
                    }

                    float distFog = 1.0 - exp(-pow(dist * uFogDensity, 1.28));
                    float valleyMist = exp(-max(vWorldPos.y, 0.0) * 0.030) * 0.24 * smoothstep(45.0, 280.0, dist);
                    float fog = clamp(distFog + valleyMist, 0.0, 0.94);
                    hdr = mix(hdr, fogLin, fog);

                    vec3 mapped = acesToneMap(hdr);
                    fragColor = vec4(pow(mapped, vec3(1.0 / 2.2)), 1.0);
                }
            """.trimIndent()

            programId = compileProgram(vert, frag)
            uVpLoc = GLES30.glGetUniformLocation(programId, "uVp")
            uLightVpLoc = GLES30.glGetUniformLocation(programId, "uLightVp")
            uCamPosLoc = GLES30.glGetUniformLocation(programId, "uCamPos")
            uSunDirLoc = GLES30.glGetUniformLocation(programId, "uSunDir")
            uSunColorLoc = GLES30.glGetUniformLocation(programId, "uSunColor")
            uAmbientSkyLoc = GLES30.glGetUniformLocation(programId, "uAmbientSky")
            uAmbientGroundLoc = GLES30.glGetUniformLocation(programId, "uAmbientGround")
            uFogColorLoc = GLES30.glGetUniformLocation(programId, "uFogColor")
            uFogDensityLoc = GLES30.glGetUniformLocation(programId, "uFogDensity")
            uTimeLoc = GLES30.glGetUniformLocation(programId, "uTime")
            uTexArrayLoc = GLES30.glGetUniformLocation(programId, "uTexArray")
            uShadowMapLoc = GLES30.glGetUniformLocation(programId, "uShadowMap")
        }
    }
}
