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

    /** Creates a 1x1 transparent-black GL_TEXTURE_2D so sampler2D uniforms (e.g. uScarMap) never collide with unit 0. */
    fun createDummy2DTexture(): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val texId = ids[0]
        if (texId == 0) return 0
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        val px = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
        px.put(0); px.put(0); px.put(0); px.put(0); px.position(0)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, 1, 1, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, px)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        return texId
    }

    fun deleteTexture(texId: Int) {
        if (texId != 0 && hasValidGlContext() && GLES30.glIsTexture(texId)) {
            GLES30.glDeleteTextures(1, intArrayOf(texId), 0)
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
            float v = 0.58 * valueNoise(p);
            v += 0.30 * valueNoise(rot * p * 2.05 + vec2(11.3, 6.7));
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

        vec3 computeFacetNormal(vec3 worldPos, vec3 smoothNorm) {
            vec3 dx = dFdx(worldPos);
            vec3 dy = dFdy(worldPos);
            vec3 c = cross(dx, dy);
            float lenSq = dot(c, c);
            if (lenSq < 1e-10) {
                return normalize(smoothNorm);
            }
            vec3 flatN = c * inversesqrt(lenSq);
            vec3 refN = normalize(smoothNorm);
            if (dot(flatN, refN) < 0.0) flatN = -flatN;
            return flatN;
        }

        vec3 perturbNormalFromPbr(vec3 worldPos, vec3 N, vec2 uv, vec2 nXY, float strength, float dist) {
            if (strength < 0.001 || dist > 260.0 || dot(nXY, nXY) < 0.0004) return N;
            float fade = 1.0 - smoothstep(90.0, 260.0, dist);
            float s = strength * fade;
            vec3 dp1 = dFdx(worldPos);
            vec3 dp2 = dFdy(worldPos);
            vec2 duv1 = dFdx(uv);
            vec2 duv2 = dFdy(uv);
            float det = duv1.x * duv2.y - duv1.y * duv2.x;
            if (abs(det) < 1e-7) return N;
            vec3 dp2perp = cross(dp2, N);
            vec3 dp1perp = cross(N, dp1);
            vec3 T = dp2perp * duv1.x + dp1perp * duv2.x;
            vec3 B = dp2perp * duv1.y + dp1perp * duv2.y;
            float invmax = max(dot(T, T), dot(B, B));
            if (invmax < 1e-8) return N;
            float invScale = inversesqrt(invmax);
            return normalize(N + (T * (nXY.x * s) + B * (nXY.y * s)) * invScale);
        }

        float sampleShadowPcfSoft(highp sampler2D shadowTex, vec4 lightSpacePos, float ndotl) {
            vec3 proj = lightSpacePos.xyz / max(lightSpacePos.w, 0.0001);
            proj = proj * 0.5 + 0.5;
            if (proj.x <= 0.008 || proj.x >= 0.992 || proj.y <= 0.008 || proj.y >= 0.992 || proj.z >= 0.999) {
                return 1.0;
            }
            float edgeFade = smoothstep(0.008, 0.045, proj.x) * smoothstep(0.992, 0.955, proj.x)
                           * smoothstep(0.008, 0.045, proj.y) * smoothstep(0.992, 0.955, proj.y);
            float bias = max(0.00125 * (1.0 - abs(ndotl)), 0.00032);
            float curDepth = proj.z - bias;
            vec2 texel = 1.45 / vec2(textureSize(shadowTex, 0));

            // Screen-space rotated 8-tap Poisson kernel eliminates blocky shadow stair-stepping
            float ang = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) * 6.283185;
            float cs = cos(ang);
            float sn = sin(ang);
            mat2 rot = mat2(cs, -sn, sn, cs);

            float occ = 0.0;
            occ += (curDepth > texture(shadowTex, proj.xy + rot * vec2(-0.613,  0.617) * texel).r) ? 1.0 : 0.0;
            occ += (curDepth > texture(shadowTex, proj.xy + rot * vec2( 0.170, -0.040) * texel).r) ? 1.0 : 0.0;
            occ += (curDepth > texture(shadowTex, proj.xy + rot * vec2(-0.299, -0.791) * texel).r) ? 1.0 : 0.0;
            occ += (curDepth > texture(shadowTex, proj.xy + rot * vec2( 0.645,  0.493) * texel).r) ? 1.0 : 0.0;
            occ += (curDepth > texture(shadowTex, proj.xy + rot * vec2(-0.651, -0.025) * texel).r) ? 1.0 : 0.0;
            occ += (curDepth > texture(shadowTex, proj.xy + rot * vec2( 0.421, -0.588) * texel).r) ? 1.0 : 0.0;
            occ += (curDepth > texture(shadowTex, proj.xy + rot * vec2(-0.088,  0.842) * texel).r) ? 1.0 : 0.0;
            occ += (curDepth > texture(shadowTex, proj.xy + rot * vec2( 0.861, -0.072) * texel).r) ? 1.0 : 0.0;
            return 1.0 - (occ * 0.125) * 0.76 * edgeFade;
        }

        vec3 pbrDirect(vec3 N, vec3 V, vec3 L, vec3 albedo, float metallic, float roughness, vec3 lightColor) {
            vec3 H = normalize(V + L);
            float NdotL = max(dot(N, L), 0.0);
            float NdotV = max(dot(N, V), 0.001);
            float NdotH = max(dot(N, H), 0.0);
            float VdotH = max(dot(V, H), 0.0);

            vec3 F0 = mix(vec3(0.04), albedo, metallic);
            vec3 F = F0 + (1.0 - F0) * pow(clamp(1.0 - VdotH, 0.0, 1.0), 5.0);

            float r = clamp(roughness, 0.14, 1.0);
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

    private const val GLSL_PBR_OBJECT_SHADE = """
        vec3 gradeMedievalFilm(vec3 linearHdr) {
            // Cinematic realistic stylized low-poly grade: soft highlight rolloff, crisp cool slate shadows, warm sunlit planes
            vec3 mapped = acesToneMap(linearHdr * 1.04);
            float lum = dot(mapped, vec3(0.299, 0.587, 0.114));
            vec3 shadowTint = vec3(0.84, 0.91, 1.06);
            vec3 highlightTint = vec3(1.04, 1.00, 0.94);
            vec3 tinted = mapped * mix(shadowTint, highlightTint, smoothstep(0.08, 0.76, lum));
            vec3 contrast = clamp((tinted - 0.5) * 1.14 + 0.5, 0.0, 1.0);
            float satLum = dot(contrast, vec3(0.299, 0.587, 0.114));
            vec3 sat = mix(vec3(satLum), contrast, 1.08);
            return pow(clamp(sat, 0.0, 1.0), vec3(1.0 / 2.2));
        }

        vec3 shadeObjectPbr(
            vec3 worldPos,
            vec3 baseNorm,
            vec2 uv,
            vec3 vColor,
            float layerIdx,
            vec4 tint,
            vec4 fx,
            vec4 lightPos,
            vec3 camPos,
            vec3 sunDir,
            vec3 sunColor,
            vec3 ambientSky,
            vec3 ambientGround,
            vec3 fogColor,
            float fogDensity,
            highp sampler2DArray texArray,
            highp sampler2DArray pbrArray,
            highp sampler2D shadowMap,
            vec4 texSample,
            vec4 pbrSample,
            float flatAmount
        ) {
            vec3 fogLin = pow(max(fogColor, vec3(0.01)), vec3(2.2));
            float dist = length(camPos - worldPos);

            // Blend sculpted smooth normals with faceted triangle normals, then apply subtle PBR micro-normal relief
            vec3 smoothN = normalize(baseNorm);
            vec3 N = normalize(mix(smoothN, computeFacetNormal(worldPos, smoothN), flatAmount));
            bool isFoliage = (abs(layerIdx - 10.0) < 0.5 || abs(layerIdx - 12.0) < 0.5 || abs(layerIdx - 14.0) < 0.5);
            float microStr = isFoliage || abs(layerIdx - 11.0) < 0.5 ? 0.0
                : ((abs(layerIdx - 2.0) < 0.5 || abs(layerIdx - 4.0) < 0.5 || abs(layerIdx - 8.0) < 0.5 || abs(layerIdx - 15.0) < 0.5 || abs(layerIdx - 16.0) < 0.5 || abs(layerIdx - 25.0) < 0.5) ? 0.24 : 0.11);
            N = perturbNormalFromPbr(worldPos, N, uv, pbrSample.ba * 2.0 - 1.0, microStr, dist);

            vec3 V = normalize(camPos - worldPos);
            vec3 L = normalize(sunDir);

            float tintFactor = (abs(layerIdx - 9.0) < 0.5) ? tint.a
                : ((layerIdx >= 19.5 && layerIdx <= 23.5) ? tint.a * 0.42
                : (abs(layerIdx - 16.0) < 0.5 ? tint.a * 0.62
                : (abs(layerIdx - 17.0) < 0.5 ? tint.a * 0.14
                : (abs(layerIdx - 4.0) < 0.5 ? tint.a * 0.08 : 0.0))));

            vec3 baseSrgb = texSample.rgb * mix(vColor, vColor * tint.rgb, tintFactor);

            if (isFoliage) {
                // Deep olive-emerald silhouettes below, crisp sunlit sage crowns on top
                float crownLift = smoothstep(-0.35, 0.85, N.y);
                baseSrgb *= mix(vec3(0.56, 0.65, 0.55), vec3(1.04, 1.08, 0.86), crownLift);
            }

            // Grounded mud & battle wear when present
            float mudGrime = clamp(fx.z, 0.0, 1.0);
            float bloodStain = clamp(fx.w, 0.0, 1.0);
            if (!isFoliage && abs(layerIdx - 11.0) > 0.5) {
                float lowMud = (1.0 - smoothstep(0.4, 5.2, worldPos.y)) * mudGrime * 0.48;
                baseSrgb = mix(baseSrgb, vec3(0.25, 0.19, 0.13), clamp(lowMud, 0.0, 0.48));
                if (bloodStain > 0.12) {
                    float bPatch = smoothstep(0.62, 0.86, valueNoise(uv * 5.0 + worldPos.xz * 0.06)) * bloodStain * 0.58;
                    baseSrgb = mix(baseSrgb, vec3(0.56, 0.09, 0.08), bPatch);
                }
            }

            vec3 albedo = pow(clamp(baseSrgb, 0.0, 1.0), vec3(2.2));
            float metallic = clamp(pbrSample.g, 0.0, 0.96);
            float roughness = clamp(pbrSample.r, 0.14, 0.92);

            float ndotl = dot(N, L);
            float shadow = sampleShadowPcfSoft(shadowMap, lightPos, ndotl);

            // High-contrast direct sunlight vs moody cool sky shadow planes
            vec3 direct = pbrDirect(N, V, L, albedo, metallic, roughness, sunColor) * shadow;
            float sunPlane = smoothstep(-0.08, 0.56, ndotl);
            direct += albedo * (1.0 - metallic) * sunColor * sunPlane * 0.10 * shadow;

            // Subsurface backlit translucency glow through oak crowns, pines & tall meadow grass
            if (isFoliage) {
                float wrapDiff = clamp((ndotl + 0.45) / 1.45, 0.0, 1.0);
                float backTrans = pow(clamp(dot(-V, L), 0.0, 1.0), 3.0) * (0.45 + 0.55 * wrapDiff);
                direct += albedo * sunColor * (wrapDiff * 0.14 + backTrans * 0.42) * mix(0.45, 1.0, shadow);
            }

            // Deep grounded contact AO + crevice shading for readable silhouettes and crisp armor separation
            float hemi = N.y * 0.5 + 0.5;
            float baseAo = mix(0.58, 1.0, smoothstep(-0.15, 2.4, worldPos.y));
            float cavityAo = mix(0.45, 1.06, smoothstep(-0.46, 0.86, N.y)) * baseAo;
            vec3 skyFill = mix(ambientGround, ambientSky, hemi);

            // Crisp metallic specular glints on helmets, plates, blades, buckles & horse tack
            vec3 R = reflect(-V, N);
            float specPow = mix(92.0, 12.0, roughness);
            float sunSpec = pow(max(dot(R, L), 0.0), specPow) * (1.0 - roughness * 0.55);
            vec3 envTint = mix(ambientGround * 0.72, ambientSky * 1.78, clamp(R.y * 0.5 + 0.5, 0.0, 1.0));
            float NdotV = max(dot(N, V), 0.001);
            vec3 F0 = mix(vec3(0.04), albedo, metallic);
            vec3 Fenv = F0 + (max(vec3(1.0 - roughness), F0) - F0) * pow(1.0 - NdotV, 3.4);

            vec3 ambient = albedo * (1.0 - metallic) * skyFill * cavityAo * mix(0.76, 1.0, shadow)
                         + Fenv * envTint * mix(0.38, 1.72, metallic)
                         + sunColor * sunSpec * mix(0.10, 1.38, metallic) * shadow;

            // Atmospheric rim separating units cleanly from misty distant trees & hills
            float rimMask = pow(1.0 - NdotV, 3.2);
            float backSun = clamp(dot(-V, L) * 0.5 + 0.5, 0.0, 1.0);
            vec3 rimLight = mix(ambientSky * 0.92, sunColor * 0.70, backSun) * rimMask * mix(0.17, 0.50, metallic);

            vec3 hdr = direct + ambient + rimLight;

            if (fx.x > 0.01) {
                hdr = mix(hdr, vec3(1.25, 0.28, 0.18), fx.x * 0.58);
            }
            if (fx.y > 0.01) {
                float rim = pow(1.0 - NdotV, 2.2);
                hdr += tint.rgb * rim * fx.y * 0.75;
            }

            // Height-aware volumetric aerial mist pooling in valleys & fading distant silhouettes
            float heightFog = exp(-max(worldPos.y, 0.0) * 0.032) * 0.36 + 0.64;
            float fog = clamp(1.0 - exp(-pow(dist * fogDensity * heightFog, 1.24)), 0.0, 0.88);
            vec3 horizonTint = mix(fogLin, sunColor * 0.30, pow(max(dot(-V, L), 0.0), 4.0) * 0.34);
            hdr = mix(hdr, horizonTint, fog);

            return gradeMedievalFilm(hdr);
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

                    float elev = clamp(ray.y, 0.0, 1.0);
                    vec3 sky = mix(horizonLin, zenithLin, pow(elev, 0.54));

                    // Soft golden Rayleigh/Mie horizon haze & sun disc
                    float sunDot = max(dot(ray, sunDir), 0.0);
                    float horizonBand = exp(-elev * 5.2);
                    vec3 sunGlow = vec3(1.0, 0.91, 0.70);
                    sky += sunGlow * (pow(sunDot, 4.0) * horizonBand * 0.34 + pow(sunDot, 7.0) * 0.22 + pow(sunDot, 52.0) * 0.46);
                    sky += vec3(1.45, 1.30, 0.98) * smoothstep(0.9966, 0.9986, sunDot);

                    // Subtle twinkling starfield + cool moon disc & silver halo during twilight & night
                    float nightFactor = clamp(1.0 - dot(zenithLin, vec3(0.3, 0.6, 0.9)) * 4.5, 0.0, 1.0);
                    if (nightFactor > 0.05 && ray.y > 0.05) {
                        vec3 moonDir = normalize(vec3(-sunDir.x, max(abs(sunDir.y), 0.34), -sunDir.z));
                        float moonDot = max(dot(ray, moonDir), 0.0);
                        sky += vec3(0.45, 0.58, 0.82) * pow(moonDot, 16.0) * 0.28 * nightFactor;
                        sky += vec3(0.94, 0.97, 1.0) * smoothstep(0.9980, 0.9989, moonDot) * 1.15 * nightFactor;

                        vec2 sUv = ray.xz / max(ray.y + 0.25, 0.2) * 34.0;
                        float sHash = fract(sin(dot(floor(sUv), vec2(127.1, 311.7))) * 43758.5453);
                        float twinkle = 0.55 + 0.45 * sin(uTime * 2.6 + sHash * 30.0);
                        float starMask = smoothstep(0.992, 0.998, sHash) * smoothstep(0.06, 0.28, ray.y);
                        sky += vec3(0.92, 0.96, 1.0) * starMask * twinkle * nightFactor * 1.1;
                    }

                    // Multi-layered billowing cumulus clouds with silver-lining scattering & soft slate undersides
                    if (ray.y > 0.012) {
                        vec2 cuvBase = ray.xz / (ray.y + 0.18);
                        vec2 cuv1 = cuvBase * 0.54 + vec2(uTime * 0.006, uTime * 0.0025);
                        vec2 cuv2 = cuvBase * 1.18 + vec2(uTime * 0.010, -uTime * 0.004) + vec2(4.2, 9.1);
                        float n1 = fbm3(cuv1);
                        float n2 = fbm2(cuv2);
                        float density = n1 * 0.70 + n2 * 0.30;
                        float layerMask = smoothstep(0.42, 0.58, density) * smoothstep(0.015, 0.13, ray.y) * smoothstep(0.99, 0.32, ray.y);
                        // Sample offset toward the sun for directional lit tops vs slate-grey undersides
                        vec2 sunStep = sunDir.xz * 0.09;
                        float nLit = fbm2(cuv1 + sunStep) * 0.7 + fbm2(cuv2 + sunStep) * 0.3;
                        float litGrad = clamp(0.55 + (density - nLit) * 2.4 + smoothstep(0.44, 0.76, n1) * 0.35, 0.0, 1.0);
                        float silverLining = pow(sunDot, 5.0) * (1.0 - smoothstep(0.45, 0.72, density)) * 0.45;
                        vec3 cShadow = mix(horizonLin * 0.62, zenithLin * 0.52, 0.42);
                        vec3 cLit = mix(horizonLin * 1.10, vec3(1.14, 1.10, 1.04), 0.74) + sunGlow * silverLining;
                        sky = mix(sky, mix(cShadow, cLit, litGrad), layerMask * mix(0.88, 0.28, nightFactor));

                        // High wispy cirrus veil
                        float cirrus = smoothstep(0.56, 0.78, fbm2(cuvBase * 0.32 + vec2(1.7, -3.1))) * smoothstep(0.08, 0.36, ray.y) * 0.24;
                        sky = mix(sky, mix(horizonLin * 1.08, vec3(0.98, 0.99, 1.02), 0.52), cirrus * (1.0 - nightFactor * 0.75));
                    }

                    // Soft misty distant mountain silhouettes seamlessly fused into horizon haze
                    float azim = atan(ray.z, ray.x);
                    float farPeak = 0.032 + abs(sin(azim * 4.5 + 0.8)) * 0.048 + abs(cos(azim * 9.0 - 1.2)) * 0.020;
                    if (ray.y < farPeak && ray.y > -0.10) {
                        float t = clamp((farPeak - ray.y) / 0.075, 0.0, 1.0);
                        vec3 ridgeCol = mix(horizonLin * 0.88, horizonLin * 0.68, t * 0.65);
                        sky = mix(sky, ridgeCol, 0.72);
                    }
                    float nearPeak = 0.014 + abs(sin(azim * 6.5 - 1.7)) * 0.030 + abs(sin(azim * 13.0 + 0.4)) * 0.012;
                    if (ray.y < nearPeak && ray.y > -0.10) {
                        float t = clamp((nearPeak - ray.y) / 0.050, 0.0, 1.0);
                        vec3 ridgeCol = mix(horizonLin * 0.68, mix(horizonLin * 0.42, vec3(0.16, 0.26, 0.36) * (1.0 - nightFactor * 0.7), 0.45), t * 0.60);
                        sky = mix(sky, ridgeCol, 0.78);
                    }

                    vec3 mapped = acesToneMap(sky * 1.02);
                    fragColor = vec4(pow(clamp(mapped, 0.0, 1.0), vec3(1.0 / 2.2)), 1.0);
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
                    if (abs(aMatLayer - 12.0) < 0.5) {
                        lp.x += sin(uTime * 2.1 + iFx.z) * clamp(lp.y * 0.14, 0.0, 0.22);
                    } else if (abs(aMatLayer - 10.0) < 0.5 || abs(aMatLayer - 14.0) < 0.5) {
                        lp.x += sin(uTime * 1.4 + iFx.z) * clamp((lp.y - 1.5) * 0.035, 0.0, 0.16);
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
                    if (abs(layerIdx - 12.0) < 0.5) {
                        if (texture(uTexArray, vec3(vUv, layerIdx)).a < 0.36) discard;
                    }
                }
            """.trimIndent()
            programId = compileProgram(vert, frag)
            uLightVpLoc = GLES30.glGetUniformLocation(programId, "uLightVp")
            uTexArrayLoc = GLES30.glGetUniformLocation(programId, "uTexArray")
            uTimeLoc = GLES30.glGetUniformLocation(programId, "uTime")
        }
    }

    class ShadowSkinnedProgram {
        val programId: Int
        val uLightVpLoc: Int
        val uModelLoc: Int
        val uJointMatsLoc: Int

        init {
            val vert = """
                #version 300 es
                precision highp float;
                layout(location = 0) in vec3 aPos;
                layout(location = 5) in vec4 aJoints;
                layout(location = 6) in vec4 aWeights;
                uniform mat4 uLightVp;
                uniform mat4 uModel;
                uniform mat4 uJointMats[24];
                void main() {
                    int j0 = clamp(int(aJoints.x + 0.5), 0, 23);
                    int j1 = clamp(int(aJoints.y + 0.5), 0, 23);
                    int j2 = clamp(int(aJoints.z + 0.5), 0, 23);
                    int j3 = clamp(int(aJoints.w + 0.5), 0, 23);
                    mat4 skinMat = uJointMats[j0] * aWeights.x
                                 + uJointMats[j1] * aWeights.y
                                 + uJointMats[j2] * aWeights.z
                                 + uJointMats[j3] * aWeights.w;
                    vec4 wp = uModel * (skinMat * vec4(aPos, 1.0));
                    gl_Position = uLightVp * wp;
                }
            """.trimIndent()
            val frag = """
                #version 300 es
                precision highp float;
                void main() {
                }
            """.trimIndent()
            programId = compileProgram(vert, frag)
            uLightVpLoc = GLES30.glGetUniformLocation(programId, "uLightVp")
            uModelLoc = GLES30.glGetUniformLocation(programId, "uModel")
            uJointMatsLoc = GLES30.glGetUniformLocation(programId, "uJointMats")
        }
    }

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
        val uPbrArrayLoc: Int
        val uShadowMapLoc: Int
        val uScarMapLoc: Int
        val uArenaSizeLoc: Int
        val uHasScarMapLoc: Int
        val uRainWetnessLoc: Int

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
                uniform sampler2DArray uPbrArray;
                uniform sampler2D uShadowMap;
                uniform sampler2D uScarMap;
                uniform vec2 uArenaSize;
                uniform float uHasScarMap;
                uniform float uRainWetness;

                out vec4 fragColor;

                $GLSL_COMMON_FUNCTIONS
                $GLSL_PBR_OBJECT_SHADE

                void main() {
                    vec3 fogLin = pow(max(uFogColor, vec3(0.01)), vec3(2.2));
                    float dist = length(uCamPos - vWorldPos);
                    vec3 V = normalize(uCamPos - vWorldPos);
                    vec3 L = normalize(uSunDir);

                    // Vibrant stylized turquoise-cobalt water with dual-layer wave facets, shallow caustics & organic foam
                    if (vWorldPos.y <= uWaterLevel + 0.35) {
                        float depth = max(uWaterLevel + 0.35 - vWorldPos.y, 0.0);
                        vec2 wCell = floor(vWorldPos.xz * 0.14);
                        float facetWave = sin(uTime * 1.85 + wCell.x * 0.9 + wCell.y * 0.7) * 0.055;
                        float rippleB = cos(uTime * 2.3 - vWorldPos.x * 0.27 + vWorldPos.z * 0.24) * 0.045;
                        vec3 Nw = normalize(vec3(
                            sin(uTime * 1.55 + vWorldPos.x * 0.18 + vWorldPos.z * 0.11) * 0.09 + facetWave + rippleB,
                            1.0,
                            cos(uTime * 1.35 + vWorldPos.z * 0.17 - vWorldPos.x * 0.09) * 0.09 - facetWave + rippleB * 0.7
                        ));
                        float fresnel = pow(1.0 - max(dot(Nw, V), 0.0), 3.0);
                        vec3 shallowCol = pow(vec3(0.18, 0.69, 0.73), vec3(2.2));
                        vec3 deepCol = pow(vec3(0.08, 0.31, 0.54), vec3(2.2));
                        vec3 waterBase = mix(shallowCol, deepCol, clamp(depth * 0.34, 0.0, 1.0));
                        // Subtle sunlit caustic shimmer near banks & shallows
                        float caustic = smoothstep(0.60, 0.86, valueNoise(vWorldPos.xz * 0.18 + vec2(uTime * 0.22, -uTime * 0.17)));
                        waterBase += vec3(0.08, 0.16, 0.18) * caustic * smoothstep(2.2, 0.2, depth);

                        vec3 skyReflect = mix(fogLin, uAmbientSky * 1.42, clamp(fresnel * 0.68 + 0.14, 0.0, 0.78));
                        vec3 waterCol = mix(waterBase, skyReflect, fresnel * 0.60);

                        vec3 H = normalize(V + L);
                        float glint = smoothstep(0.925, 0.975, dot(Nw, H)) * 0.88 + pow(max(dot(Nw, H), 0.0), 56.0) * 0.38;
                        float foamNoise = 0.62 + 0.38 * valueNoise(vWorldPos.xz * 0.22 + vec2(uTime * 0.30, uTime * 0.14));
                        float foamBand = smoothstep(0.76, 0.12, depth) * foamNoise;
                        vec3 litWater = waterCol + uSunColor * glint + vec3(0.96, 0.99, 1.0) * foamBand * 0.68;

                        float fog = clamp(1.0 - exp(-pow(dist * uFogDensity, 1.28)), 0.0, 0.72);
                        litWater = mix(litWater, fogLin, fog);
                        fragColor = vec4(gradeMedievalFilm(litWater), 1.0);
                        return;
                    }

                    // Semi-faceted terrain normals: preserves sculptural hills while keeping crisp low-poly bevels
                    vec3 smoothN = normalize(vNorm);
                    vec3 N = normalize(mix(smoothN, computeFacetNormal(vWorldPos, smoothN), 0.50));
                    float steep = smoothstep(0.18, 0.48, 1.0 - clamp(N.y, 0.0, 1.0));

                    float wGrass = vSplat.x;
                    float wSoil = vSplat.y;
                    float wRock = vSplat.z + steep * 1.35;
                    float wSnow = vSplat.w;

                    vec4 scar = vec4(0.0);
                    if (uHasScarMap > 0.5) {
                        vec2 scarUv = clamp(vWorldPos.xz / max(uArenaSize, vec2(1.0)), vec2(0.0), vec2(1.0));
                        scar = texture(uScarMap, scarUv);
                    }
                    float scarMud = smoothstep(0.08, 0.68, scar.r);
                    float scarBlood = smoothstep(0.08, 0.60, scar.g);
                    float puddleMask = smoothstep(0.32, 0.78, scar.a)
                        * smoothstep(0.84, 0.96, N.y)
                        * (0.35 + 0.65 * clamp(uRainWetness, 0.0, 1.0))
                        * uHasScarMap;
                    wSoil += scarMud * 0.95;
                    wGrass *= (1.0 - steep * 0.85) * (1.0 - scarMud * 0.68);
                    wSoil *= (1.0 - steep * 0.45);

                    float sumW = max(wGrass + wSoil + wRock + wSnow, 0.001);
                    wGrass /= sumW; wSoil /= sumW; wRock /= sumW; wSnow /= sumW;

                    // World-space dual-scale PBR micro-detail texture blending so earth, turf, rock & snow feel tactile
                    vec2 uvNear = vWorldPos.xz * uUvScale;
                    vec2 uvFar = uvNear * 0.27 + vec2(3.7, -2.1);
                    float farFade = smoothstep(260.0, 920.0, dist);

                    vec3 tGrass = mix(texture(uTexArray, vec3(uvNear, 0.0)).rgb, texture(uTexArray, vec3(uvFar, 0.0)).rgb, 0.35 + farFade * 0.35);
                    vec3 tSoil  = mix(texture(uTexArray, vec3(uvNear, 1.0)).rgb, texture(uTexArray, vec3(uvFar, 1.0)).rgb, 0.35 + farFade * 0.35);
                    vec3 tRock  = mix(texture(uTexArray, vec3(uvNear, 5.0)).rgb, texture(uTexArray, vec3(uvFar, 5.0)).rgb, 0.35 + farFade * 0.35);
                    vec3 tSnow  = mix(texture(uTexArray, vec3(uvNear, 6.0)).rgb, texture(uTexArray, vec3(uvFar, 6.0)).rgb, 0.30 + farFade * 0.35);

                    float macro = fbm2(vWorldPos.xz * 0.015);
                    float detailGrain = 0.78 + 0.44 * dot(tGrass * wGrass + tSoil * wSoil + tRock * wRock + tSnow * wSnow, vec3(0.333));

                    // Stylized olive-moss meadows, damp earthy loam roads, stratified slate cliffs, crisp sand/snow
                    vec3 grassCol = mix(vColor * vec3(0.62, 0.73, 0.50), vColor * vec3(0.85, 0.93, 0.65), macro) * mix(vec3(0.76), tGrass * 1.18, 0.54);
                    vec3 soilCol  = vec3(0.46, 0.38, 0.29) * mix(vec3(0.80), tSoil * 1.18, 0.60) * mix(0.88, 1.10, fbm2(vWorldPos.xz * 0.032));
                    float strataBand = 0.88 + 0.14 * sin(vWorldPos.y * 0.85 + macro * 2.2);
                    vec3 rockCol  = mix(vec3(0.33, 0.38, 0.46), vec3(0.63, 0.65, 0.69), clamp(N.y * 0.65 + 0.35, 0.0, 1.0)) * strataBand * mix(vec3(0.78), tRock * 1.18, 0.58);
                    vec3 snowCol  = mix(vec3(0.84, 0.76, 0.56), vec3(0.90, 0.94, 0.98), smoothstep(0.45, 0.72, vColor.b)) * mix(vec3(0.88), tSnow * 1.06, 0.42);

                    vec3 baseSrgb = (grassCol * wGrass + soilCol * wSoil + rockCol * wRock + snowCol * wSnow) * mix(0.94, 1.05, clamp(detailGrain - 0.5, 0.0, 1.0));
                    baseSrgb = mix(baseSrgb, vec3(0.28, 0.20, 0.14), scarMud * 0.52);
                    baseSrgb = mix(baseSrgb, vec3(0.54, 0.10, 0.09), scarBlood * 0.54);

                    // Rain wetness darkens earth/stone & rain puddles flatten into glossy sky-reflecting pools
                    float wetMask = clamp(max(uRainWetness * (0.65 + 0.35 * fbm2(vWorldPos.xz * 0.045)), puddleMask), 0.0, 0.92);
                    baseSrgb *= (1.0 - wetMask * 0.26 - puddleMask * 0.18);
                    float terrainRough = mix(0.86, 0.28, wetMask * (0.55 + wSoil * 0.45));
                    terrainRough = mix(terrainRough, 0.07, puddleMask);

                    if (puddleMask > 0.02) {
                        vec3 puddleN = vec3(0.0, 1.0, 0.0);
                        if (uRainWetness > 0.12 && dist < 240.0) {
                            vec2 rGrid = vWorldPos.xz * 0.24;
                            vec2 cell = floor(rGrid);
                            vec2 local = fract(rGrid) - 0.5;
                            float phase = fract(uTime * 0.95 + hash21(cell) * 7.3);
                            float rad = length(local);
                            float ring = sin((rad - phase * 0.48) * 38.0) * exp(-abs(rad - phase * 0.48) * 14.0) * (1.0 - phase);
                            vec2 dir = rad > 0.001 ? local / rad : vec2(0.0);
                            puddleN = normalize(vec3(dir.x * ring * 0.16, 1.0, dir.y * ring * 0.16));
                        }
                        N = normalize(mix(N, puddleN, puddleMask * 0.92));
                    }

                    vec3 albedo = pow(clamp(baseSrgb, 0.0, 1.0), vec3(2.2));
                    float ndotl = dot(N, L);
                    float shadow = sampleShadowPcfSoft(uShadowMap, vLightPos, ndotl);

                    vec3 direct = pbrDirect(N, V, L, albedo, 0.0, terrainRough, uSunColor) * shadow;
                    float ridgeLift = mix(0.76, 1.14, smoothstep(-1.5, 12.0, vWorldPos.y));
                    float hemi = N.y * 0.5 + 0.5;
                    vec3 ambient = albedo * mix(uAmbientGround, uAmbientSky, hemi) * mix(0.68, 1.08, hemi) * ridgeLift * mix(0.76, 1.0, shadow);

                    // Cool sky reflection glaze across wet mud & mirror-bright rain puddles
                    if (wetMask > 0.02 || puddleMask > 0.02) {
                        vec3 R = reflect(-V, N);
                        float wetFres = pow(1.0 - max(dot(N, V), 0.0), mix(3.4, 2.4, puddleMask));
                        vec3 skyRefl = mix(uAmbientGround, uAmbientSky * 1.65, clamp(R.y * 0.5 + 0.5, 0.0, 1.0));
                        ambient += skyRefl * wetFres * (wetMask * 0.42 + puddleMask * 0.78);
                        if (puddleMask > 0.02) {
                            float pSpec = pow(max(dot(R, L), 0.0), 96.0);
                            direct += uSunColor * pSpec * puddleMask * 0.65 * shadow;
                        }
                    }

                    vec3 hdr = direct + ambient;
                    float heightFog = exp(-max(vWorldPos.y, 0.0) * 0.032) * 0.36 + 0.64;
                    float fog = clamp(1.0 - exp(-pow(dist * uFogDensity * heightFog, 1.24)), 0.0, 0.88);
                    vec3 horizonTint = mix(fogLin, uSunColor * 0.30, pow(max(dot(-V, L), 0.0), 4.0) * 0.34);
                    hdr = mix(hdr, horizonTint, fog);

                    fragColor = vec4(gradeMedievalFilm(hdr), 1.0);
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
            uPbrArrayLoc = GLES30.glGetUniformLocation(programId, "uPbrArray")
            uShadowMapLoc = GLES30.glGetUniformLocation(programId, "uShadowMap")
            uScarMapLoc = GLES30.glGetUniformLocation(programId, "uScarMap")
            uArenaSizeLoc = GLES30.glGetUniformLocation(programId, "uArenaSize")
            uHasScarMapLoc = GLES30.glGetUniformLocation(programId, "uHasScarMap")
            uRainWetnessLoc = GLES30.glGetUniformLocation(programId, "uRainWetness")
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
        val uPbrArrayLoc: Int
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
                    if (abs(aMatLayer - 12.0) < 0.5) {
                        float gust = 0.72 + 0.28 * sin(uTime * 0.75 + iFx.z * 0.25);
                        lp.x += sin(uTime * 2.25 + iFx.z + lp.x * 1.4) * gust * clamp(lp.y * 0.16, 0.0, 0.26);
                    } else if (abs(aMatLayer - 10.0) < 0.5 || abs(aMatLayer - 14.0) < 0.5) {
                        float gust = 0.75 + 0.25 * sin(uTime * 0.65 + iFx.z * 0.2);
                        lp.x += sin(uTime * 1.35 + iFx.z) * gust * clamp((lp.y - 1.5) * 0.034, 0.0, 0.18);
                    } else if (abs(aMatLayer - 13.0) < 0.5) {
                        if (iFx.y < -2.5) {
                            // Tapered glowing arrow air-streak / slash ribbon along local +X
                            lp = vec3((aUv.x - 1.0) * 1.0, (aUv.y - 0.5) * 0.24, 0.0);
                        } else if (iFx.y < -1.5) {
                            lp = vec3((aUv.x - 0.5) * 0.07, (aUv.y - 0.5) * 2.1, 0.0);
                        } else if (iFx.y < -0.5) {
                            lp = vec3((aUv.x - 0.5) * 2.0, 0.0, (aUv.y - 0.5) * 2.0);
                        } else {
                            lp.x += sin(uTime * 1.1 + iFx.z + lp.y * 0.8) * 0.20;
                            lp.z += cos(uTime * 0.9 + iFx.z) * 0.12;
                        }
                    }
                    vec4 wp = M * vec4(lp, 1.0);
                    vWorldPos = wp.xyz;
                    vNorm = normalize(mat3(M) * aNorm);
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
                uniform sampler2DArray uPbrArray;
                uniform sampler2D uShadowMap;

                out vec4 fragColor;

                $GLSL_COMMON_FUNCTIONS
                $GLSL_PBR_OBJECT_SHADE

                void main() {
                    float layerIdx = floor(vMatLayer + 0.5);
                    vec4 texSample = texture(uTexArray, vec3(vUv, layerIdx));
                    vec3 fogLin = pow(max(uFogColor, vec3(0.01)), vec3(2.2));
                    float dist = length(uCamPos - vWorldPos);

                    if (abs(layerIdx - 13.0) < 0.5) {
                        if (vFx.y < -2.5) {
                            // Tapered luminous arrow trail & weapon swing arc streak
                            float tailFade = smoothstep(0.0, 0.96, vUv.x);
                            float core = 1.0 - abs(vUv.y * 2.0 - 1.0);
                            float streakA = tailFade * core * clamp(vFx.w, 0.0, 0.88);
                            if (streakA < 0.02) discard;
                            vec3 tCol = mix(vec3(1.0, 0.97, 0.88), vTint.rgb, 0.55);
                            fragColor = vec4(tCol, streakA);
                            return;
                        }
                        if (vFx.y < -1.5) {
                            float edge = 1.0 - abs(vUv.x * 2.0 - 1.0);
                            float tip = smoothstep(0.0, 0.20, vUv.y) * (1.0 - smoothstep(0.70, 1.0, vUv.y));
                            float rainA = edge * tip * clamp(vFx.w, 0.0, 0.36);
                            if (rainA < 0.015) discard;
                            fragColor = vec4(vec3(0.90, 0.94, 1.0), rainA);
                            return;
                        }
                        if (vFx.y < -0.5) {
                            float r = length(vUv * 2.0 - 1.0);
                            float shadowA = (1.0 - smoothstep(0.18, 1.0, r)) * clamp(vFx.w, 0.0, 0.48);
                            if (shadowA < 0.02) discard;
                            fragColor = vec4(0.05, 0.07, 0.12, shadowA);
                            return;
                        }
                        float alpha = texSample.a * clamp(1.0 - vFx.w * 0.65, 0.18, 0.84);
                        if (alpha < 0.02) discard;
                        vec3 tintLin = pow(max(vTint.rgb, vec3(0.01)), vec3(2.2));
                        vec3 smokeBase = mix(pow(texSample.rgb, vec3(2.2)) * tintLin, fogLin, 0.22);
                        float fog = clamp(1.0 - exp(-pow(dist * uFogDensity, 1.24)), 0.0, 0.78);
                        vec3 col = mix(smokeBase * (0.70 + uAmbientSky * 0.62), fogLin, fog);
                        if (vFx.y > 0.05) {
                            col += tintLin * vFx.y * 3.4 * (1.0 - fog);
                        }
                        fragColor = vec4(gradeMedievalFilm(col), alpha);
                        return;
                    }

                    if (abs(layerIdx - 12.0) < 0.5 && texSample.a < 0.34) {
                        discard;
                    }

                    bool isMetalLayer = (abs(layerIdx - 3.0) < 0.5 || abs(layerIdx - 8.0) < 0.5 || abs(layerIdx - 15.0) < 0.5 || abs(layerIdx - 18.0) < 0.5 || abs(layerIdx - 19.0) < 0.5);
                    float flatAmt = isMetalLayer ? 0.24 : 0.56;
                    vec4 pbrSample = texture(uPbrArray, vec3(vUv, layerIdx));
                    vec3 srgb = shadeObjectPbr(
                        vWorldPos, vNorm, vUv, vColor, layerIdx, vTint, vFx, vLightPos,
                        uCamPos, uSunDir, uSunColor, uAmbientSky, uAmbientGround, uFogColor, uFogDensity,
                        uTexArray, uPbrArray, uShadowMap, texSample, pbrSample, flatAmt
                    );
                    fragColor = vec4(srgb, 1.0);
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
            uPbrArrayLoc = GLES30.glGetUniformLocation(programId, "uPbrArray")
            uShadowMapLoc = GLES30.glGetUniformLocation(programId, "uShadowMap")
        }
    }

    class SkinnedProgram {
        val programId: Int
        val uModelLoc: Int
        val uVpLoc: Int
        val uLightVpLoc: Int
        val uJointMatsLoc: Int
        val uTintLoc: Int
        val uFxLoc: Int
        val uCamPosLoc: Int
        val uSunDirLoc: Int
        val uSunColorLoc: Int
        val uAmbientSkyLoc: Int
        val uAmbientGroundLoc: Int
        val uFogColorLoc: Int
        val uFogDensityLoc: Int
        val uTexArrayLoc: Int
        val uPbrArrayLoc: Int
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
                layout(location = 5) in vec4 aJoints;
                layout(location = 6) in vec4 aWeights;

                uniform mat4 uModel;
                uniform mat4 uVp;
                uniform mat4 uLightVp;
                uniform mat4 uJointMats[24];

                out vec3 vWorldPos;
                out vec3 vNorm;
                out vec2 vUv;
                out vec3 vColor;
                out float vMatLayer;
                out vec4 vLightPos;

                void main() {
                    int j0 = clamp(int(aJoints.x + 0.5), 0, 23);
                    int j1 = clamp(int(aJoints.y + 0.5), 0, 23);
                    int j2 = clamp(int(aJoints.z + 0.5), 0, 23);
                    int j3 = clamp(int(aJoints.w + 0.5), 0, 23);
                    mat4 skinMat = uJointMats[j0] * aWeights.x
                                 + uJointMats[j1] * aWeights.y
                                 + uJointMats[j2] * aWeights.z
                                 + uJointMats[j3] * aWeights.w;

                    vec4 sp = skinMat * vec4(aPos, 1.0);
                    vec3 sn = mat3(skinMat) * aNorm;
                    vec4 wp = uModel * sp;
                    vWorldPos = wp.xyz;
                    vNorm = normalize(mat3(uModel) * sn);
                    vUv = aUv;
                    vColor = aColor;
                    vMatLayer = aMatLayer;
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
                in vec4 vLightPos;

                uniform vec4 uTint;
                uniform vec4 uFx;
                uniform vec3 uCamPos;
                uniform vec3 uSunDir;
                uniform vec3 uSunColor;
                uniform vec3 uAmbientSky;
                uniform vec3 uAmbientGround;
                uniform vec3 uFogColor;
                uniform float uFogDensity;
                uniform sampler2DArray uTexArray;
                uniform sampler2DArray uPbrArray;
                uniform sampler2D uShadowMap;

                out vec4 fragColor;

                $GLSL_COMMON_FUNCTIONS
                $GLSL_PBR_OBJECT_SHADE

                void main() {
                    float layerIdx = floor(vMatLayer + 0.5);
                    vec4 texSample = texture(uTexArray, vec3(vUv, layerIdx));
                    vec4 pbrSample = texture(uPbrArray, vec3(vUv, layerIdx));
                    vec3 srgb = shadeObjectPbr(
                        vWorldPos, vNorm, vUv, vColor, layerIdx, uTint, uFx, vLightPos,
                        uCamPos, uSunDir, uSunColor, uAmbientSky, uAmbientGround, uFogColor, uFogDensity,
                        uTexArray, uPbrArray, uShadowMap, texSample, pbrSample, 0.14
                    );
                    fragColor = vec4(srgb, 1.0);
                }
            """.trimIndent()

            programId = compileProgram(vert, frag)
            uModelLoc = GLES30.glGetUniformLocation(programId, "uModel")
            uVpLoc = GLES30.glGetUniformLocation(programId, "uVp")
            uLightVpLoc = GLES30.glGetUniformLocation(programId, "uLightVp")
            uJointMatsLoc = GLES30.glGetUniformLocation(programId, "uJointMats")
            uTintLoc = GLES30.glGetUniformLocation(programId, "uTint")
            uFxLoc = GLES30.glGetUniformLocation(programId, "uFx")
            uCamPosLoc = GLES30.glGetUniformLocation(programId, "uCamPos")
            uSunDirLoc = GLES30.glGetUniformLocation(programId, "uSunDir")
            uSunColorLoc = GLES30.glGetUniformLocation(programId, "uSunColor")
            uAmbientSkyLoc = GLES30.glGetUniformLocation(programId, "uAmbientSky")
            uAmbientGroundLoc = GLES30.glGetUniformLocation(programId, "uAmbientGround")
            uFogColorLoc = GLES30.glGetUniformLocation(programId, "uFogColor")
            uFogDensityLoc = GLES30.glGetUniformLocation(programId, "uFogDensity")
            uTexArrayLoc = GLES30.glGetUniformLocation(programId, "uTexArray")
            uPbrArrayLoc = GLES30.glGetUniformLocation(programId, "uPbrArray")
            uShadowMapLoc = GLES30.glGetUniformLocation(programId, "uShadowMap")
        }
    }
}
