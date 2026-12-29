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

        float ridgedFbm3(vec2 p) {
            float v = 0.0;
            float amp = 0.54;
            mat2 rot = mat2(0.80, -0.60, 0.60, 0.80);
            for (int i = 0; i < 3; i++) {
                float n = 1.0 - abs(valueNoise(p) * 2.0 - 1.0);
                v += amp * n * n;
                p = rot * p * 2.12 + vec2(9.7, 5.3);
                amp *= 0.48;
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
            if (strength < 0.001 || dist > 1600.0 || dot(nXY, nXY) < 0.0004) return N;
            float fade = 1.0 - smoothstep(620.0, 1600.0, dist);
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

        // Fast 2-step tangent-space parallax relief offset so castle stone, roofs, mail, lamellar & timber pop in 3D
        vec2 parallaxOffsetUv(vec3 worldPos, vec3 N, vec3 V, vec2 uv, float layerIdx, highp sampler2DArray texArray, float dist) {
            if (dist > 220.0) return uv;
            float depthScale = (abs(layerIdx - 2.0) < 0.5 || abs(layerIdx - 25.0) < 0.5) ? 0.014
                : ((abs(layerIdx - 8.0) < 0.5 || abs(layerIdx - 15.0) < 0.5) ? 0.011
                : ((abs(layerIdx - 4.0) < 0.5 || abs(layerIdx - 16.0) < 0.5 || abs(layerIdx - 5.0) < 0.5) ? 0.009 : 0.0));
            if (depthScale < 0.001) return uv;
            float fade = 1.0 - smoothstep(105.0, 220.0, dist);
            vec3 dp1 = dFdx(worldPos);
            vec3 dp2 = dFdy(worldPos);
            vec2 duv1 = dFdx(uv);
            vec2 duv2 = dFdy(uv);
            float det = duv1.x * duv2.y - duv1.y * duv2.x;
            if (abs(det) < 1e-7) return uv;
            vec3 dp2perp = cross(dp2, N);
            vec3 dp1perp = cross(N, dp1);
            vec3 T = dp2perp * duv1.x + dp1perp * duv2.x;
            vec3 B = dp2perp * duv1.y + dp1perp * duv2.y;
            float invmax = max(dot(T, T), dot(B, B));
            if (invmax < 1e-8) return uv;
            float invScale = inversesqrt(invmax);
            vec3 tDir = normalize(T * invScale);
            vec3 bDir = normalize(B * invScale);
            float ndotv = max(abs(dot(N, V)), 0.35);
            vec2 viewTan = clamp(vec2(dot(V, tDir), dot(V, bDir)) / ndotv, vec2(-1.6), vec2(1.6));
            float h0 = 1.0 - dot(texture(texArray, vec3(uv, layerIdx)).rgb, vec3(0.30, 0.59, 0.11));
            vec2 uv1 = uv - viewTan * (h0 * depthScale * 0.55 * fade);
            float h1 = 1.0 - dot(texture(texArray, vec3(uv1, layerIdx)).rgb, vec3(0.30, 0.59, 0.11));
            return uv - viewTan * ((h0 * 0.4 + h1 * 0.6) * depthScale * fade);
        }

        float sampleShadowPcfSoft(highp sampler2D shadowTex, vec4 lightSpacePos, float ndotl) {
            return 1.0;
        }

        vec3 pbrDirect(vec3 N, vec3 V, vec3 L, vec3 albedo, float metallic, float roughness, vec3 lightColor) {
            vec3 H = normalize(V + L);
            float NdotL = max(dot(N, L), 0.0);
            float NdotV = max(dot(N, V), 0.001);
            float NdotH = max(dot(N, H), 0.0);
            float VdotH = max(dot(V, H), 0.0);

            vec3 F0 = mix(vec3(0.04), albedo, metallic);
            vec3 F = F0 + (1.0 - F0) * pow(clamp(1.0 - VdotH, 0.0001, 1.0), 5.0);

            float r = clamp(roughness, 0.12, 1.0);
            float a = r * r;
            float a2 = a * a;
            float denom = NdotH * NdotH * (a2 - 1.0) + 1.0;
            float D = a2 / (PI * denom * denom + 0.0001);

            float k = (r + 1.0);
            k = (k * k) / 8.0;
            float G = (NdotV / (NdotV * (1.0 - k) + k)) * (NdotL / (NdotL * (1.0 - k) + k));

            vec3 spec = (D * G * F) / max(4.0 * NdotV * NdotL, 0.001);
            // Subtle secondary lobe on forged steel so armor catches natural daylight without chrome glare
            if (metallic > 0.35) {
                float r2 = max(r * 0.55, 0.14);
                float aC = r2 * r2;
                float aC2 = aC * aC;
                float denC = NdotH * NdotH * (aC2 - 1.0) + 1.0;
                float DC = aC2 / (PI * denC * denC + 0.0001);
                float edgeAniso = mix(1.0, 1.12, pow(clamp(1.0 - abs(N.y), 0.0001, 1.0), 2.0));
                spec += (DC * F) * (0.09 * metallic * edgeAniso);
            }
            vec3 kD = (1.0 - F) * (1.0 - metallic);
            float energyBoost = 1.0 + metallic * (r * r * 0.15);
            float fD90 = 0.5 + 2.0 * r * VdotH * VdotH;
            float lightScatter = 1.0 + (fD90 - 1.0) * pow(clamp(1.0 - NdotL, 0.0001, 1.0), 5.0);
            float viewScatter = 1.0 + (fD90 - 1.0) * pow(clamp(1.0 - NdotV, 0.0001, 1.0), 5.0);
            float retroDiff = mix(1.0, lightScatter * viewScatter, clamp((r - 0.35) * 0.90, 0.0, 0.45));
            return (kD * albedo * (retroDiff / PI) + spec * energyBoost) * lightColor * NdotL;
        }

        const int MAX_POINT_LIGHTS = 12;

        vec3 evalDynamicPointLights(
            vec3 worldPos,
            vec3 N,
            vec3 V,
            vec3 albedo,
            float metallic,
            float roughness,
            int lightCount,
            vec4 posRad[MAX_POINT_LIGHTS],
            vec4 colInt[MAX_POINT_LIGHTS]
        ) {
            vec3 sum = vec3(0.0);
            for (int i = 0; i < MAX_POINT_LIGHTS; i++) {
                if (i >= lightCount) break;
                vec3 toL = posRad[i].xyz - worldPos;
                float distSq = dot(toL, toL);
                float rad = max(posRad[i].w, 1.0);
                float radSq = rad * rad;
                if (distSq >= radSq) continue;
                float dist = sqrt(max(distSq, 0.0001));
                float att = clamp(1.0 - dist / rad, 0.0, 1.0);
                att = att * att * (3.0 - 2.0 * att);
                vec3 L = toL / dist;
                vec3 lCol = colInt[i].rgb * (colInt[i].w * att * 1.35);
                sum += pbrDirect(N, V, L, albedo, metallic, clamp(roughness, 0.14, 0.90), lCol);
            }
            return sum;
        }
    """

    private const val GLSL_PBR_OBJECT_SHADE = """
        vec3 gradeMedievalFilm(vec3 linearHdr) {
            // Balanced natural ACES tone map with restrained color, gentle contrast, and no artificial bloom wash
            vec3 mapped = acesToneMap(linearHdr * 0.96);
            float lum = dot(mapped, vec3(0.299, 0.587, 0.114));
            mapped = mapped + vec3(0.012, 0.013, 0.015) * (1.0 - smoothstep(0.0, 0.24, lum));
            vec3 shadowTint = vec3(0.96, 0.98, 1.02);
            vec3 midTint = vec3(1.00, 1.00, 1.00);
            vec3 highlightTint = vec3(1.02, 1.00, 0.97);
            vec3 gradeTint = mix(shadowTint, midTint, smoothstep(0.06, 0.38, lum));
            gradeTint = mix(gradeTint, highlightTint, smoothstep(0.38, 0.78, lum));
            vec3 tinted = mapped * gradeTint;
            vec3 contrast = clamp((tinted - 0.5) * 1.04 + 0.5, 0.0, 1.0);
            float satLum = dot(contrast, vec3(0.299, 0.587, 0.114));
            vec3 sat = mix(vec3(satLum), contrast, 0.96);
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
            float flatAmount,
            int pointLightCount,
            vec4 pointLightPosRad[MAX_POINT_LIGHTS],
            vec4 pointLightCol[MAX_POINT_LIGHTS],
            float linearHdrOut,
            float uTimeVal,
            float rainWetness
        ) {
            vec3 fogLin = pow(max(fogColor, vec3(0.01)), vec3(2.2));
            float dist = length(camPos - worldPos);

            // Smooth PBR surface normals with strong 512px Sobel photographic micro-normal relief
            vec3 N = normalize(baseNorm);
            bool isFoliage = (abs(layerIdx - 10.0) < 0.5 || abs(layerIdx - 12.0) < 0.5 || abs(layerIdx - 14.0) < 0.5);
            bool isPhotoLayer = (abs(layerIdx - 0.0) < 0.5 || abs(layerIdx - 1.0) < 0.5 || abs(layerIdx - 2.0) < 0.5 || abs(layerIdx - 5.0) < 0.5 || abs(layerIdx - 25.0) < 0.5);
            bool isColoredProc = (abs(layerIdx - 4.0) < 0.5 || abs(layerIdx - 7.0) < 0.5 || abs(layerIdx - 10.0) < 0.5 || abs(layerIdx - 14.0) < 0.5 || abs(layerIdx - 17.0) < 0.5 || abs(layerIdx - 18.0) < 0.5 || (layerIdx >= 19.5 && layerIdx <= 23.5));

            float microStr = abs(layerIdx - 11.0) < 0.5 ? 0.06
                : (isPhotoLayer ? 0.62
                : (isFoliage ? 0.48
                : ((abs(layerIdx - 8.0) < 0.5 || abs(layerIdx - 15.0) < 0.5) ? 0.60
                : (abs(layerIdx - 16.0) < 0.5 ? 0.54
                : ((abs(layerIdx - 4.0) < 0.5 || abs(layerIdx - 17.0) < 0.5) ? 0.45
                : ((abs(layerIdx - 3.0) < 0.5 || abs(layerIdx - 18.0) < 0.5 || abs(layerIdx - 19.0) < 0.5) ? 0.42
                : ((abs(layerIdx - 9.0) < 0.5 || (layerIdx >= 19.5 && layerIdx <= 23.5)) ? 0.34
                : (abs(layerIdx - 24.0) < 0.5 ? 0.30 : 0.26))))))));
            N = perturbNormalFromPbr(worldPos, N, uv, pbrSample.ba * 2.0 - 1.0, microStr, dist);

            vec3 V = normalize(camPos - worldPos);
            vec3 L = normalize(sunDir);

            float tintFactor = (abs(layerIdx - 9.0) < 0.5) ? tint.a
                : ((layerIdx >= 19.5 && layerIdx <= 23.5) ? tint.a * 0.58
                : (abs(layerIdx - 16.0) < 0.5 ? tint.a * 0.16
                : (abs(layerIdx - 17.0) < 0.5 ? tint.a * 0.16
                : (abs(layerIdx - 4.0) < 0.5 ? tint.a * 0.10 : 0.0))));

            vec3 targetHue = mix(vColor, vColor * tint.rgb, tintFactor);
            vec3 baseSrgb;
            if (isPhotoLayer) {
                float vLum = dot(vColor, vec3(0.299, 0.587, 0.114));
                vec3 normTint = mix(vec3(1.0), vColor / max(vLum, 0.28), 0.18);
                float aoMod = mix(0.84, 1.04, clamp(vLum * 1.05, 0.0, 1.04));
                baseSrgb = texSample.rgb * normTint * aoMod;
                if (abs(layerIdx - 2.0) < 0.5) {
                    float stoneLum = dot(texSample.rgb, vec3(0.299, 0.587, 0.114));
                    baseSrgb *= mix(0.84, 1.06, smoothstep(0.18, 0.70, stoneLum));
                    float rainStreak = fbm2(vec2(worldPos.x * 0.12 + worldPos.z * 0.12, worldPos.y * 0.032));
                    baseSrgb *= mix(0.90, 1.03, smoothstep(0.28, 0.72, rainStreak));
                    float quartz = smoothstep(0.88, 0.98, valueNoise(uv * 38.0 + worldPos.xz * 0.14)) * (1.0 - smoothstep(100.0, 280.0, dist));
                    baseSrgb += vec3(0.03, 0.03, 0.025) * quartz;
                    float baseMoss = smoothstep(5.8, 0.35, worldPos.y) * smoothstep(0.4, 0.8, 1.0 - abs(N.y));
                    baseSrgb = mix(baseSrgb, baseSrgb * vec3(0.82, 0.94, 0.78), baseMoss * 0.28);
                } else if (abs(layerIdx - 25.0) < 0.5) {
                    float tileLum = dot(texSample.rgb, vec3(0.299, 0.587, 0.114));
                    float lichen = smoothstep(0.82, 0.96, valueNoise(uv * 22.0 + worldPos.xz * 0.09));
                    baseSrgb = mix(baseSrgb, baseSrgb * vec3(1.06, 0.90, 0.80), 0.38) * mix(0.84, 1.06, smoothstep(0.18, 0.72, tileLum));
                    baseSrgb = mix(baseSrgb, vec3(0.38, 0.43, 0.28), lichen * 0.12);
                }
            } else if (isColoredProc) {
                // Natural timber, oiled leather, wool & deep organic foliage with rich grain depth
                float texLum = max(dot(texSample.rgb, vec3(0.299, 0.587, 0.114)), 0.14);
                vec3 texDetail = mix(vec3(1.0), texSample.rgb / texLum, 0.64);
                vec3 richBase = mix(targetHue, targetHue * texDetail * mix(0.64, 1.20, clamp(texLum, 0.0, 1.0)), 0.94);
                if (isFoliage) {
                    baseSrgb = mix(richBase, texSample.rgb * mix(vec3(0.92), targetHue, 0.42), 0.42);
                    float fLum = dot(baseSrgb, vec3(0.299, 0.587, 0.114));
                    baseSrgb = mix(vec3(fLum), baseSrgb, 0.58);
                    if (abs(layerIdx - 14.0) < 0.5) {
                        baseSrgb *= vec3(0.92, 0.94, 0.88); // Muted natural spruce
                    } else if (abs(layerIdx - 10.0) < 0.5) {
                        baseSrgb *= vec3(0.98, 0.95, 0.82); // Natural muted olive oak
                    } else if (abs(layerIdx - 12.0) < 0.5) {
                        baseSrgb *= vec3(1.02, 0.94, 0.78); // Natural muted meadow grass blades
                    }
                } else if (abs(layerIdx - 4.0) < 0.5) {
                    baseSrgb = richBase * vec3(0.97, 0.85, 0.71); // Deep oiled walnut-oak timber patina
                } else if (abs(layerIdx - 17.0) < 0.5) {
                    baseSrgb = richBase * vec3(1.04, 0.90, 0.77); // Supple warm saddle-leather patina
                } else if (abs(layerIdx - 18.0) < 0.5) {
                    baseSrgb = richBase * vec3(0.88, 0.95, 1.08); // Blued forged dark iron
                } else {
                    baseSrgb = richBase;
                }
            } else {
                baseSrgb = texSample.rgb * targetHue;
                if (abs(layerIdx - 24.0) < 0.5) {
                    // Organic dapple & warm anatomical muscle variation on horses
                    float coatVar = valueNoise(uv * 11.0);
                    float dapple = smoothstep(0.32, 0.72, valueNoise(uv * 24.0 + vec2(3.1, 1.7)));
                    baseSrgb *= mix(0.86, 1.11, coatVar) * mix(0.93, 1.07, dapple);
                } else if (abs(layerIdx - 3.0) < 0.5) {
                    baseSrgb *= vec3(0.98, 1.01, 1.08); // Crisp forged steel cool gleam
                } else if (abs(layerIdx - 19.0) < 0.5) {
                    baseSrgb *= vec3(1.12, 0.97, 0.74); // Burnished royal brass/gold warmth
                }
            }

            if (isFoliage) {
                float crownLift = smoothstep(-0.35, 0.82, N.y);
                baseSrgb *= mix(vec3(0.94, 0.93, 0.89), vec3(1.02, 1.00, 0.95), crownLift);
            }

            // Grounded battle wear (kept subtle so clean armor & terrain stay crisp)
            float mudGrime = clamp(fx.z, 0.0, 1.0);
            float bloodStain = clamp(fx.w, 0.0, 1.0);
            if (!isFoliage && !isPhotoLayer && abs(layerIdx - 11.0) > 0.5) {
                float grimeMix = mudGrime * 0.25 * (1.0 - smoothstep(-0.25, 0.45, N.y));
                baseSrgb = mix(baseSrgb, vec3(0.26, 0.20, 0.13), grimeMix);
                if (bloodStain > 0.14) {
                    float bPatch = smoothstep(0.60, 0.84, valueNoise(uv * 5.0 + worldPos.xz * 0.06)) * bloodStain * 0.58;
                    baseSrgb = mix(baseSrgb, vec3(0.50, 0.07, 0.06), bPatch);
                }
            }

            // Dynamic rain wetness darkens stone, wood, leather & cloth and drops roughness for glistening wet armor
            float wetAmt = clamp(rainWetness, 0.0, 1.0);
            if (!isFoliage && wetAmt > 0.01) {
                float wetDark = mix(0.24, 0.14, clamp(pbrSample.g, 0.0, 1.0));
                float upMask = 0.55 + 0.45 * smoothstep(-0.2, 0.85, N.y);
                baseSrgb *= (1.0 - wetAmt * wetDark * upMask);
            }

            vec3 albedo = pow(clamp(baseSrgb, 0.0, 1.0), vec3(2.2));
            float metallic = clamp(pbrSample.g, 0.0, 0.97);
            float roughness = clamp(pbrSample.r, 0.11, 0.92);
            if (wetAmt > 0.01 && !isFoliage) {
                float wetMaskObj = wetAmt * (0.48 + 0.52 * smoothstep(-0.2, 0.85, N.y));
                roughness = mix(roughness, max(roughness * 0.34, 0.08), wetMaskObj);
            }
            // Geometric specular anti-aliasing (Toksvig / Kaplanyan variance) eliminates shimmering mail/armor at distance
            vec3 dNdx = dFdx(N);
            vec3 dNdy = dFdy(N);
            float nVar = min(0.5 * (dot(dNdx, dNdx) + dot(dNdy, dNdy)), 0.18);
            roughness = clamp(sqrt(max(roughness * roughness + nVar, 0.0001)), 0.10, 0.96);

            // Animated rain-droplet micro-ripples on wet horizontal stone/armor/timber & glistening vertical rainwater streaks
            if (!isFoliage && wetAmt > 0.15 && dist < 210.0) {
                float rainFade = (1.0 - smoothstep(105.0, 210.0, dist)) * smoothstep(0.15, 0.55, wetAmt);
                float topFace = smoothstep(0.56, 0.92, N.y);
                if (topFace > 0.02) {
                    vec2 rpGrid = worldPos.xz * 0.52;
                    vec2 rpCell = floor(rpGrid);
                    vec2 rpLocal = fract(rpGrid) - 0.5;
                    float rpPhase = fract(uTimeVal * 1.15 + hash21(rpCell) * 9.7);
                    float rpRad = length(rpLocal);
                    float rpRing = sin((rpRad - rpPhase * 0.45) * 42.0) * exp(-abs(rpRad - rpPhase * 0.45) * 15.0) * (1.0 - rpPhase);
                    vec2 rpDir = rpRad > 0.001 ? rpLocal / rpRad : vec2(0.0);
                    float rpAmt = rpRing * 0.11 * topFace * rainFade;
                    N = normalize(N + vec3(rpDir.x * rpAmt, 0.0, rpDir.y * rpAmt));
                }
                float sideFace = 1.0 - smoothstep(0.25, 0.72, abs(N.y));
                if (sideFace > 0.05) {
                    float drip = smoothstep(0.58, 0.88, valueNoise(vec2((worldPos.x + worldPos.z) * 1.1, worldPos.y * 0.35 + uTimeVal * 1.85)));
                    roughness = clamp(roughness - drip * sideFace * rainFade * 0.18, 0.07, 0.96);
                }
            }

            float ndotl = dot(N, L);
            float shadow = 1.0;

            float microShadow = 1.0;
            vec3 direct = pbrDirect(N, V, L, albedo, metallic, roughness, sunColor);
            float sunPlane = smoothstep(-0.08, 0.56, ndotl);
            direct += albedo * (1.0 - metallic) * sunColor * sunPlane * 0.06;

            // Restrained translucency through foliage
            if (isFoliage) {
                float wrapDiff = clamp((ndotl + 0.46) / 1.46, 0.0, 1.0);
                float backTrans = pow(clamp(dot(-V, L), 0.0001, 1.0), 3.0) * (0.35 + 0.65 * wrapDiff);
                direct += albedo * sunColor * (wrapDiff * 0.08 + backTrans * 0.14);
            }

            // Clean hemisphere ambient with no shadow or crevice darkening
            float hemi = N.y * 0.5 + 0.5;
            float cavityAo = 1.0;
            vec3 skyFill = mix(ambientGround * 1.06 + sunColor * 0.02, ambientSky * 1.04, hemi);

            // Restrained sky/ground environment reflection so forged steel looks metallic instead of chrome/plastic
            vec3 R = reflect(-V, N);
            float specPow = mix(160.0, 14.0, roughness);
            float sunSpec = pow(max(dot(R, L), 0.0001), specPow) * (1.0 - roughness * 0.45);
            float horizonBand = exp(-abs(R.y) * 4.5);
            vec3 envZenith = ambientSky * 1.20;
            float envCloud = smoothstep(0.42, 0.74, fbm2((worldPos.xz * 0.006) + R.xz * 1.1 + vec2(uTimeVal * 0.015, 0.0)));
            envZenith = mix(envZenith, vec3(0.92, 0.90, 0.86) * 0.95 + ambientSky * 0.55, envCloud * 0.16 * smoothstep(0.05, 0.55, R.y));
            vec3 envHorizon = mix(fogLin * 0.95, sunColor * 0.28, pow(max(dot(R, L), 0.0001), 2.2) * 0.40);
            vec3 envGround = ambientGround * 0.92 + vec3(0.04, 0.035, 0.03);
            vec3 envTint = mix(envGround, envZenith, clamp(R.y * 0.5 + 0.5, 0.0, 1.0));
            envTint = mix(envTint, envHorizon, horizonBand * 0.65);

            float NdotV = clamp(dot(N, V), 0.001, 0.999);
            vec3 F0 = mix(vec3(0.04), albedo, metallic);
            vec3 Fenv = F0 + (max(vec3(1.0 - roughness), F0) - F0) * pow(1.0 - NdotV, 3.0);

            float specOcc = 1.0;
            vec3 ambient = albedo * (1.0 - metallic) * skyFill
                         + Fenv * envTint * mix(0.10, 0.72, metallic) * specOcc
                         + sunColor * sunSpec * mix(0.05, 0.65, metallic);

            // Subtle material finishes (no plastic sheen, glitter, or blown-out rim outlines)
            bool isCloth = (abs(layerIdx - 9.0) < 0.5 || (layerIdx >= 19.5 && layerIdx <= 23.5));
            bool isSkin = (abs(layerIdx - 11.0) < 0.5);
            bool isHorseCoat = (abs(layerIdx - 24.0) < 0.5 || abs(layerIdx - 7.0) < 0.5);
            bool isLeather = (abs(layerIdx - 17.0) < 0.5);
            float nearDetail = 1.0 - smoothstep(110.0, 320.0, dist);
            if (isCloth) {
                float weave = (sin(uv.x * 112.0) * sin(uv.y * 112.0)) * 0.04 * (0.45 + 0.55 * nearDetail);
                albedo *= clamp(1.0 + weave, 0.90, 1.10);
            } else if (metallic > 0.35 && dist < 400.0) {
                float patina = valueNoise(uv * 30.0 + worldPos.xz * 0.08);
                float brushed = (sin(uv.y * 165.0 + patina * 3.0) * 0.5 + 0.5) * nearDetail;
                roughness = clamp(roughness + (patina - 0.5) * 0.12 - brushed * 0.03, 0.18, 0.90);
                albedo *= mix(0.92, 1.06, patina) * mix(1.0, 1.03, brushed);
            } else if (isLeather && dist < 240.0) {
                float pebble = valueNoise(uv * 68.0);
                roughness = clamp(roughness + (pebble - 0.5) * 0.10 * nearDetail, 0.28, 0.78);
            }
            float rimMask = pow(1.0 - NdotV, isCloth ? 2.40 : (isHorseCoat ? 2.50 : 3.00));
            float backSun = clamp(dot(-V, L) * 0.5 + 0.5, 0.0, 1.0);
            float clothTrans = isCloth ? pow(clamp(dot(-V, L), 0.0001, 1.0), 3.0) * mix(0.35, 1.0, shadow) * 0.14 : 0.0;
            vec3 clothSheen = isCloth ? ((albedo * 1.08 + sunColor * 0.14) * pow(1.0 - NdotV, 2.4) * 0.16 * mix(0.60, 1.0, shadow)
                                       + albedo * sunColor * clothTrans) : vec3(0.0);
            float foliageTrans = isFoliage ? pow(clamp(dot(-V, L) * 0.65 + 0.35, 0.0001, 1.0), 2.8) * mix(0.40, 1.0, shadow) * 0.20 : 0.0;
            vec3 foliageSss = isFoliage ? (albedo * vec3(1.18, 1.24, 0.72) * sunColor * foliageTrans
                                         + albedo * ambientSky * smoothstep(-0.2, 0.8, N.y) * 0.12) : vec3(0.0);
            vec3 metalSparkle = vec3(0.0);
            if (metallic > 0.35 && dist < 300.0) {
                float sparkCell = valueNoise(uv * 62.0 + worldPos.xz * 0.38);
                float sparkMask = smoothstep(0.80, 0.96, sparkCell) * pow(max(dot(R, L), 0.0001), 24.0);
                metalSparkle = mix(vec3(1.0), albedo, 0.35) * sunColor * sparkMask * metallic * (1.0 - smoothstep(130.0, 300.0, dist)) * 0.14 * shadow;
            }
            vec3 skinSss = isSkin ? (albedo * vec3(1.18, 0.72, 0.56) * clamp((ndotl + 0.50) * 0.55, 0.0, 1.0) * 0.18 * sunColor * mix(0.55, 1.0, shadow)
                                   + sunColor * pow(max(dot(R, L), 0.0001), 22.0) * 0.05 * shadow
                                   + ambientSky * albedo * pow(clamp(1.0 - NdotV, 0.0001, 1.0), 3.0) * 0.05) : vec3(0.0);
            bool isHairStrand = (abs(layerIdx - 7.0) < 0.5);
            vec3 hairAniso = vec3(0.0);
            if (isHairStrand) {
                vec3 T = normalize(cross(N, vec3(0.0, 0.0, 1.0)) + vec3(0.0, 1.0, 0.0) * 0.001);
                vec3 H = normalize(L + V);
                float TdotH = dot(T, H);
                float sinTH = sqrt(max(1.0 - TdotH * TdotH, 0.0001));
                float primaryBand = pow(max(sinTH, 0.0001), 36.0);
                float secondaryBand = pow(max(sqrt(max(1.0 - clamp(TdotH + 0.16, -0.99, 0.99) * clamp(TdotH + 0.16, -0.99, 0.99), 0.0001)), 0.0001), 16.0);
                hairAniso = (sunColor * primaryBand * 0.14 + mix(albedo, sunColor, 0.40) * secondaryBand * 0.09) * mix(0.50, 1.0, shadow);
            }
            vec3 coatSheen = isHorseCoat ? (albedo * 0.65 + sunColor * 0.16) * pow(clamp(1.0 - NdotV, 0.0001, 1.0), 2.40) * 0.16 * mix(0.55, 1.0, shadow)
                                         + sunColor * pow(max(dot(R, L), 0.0001), 38.0) * 0.10 * smoothstep(0.0, 0.8, N.y) * shadow
                                         + hairAniso : vec3(0.0);
            vec3 leatherSheen = isLeather ? ((sunColor * 0.16 + albedo * 0.22) * pow(clamp(1.0 - NdotV, 0.0001, 1.0), 2.60) * 0.14 * mix(0.55, 1.0, shadow)
                                           + sunColor * pow(max(dot(R, L), 0.0001), 36.0) * 0.08 * shadow) : vec3(0.0);
            vec3 clothBrocade = vec3(0.0);
            if (isCloth && dist < 240.0) {
                float threadMask = smoothstep(0.80, 0.96, sin(uv.x * 96.0 + uv.y * 32.0) * sin(uv.y * 96.0 - uv.x * 24.0) * 0.5 + 0.5);
                clothBrocade = sunColor * mix(albedo, vec3(0.95, 0.84, 0.58), 0.40) * threadMask * pow(max(dot(R, L), 0.0001), 18.0) * 0.05 * shadow * (1.0 - smoothstep(120.0, 240.0, dist));
            }
            vec3 metalChamfer = (metallic > 0.35) ? (mix(ambientSky, sunColor, 0.50) * pow(clamp(1.0 - NdotV, 0.0001, 1.0), 3.6) * metallic * 0.12 * (0.50 + 0.50 * shadow)) : vec3(0.0);
            float coatWeight = max((metallic > 0.48) ? 0.16 : (isHorseCoat ? 0.10 : (isLeather ? 0.08 : 0.0)), wetAmt * (isFoliage ? 0.0 : 0.18));
            vec3 clearcoatSpec = vec3(0.0);
            if (coatWeight > 0.01) {
                float cSpec = pow(max(dot(R, L), 0.0001), mix(140.0, 190.0, wetAmt));
                float cFres = 0.04 + 0.96 * pow(clamp(1.0 - NdotV, 0.0001, 1.0), 4.0);
                vec3 cEnv = mix(envHorizon, envZenith * 0.90, clamp(R.y * 0.5 + 0.5, 0.0, 1.0));
                clearcoatSpec = (sunColor * cSpec * (0.42 + wetAmt * 0.22) * shadow + cEnv * cFres * (0.18 + wetAmt * 0.14)) * coatWeight;
            }
            vec3 groundBounce = albedo * (1.0 - metallic * 0.55) * ambientGround * clamp(-N.y * 0.75 + 0.25, 0.0, 1.0) * 0.42;
            vec3 rimLight = mix(ambientSky * 0.45, sunColor * 0.40, backSun) * rimMask * mix(0.06, 0.24, metallic)
                          + clothSheen + clothBrocade + foliageSss + metalSparkle + metalChamfer + skinSss + coatSheen + leatherSheen + clearcoatSpec + groundBounce;

            vec3 hdr = direct + ambient + rimLight;

            if (pointLightCount > 0) {
                hdr += evalDynamicPointLights(worldPos, N, V, albedo, metallic, roughness, pointLightCount, pointLightPosRad, pointLightCol);
            }

            if (fx.x > 0.01) {
                hdr = mix(hdr, vec3(1.45, 0.46, 0.24), fx.x * 0.60);
            }
            if (fx.y > 0.01) {
                float rim = pow(clamp(1.0 - NdotV, 0.0001, 1.0), 2.2);
                hdr += tint.rgb * rim * fx.y * 0.85;
            }

            float heightFog = exp(-max(worldPos.y, 0.0) * 0.030) * 0.38 + 0.62;
            float fog = clamp(1.0 - exp(-pow(max(dist * fogDensity * heightFog, 0.0001), 1.24)), 0.0, 0.82);
            float mistNoise = fbm2(worldPos.xz * 0.0042 + vec2(uTimeVal * 0.008, -uTimeVal * 0.005));
            float valleyMistObj = smoothstep(180.0, 760.0, dist) * exp(-max(worldPos.y, 0.0) * 0.09) * smoothstep(0.32, 0.78, mistNoise) * 0.12;
            fog = clamp(fog + valleyMistObj, 0.0, 0.82);
            vec3 rayleighHaze = mix(fogLin, ambientSky * 1.02 + fogLin * 0.42, 0.25);
            vec3 horizonTint = mix(rayleighHaze, sunColor * 0.30, pow(max(dot(-V, L), 0.0001), 5.0) * 0.18);
            hdr = mix(hdr, horizonTint, fog);

            return linearHdrOut > 0.5 ? max(hdr, vec3(0.0)) : gradeMedievalFilm(hdr);
        }
    """

    class SkyProgram {
        val programId: Int
        val uInvVpLoc: Int
        val uSunDirLoc: Int
        val uZenithColorLoc: Int
        val uHorizonColorLoc: Int
        val uTimeLoc: Int
        val uLinearHdrLoc: Int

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
                uniform float uLinearHdrOutput;
                out vec4 fragColor;
                $GLSL_SKY_COMMON
                void main() {
                    vec4 nearPt = uInvVp * vec4(vNdc, -1.0, 1.0);
                    vec4 farPt = uInvVp * vec4(vNdc, 1.0, 1.0);
                    vec3 ray = normalize(farPt.xyz / farPt.w - nearPt.xyz / nearPt.w);
                    vec3 sunDir = normalize(uSunDir);

                    vec3 zenithLin = pow(max(uZenithColor, vec3(0.01)), vec3(2.2));
                    vec3 horizonLin = pow(max(uHorizonColor, vec3(0.01)), vec3(2.2));

                    float elev = clamp(ray.y, 0.0001, 1.0);
                    vec3 deepZenith = zenithLin * vec3(0.92, 0.96, 1.04);
                    vec3 sky = mix(horizonLin, deepZenith, pow(elev, 0.52));

                    float sunDot = max(dot(ray, sunDir), 0.0);
                    float antiSunDot = max(dot(ray, -sunDir), 0.0);
                    float horizonBand = exp(-elev * 5.0);
                    vec3 sunGlow = vec3(1.0, 0.93, 0.80);
                    float sunHaloRing = exp(-pow(max(abs(sunDot - 0.927) * 28.0, 0.0001), 2.0)) * 0.03;
                    sky += sunGlow * (pow(max(sunDot, 0.0001), 4.0) * horizonBand * 0.22 + pow(max(sunDot, 0.0001), 7.0) * 0.14 + pow(max(sunDot, 0.0001), 54.0) * 0.32 + sunHaloRing);
                    sky += vec3(1.85, 1.62, 1.28) * smoothstep(0.9964, 0.9986, sunDot);

                    float lowSun = smoothstep(0.55, 0.08, sunDir.y);
                    float beltMask = exp(-pow(max((elev - 0.09) * 9.0, 0.0001), 2.0)) * pow(max(antiSunDot, 0.0001), 1.8) * lowSun;
                    sky += vec3(0.32, 0.20, 0.28) * beltMask * 0.18;

                    // Subtle twinkling multi-color starfield, Milky Way stardust band & cratered moon disc during twilight & night
                    float nightFactor = clamp(1.0 - dot(zenithLin, vec3(0.3, 0.6, 0.9)) * 4.5, 0.0, 1.0);
                    if (nightFactor > 0.05 && ray.y > 0.04) {
                        vec3 moonDir = normalize(vec3(-sunDir.x, max(abs(sunDir.y), 0.34), -sunDir.z));
                        float moonDot = max(dot(ray, moonDir), 0.0);
                        sky += vec3(0.45, 0.60, 0.88) * pow(max(moonDot, 0.0001), 14.0) * 0.34 * nightFactor;
                        float moonMask = smoothstep(0.9978, 0.9988, moonDot);
                        if (moonMask > 0.001) {
                            vec2 mUv = (ray.xz - moonDir.xz) * 14.0;
                            float mare = fbm2(mUv * 1.45 + vec2(2.3, 1.7));
                            vec3 moonCol = mix(vec3(0.68, 0.74, 0.86), vec3(1.18, 1.22, 1.28), smoothstep(0.32, 0.70, mare));
                            sky += moonCol * moonMask * 1.25 * nightFactor;
                        }

                        // Delicate diagonal Milky Way stardust band arching across the night dome
                        float mwCoord = (ray.x * 0.62 + ray.z * 0.54 - ray.y * 0.58);
                        float mwBand = exp(-mwCoord * mwCoord * 12.0) * smoothstep(0.08, 0.36, ray.y);
                        float mwDust = fbm3(ray.xz / max(ray.y + 0.35, 0.25) * 2.2 + vec2(3.1, -1.7));
                        sky += vec3(0.18, 0.24, 0.38) * mwBand * smoothstep(0.28, 0.78, mwDust) * nightFactor * 0.85;

                        // Multi-magnitude twinkling stars with subtle blue-white & amber stellar hues
                        vec2 sUv = ray.xz / max(ray.y + 0.25, 0.2) * 38.0;
                        vec2 sCell = floor(sUv);
                        float sHash = fract(sin(dot(sCell, vec2(127.1, 311.7))) * 43758.5453);
                        float sHue = fract(sin(dot(sCell, vec2(269.5, 183.3))) * 43758.5453);
                        vec3 starCol = mix(vec3(0.84, 0.92, 1.0), vec3(1.0, 0.90, 0.72), smoothstep(0.35, 0.95, sHue));
                        float twinkle = 0.52 + 0.48 * sin(uTime * (2.2 + sHue * 1.8) + sHash * 30.0);
                        float starMask = smoothstep(0.990, 0.9985, sHash) * smoothstep(0.05, 0.26, ray.y);
                        sky += starCol * starMask * twinkle * nightFactor * 1.35;

                        // Occasional silent shooting star meteor streaking gently across the night sky
                        float metPhase = fract(uTime * 0.085);
                        if (metPhase < 0.22 && ray.y > 0.16) {
                            float mCycle = floor(uTime * 0.085);
                            float mSeed = fract(sin(mCycle * 71.3) * 43758.5453);
                            float mt = metPhase / 0.22;
                            vec2 mStart = vec2((mSeed - 0.5) * 1.2, 0.58 + fract(mSeed * 7.1) * 0.24);
                            vec2 mDir = normalize(vec2(mSeed > 0.5 ? 1.0 : -1.0, -0.45));
                            vec2 mHead = mStart + mDir * (mt * 0.52);
                            vec2 mP = ray.xz / max(ray.y + 0.2, 0.2);
                            vec2 rel = mP - mHead;
                            float proj = dot(rel, -mDir);
                            float perp = abs(dot(rel, vec2(-mDir.y, mDir.x)));
                            float streak = smoothstep(0.008, 0.001, perp) * smoothstep(0.14, 0.0, proj) * step(-0.004, proj);
                            float fade = sin(mt * 3.14159);
                            sky += vec3(0.88, 0.94, 1.0) * streak * fade * nightFactor * 1.45;
                        }
                    }

                    // Multi-layered domain-warped billowing cumulus clouds with 3-step sun transmittance relief
                    if (ray.y > 0.010) {
                        vec2 cuvBase = ray.xz / (ray.y + 0.16);
                        vec2 warp = vec2(fbm2(cuvBase * 0.28 + vec2(uTime * 0.003, 1.4)), fbm2(cuvBase * 0.28 + vec2(4.7, -uTime * 0.002))) * 0.44;
                        vec2 cuv1 = (cuvBase + warp) * 0.48 + vec2(uTime * 0.006, uTime * 0.0025);
                        vec2 cuv2 = (cuvBase + warp * 0.6) * 1.28 + vec2(uTime * 0.010, -uTime * 0.004) + vec2(4.2, 9.1);
                        float n1 = fbm3(cuv1);
                        float n2 = fbm2(cuv2);
                        float density = n1 * 0.64 + n2 * 0.36;
                        float layerMask = smoothstep(0.38, 0.57, density) * smoothstep(0.012, 0.11, ray.y) * smoothstep(0.99, 0.26, ray.y);
                        vec2 sunStep = sunDir.xz;
                        float occ1 = fbm2(cuv1 + sunStep * 0.10);
                        float occ2 = fbm2(cuv1 + sunStep * 0.24);
                        float opticalDepth = max(occ1 - 0.36, 0.0) * 1.45 + max(occ2 - 0.39, 0.0) * 1.10;
                        float transmittance = exp(-opticalDepth * 2.45);
                        float litGrad = clamp(mix(transmittance, 0.54 + (density - occ1) * 3.8, 0.48) + smoothstep(0.42, 0.80, n1) * 0.38, 0.0, 1.0);
                        float powder = (1.0 - exp(-density * 3.8)) * transmittance;
                        float silverLining = pow(max(sunDot, 0.0001), 4.2) * (1.0 - smoothstep(0.36, 0.72, density)) * 0.42;
                        float underGlow = smoothstep(0.34, 0.04, ray.y) * smoothstep(0.30, 0.68, density) * pow(max(sunDot, 0.0001), 2.0) * (1.0 - nightFactor) * 0.28;
                        vec3 cShadow = mix(horizonLin * 0.44, deepZenith * 0.42, 0.60) + vec3(0.90, 0.56, 0.34) * underGlow * 0.26;
                        vec3 cLit = mix(horizonLin * 1.02, vec3(1.02, 0.98, 0.92), 0.78) + vec3(1.02, 0.88, 0.66) * (silverLining + underGlow * 0.38 + powder * 0.16);
                        sky = mix(sky, mix(cShadow, cLit, litGrad), layerMask * mix(0.88, 0.30, nightFactor));

                        vec2 cirrusUv = cuvBase * 0.26 + vec2(1.7 + uTime * 0.003, -3.1 - uTime * 0.0015);
                        float cirrus = smoothstep(0.48, 0.78, fbm2(cirrusUv)) * smoothstep(0.07, 0.32, ray.y) * 0.20;
                        vec3 cirrusCol = mix(horizonLin * 0.96, vec3(0.96, 0.94, 0.92), 0.52) + sunGlow * pow(max(sunDot, 0.0001), 6.0) * 0.12;
                        sky = mix(sky, cirrusCol, cirrus * (1.0 - nightFactor * 0.72));

                        // Crisp faint soaring eagle/hawk silhouettes drifting gently across sunlit distant horizon
                        if (ray.y > 0.09 && ray.y < 0.36 && nightFactor < 0.45) {
                            vec2 birdGrid = vec2(atan(ray.z, ray.x) * 9.0 + uTime * 0.042, ray.y * 16.0);
                            vec2 bCell = floor(birdGrid);
                            vec2 bLocal = fract(birdGrid) - 0.5;
                            float bSeed = hash21(bCell);
                            if (bSeed > 0.90) {
                                float flap = sin(uTime * 5.5 + bSeed * 40.0) * 0.06;
                                float bx = bLocal.x + sin(uTime * 0.4 + bSeed * 12.0) * 0.12;
                                float by = bLocal.y - abs(bx) * (0.28 + flap) + cos(uTime * 0.35 + bSeed * 9.0) * 0.08;
                                float wing = smoothstep(0.11, 0.04, abs(bx)) * smoothstep(0.022, 0.004, abs(by));
                                sky = mix(sky, mix(zenithLin * 0.16, horizonLin * 0.35, 0.35), wing * 0.72 * (1.0 - nightFactor));
                            }
                        }
                    }

                    // 3-tier ridged-FBM alpine mountain silhouettes (evaluated only near horizon band to save GPU!)
                    if (ray.y < 0.16 && ray.y > -0.10) {
                        float azim = atan(ray.z, ray.x);
                        vec2 sunAz = normalize(sunDir.xz + vec2(0.0001));
                        float sunFacing = pow(clamp(dot(normalize(vec2(ray.x, ray.z) + vec2(0.0001)), sunAz) * 0.5 + 0.5, 0.0001, 1.0), 2.6);
                        vec3 valleyMist = mix(horizonLin * 1.08, vec3(1.10, 0.96, 0.80), sunFacing * 0.40 * (1.0 - nightFactor));
                        float azStep = 0.014;
                        float farPeak = 0.036 + ridgedFbm3(vec2(azim * 2.55 + 1.2, 0.8)) * 0.112;
                        if (ray.y < farPeak) {
                            float farPeakR = 0.036 + ridgedFbm3(vec2((azim + azStep) * 2.55 + 1.2, 0.8)) * 0.112;
                            float t = clamp((farPeak - ray.y) / 0.10, 0.0, 1.0);
                            float slope = clamp((farPeakR - farPeak) * 18.0 * (-sunAz.x * sin(azim) + sunAz.y * cos(azim)), -1.0, 1.0);
                            float litFace = smoothstep(-0.45, 0.65, slope + sunFacing * 0.35 - 0.15);
                            float gully = smoothstep(0.32, 0.72, ridgedFbm3(vec2(azim * 14.0, ray.y * 18.0)));
                            float snowCap = smoothstep(0.056, 0.098, ray.y + gully * 0.018) * (1.0 - nightFactor * 0.68);
                            vec3 rockShade = mix(horizonLin * 0.58, zenithLin * 0.46, 0.45);
                            vec3 rockLit = mix(horizonLin * 0.96, vec3(1.12, 0.92, 0.72), sunFacing * 0.48);
                            vec3 ridgeCol = mix(rockShade, rockLit, litFace) * mix(1.0, 0.78, t * 0.6);
                            vec3 snowLit = mix(vec3(0.98, 1.02, 1.08), vec3(1.28, 0.92, 0.66), litFace * (0.4 + sunFacing * 0.6));
                            ridgeCol = mix(ridgeCol, snowLit, snowCap * 0.76);
                            ridgeCol = mix(ridgeCol, valleyMist, smoothstep(0.042, 0.002, ray.y) * 0.50);
                            sky = mix(sky, ridgeCol, 0.84);
                        }
                        if (ray.y < 0.09) {
                            float midPeak = 0.016 + ridgedFbm3(vec2(azim * 3.85 - 2.3, 3.1)) * 0.068;
                            if (ray.y < midPeak) {
                                float midPeakR = 0.016 + ridgedFbm3(vec2((azim + azStep) * 3.85 - 2.3, 3.1)) * 0.068;
                                float t = clamp((midPeak - ray.y) / 0.068, 0.0, 1.0);
                                float slope = clamp((midPeakR - midPeak) * 20.0 * (-sunAz.x * sin(azim) + sunAz.y * cos(azim)), -1.0, 1.0);
                                float litFace = smoothstep(-0.4, 0.6, slope + sunFacing * 0.30 - 0.12);
                                vec3 ridgeCol = mix(mix(horizonLin * 0.36, zenithLin * 0.38, 0.48), horizonLin * 0.82, litFace * 0.72);
                                ridgeCol += vec3(0.52, 0.34, 0.16) * sunFacing * litFace * (1.0 - t) * 0.28 * (1.0 - nightFactor);
                                ridgeCol = mix(ridgeCol, valleyMist, smoothstep(0.022, -0.004, ray.y) * 0.44);
                                sky = mix(sky, ridgeCol, 0.86);
                            }
                        }
                        if (ray.y < 0.05) {
                            float nearPeak = 0.004 + ridgedFbm3(vec2(azim * 5.6 + 4.7, 6.4)) * 0.040;
                            if (ray.y < nearPeak) {
                                float nearPeakR = 0.004 + ridgedFbm3(vec2((azim + azStep) * 5.6 + 4.7, 6.4)) * 0.040;
                                float t = clamp((nearPeak - ray.y) / 0.044, 0.0, 1.0);
                                float slope = clamp((nearPeakR - nearPeak) * 22.0 * (-sunAz.x * sin(azim) + sunAz.y * cos(azim)), -1.0, 1.0);
                                float litFace = smoothstep(-0.35, 0.60, slope + sunFacing * 0.25 - 0.10);
                                vec3 pineShade = vec3(0.08, 0.17, 0.17) * (1.0 - nightFactor * 0.72);
                                vec3 pineLit = vec3(0.20, 0.30, 0.21) * (1.0 - nightFactor * 0.68);
                                vec3 pineTint = mix(pineShade, pineLit, litFace);
                                vec3 ridgeCol = mix(horizonLin * 0.54, pineTint, 0.48 + t * 0.34);
                                ridgeCol += vec3(0.36, 0.26, 0.12) * sunFacing * litFace * (1.0 - t) * 0.22 * (1.0 - nightFactor);
                                ridgeCol = mix(ridgeCol, valleyMist, smoothstep(0.008, -0.012, ray.y) * 0.34);
                                sky = mix(sky, ridgeCol, 0.88);
                            }
                        }
                    }

                    sky += vec3(1.05, 0.88, 0.66) * pow(max(sunDot, 0.0001), 16.0) * 0.12 * (1.0 - nightFactor * 0.8);
                    if (uLinearHdrOutput > 0.5) {
                        fragColor = vec4(max(sky, vec3(0.0)), 1.0);
                    } else {
                        vec3 mapped = acesToneMap(sky * 0.94);
                        fragColor = vec4(pow(clamp(mapped, 0.0, 1.0), vec3(1.0 / 2.2)), 1.0);
                    }
                }
            """.trimIndent()
            programId = compileProgram(vert, frag)
            uInvVpLoc = GLES30.glGetUniformLocation(programId, "uInvVp")
            uSunDirLoc = GLES30.glGetUniformLocation(programId, "uSunDir")
            uZenithColorLoc = GLES30.glGetUniformLocation(programId, "uZenithColor")
            uHorizonColorLoc = GLES30.glGetUniformLocation(programId, "uHorizonColor")
            uTimeLoc = GLES30.glGetUniformLocation(programId, "uTime")
            uLinearHdrLoc = GLES30.glGetUniformLocation(programId, "uLinearHdrOutput")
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
                        float gust = 0.70 + 0.30 * sin(uTime * 0.78 + iFx.z * 0.25 + iM3.x * 0.025 + iM3.z * 0.018);
                        float tipW = clamp(lp.y * 0.16, 0.0, 0.26);
                        float sx = sin(uTime * 2.25 + iFx.z + lp.x * 1.4) * gust * tipW;
                        float sz = cos(uTime * 1.75 + iFx.z * 1.3 + lp.z * 1.1) * gust * tipW * 0.62;
                        lp.x += sx;
                        lp.z += sz;
                        lp.y -= (abs(sx) + abs(sz)) * 0.14;
                    } else if (abs(aMatLayer - 10.0) < 0.5 || abs(aMatLayer - 14.0) < 0.5) {
                        float gust = 0.72 + 0.28 * sin(uTime * 0.68 + iFx.z * 0.2 + iM3.x * 0.016);
                        float swayW = clamp((lp.y - 1.5) * 0.036, 0.0, 0.20);
                        lp.x += sin(uTime * 1.35 + iFx.z) * gust * swayW;
                        lp.z += cos(uTime * 1.08 + iFx.z * 1.27) * gust * swayW * 0.58;
                    } else if (iFx.z < -10.0 && lp.y < -0.25) {
                        float phase = -iFx.z - 12.0;
                        float hang = clamp(-lp.y / 18.0, 0.0, 1.25);
                        float wave = sin(uTime * 3.1 - lp.y * 0.28 + phase) * 0.95
                                   + sin(uTime * 5.2 - lp.y * 0.55 + lp.x * 0.45 + phase * 1.4) * 0.35;
                        lp.z += wave * hang * hang;
                        lp.x += cos(uTime * 2.1 - lp.y * 0.22 + phase) * 0.28 * hang;
                    } else if (iFx.z < -0.5 && lp.x > 0.04) {
                        float phase = -iFx.z - 1.0;
                        float fly = clamp(lp.x * 0.95, 0.0, 1.25);
                        float wave = sin(uTime * 6.4 - lp.x * 5.0 + phase) * 0.095
                                   + sin(uTime * 10.2 - lp.x * 8.4 + lp.y * 2.2 + phase * 1.3) * 0.032;
                        lp.z += wave * fly;
                        lp.y += cos(uTime * 4.8 - lp.x * 4.2 + phase) * 0.025 * fly;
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
        val uLinearHdrLoc: Int
        val uPointLightCountLoc: Int
        val uPointLightPosRadLoc: Int
        val uPointLightColLoc: Int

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
                uniform float uLinearHdrOutput;
                uniform int uPointLightCount;
                uniform vec4 uPointLightPosRad[12];
                uniform vec4 uPointLightCol[12];

                out vec4 fragColor;

                $GLSL_COMMON_FUNCTIONS
                $GLSL_PBR_OBJECT_SHADE

                void main() {
                    vec3 fogLin = pow(max(uFogColor, vec3(0.01)), vec3(2.2));
                    float dist = length(uCamPos - vWorldPos);
                    vec3 V = normalize(uCamPos - vWorldPos);
                    vec3 L = normalize(uSunDir);

                    // Photorealistic deep coastal sapphire-emerald water with smooth 5-octave swells, caustics & lacy foam
                    if (vWorldPos.y <= uWaterLevel + 0.35) {
                        float depth = max(uWaterLevel + 0.35 - vWorldPos.y, 0.0);
                        vec2 wp = vWorldPos.xz;
                        float w1 = sin(wp.x * 0.16 + wp.y * 0.09 + uTime * 1.15);
                        float w2 = cos(wp.x * 0.11 - wp.y * 0.19 - uTime * 1.45);
                        float w3 = sin(wp.x * 0.34 - wp.y * 0.27 + uTime * 2.15) * 0.55;
                        float w4 = cos(wp.x * 0.48 + wp.y * 0.41 - uTime * 2.60) * 0.32;
                        float w5 = sin(wp.x * 0.92 + wp.y * 0.74 + uTime * 3.10) * 0.18;
                        float nx = (w1 * 0.056 + w2 * 0.044 + w3 * 0.028 + w4 * 0.018 + w5 * 0.012);
                        float nz = (w2 * 0.052 - w1 * 0.038 + w3 * 0.026 - w4 * 0.018 + w5 * 0.010);
                        // Crisp animated water micro-ripples layered over 5-octave swells for sharp mirror-like glints
                        float w6 = valueNoise(wp * 0.72 + vec2(uTime * 0.52, -uTime * 0.36)) - 0.5;
                        float w7 = valueNoise(wp * 1.48 - vec2(uTime * 0.44, uTime * 0.58)) - 0.5;
                        vec3 Nw = normalize(vec3(nx + w6 * 0.055 + w7 * 0.032, 1.0, nz - w6 * 0.042 + w7 * 0.028));

                        float NdotV = clamp(dot(Nw, V), 0.001, 0.999);
                        float fresnel = 0.02 + 0.68 * pow(clamp(1.0 - NdotV, 0.0001, 1.0), 4.0);

                        vec3 shallowCol = pow(vec3(0.14, 0.36, 0.36), vec3(2.2));
                        vec3 midCol     = pow(vec3(0.06, 0.19, 0.29), vec3(2.2));
                        vec3 deepCol    = pow(vec3(0.025, 0.08, 0.17), vec3(2.2));
                        vec3 waterBase  = mix(shallowCol, midCol, smoothstep(0.0, 1.32, depth));
                        waterBase       = mix(waterBase, deepCol, smoothstep(1.05, 4.2, depth));

                        vec2 refrWp = wp + Nw.xz * (clamp(depth, 0.0, 2.2) * 1.25);
                        float cA = abs(valueNoise(refrWp * 0.24 + vec2(uTime * 0.22, -uTime * 0.16)) * 2.0 - 1.0);
                        float cB = abs(valueNoise(refrWp * 0.44 - vec2(uTime * 0.17, uTime * 0.22)) * 2.0 - 1.0);
                        float web = pow(clamp(1.0 - min(cA, cB), 0.0001, 1.0), 4.4);
                        float pebbleBed = mix(0.76, 1.12, valueNoise(refrWp * 1.22));
                        waterBase = mix(waterBase * pebbleBed, waterBase, smoothstep(0.05, 0.90, depth));
                        waterBase += vec3(0.10, 0.22, 0.20) * web * smoothstep(3.8, 0.06, depth);

                        float waveHeight = clamp((w1 + w2 * 0.8 + w3 * 0.6) * 0.28 + 0.35, 0.0, 1.0);
                        float sssWave = pow(max(dot(-V, L) * 0.65 + 0.35, 0.0001), 3.0) * waveHeight;
                        waterBase += vec3(0.04, 0.18, 0.16) * sssWave * 0.32 * smoothstep(0.0, 1.6, depth);

                        vec3 R = reflect(-V, Nw);
                        float reflCloud = smoothstep(0.42, 0.72, fbm2((wp * 0.008) + R.xz * 0.9 + vec2(uTime * 0.015, 0.0)));
                        vec3 skyReflect = mix(fogLin * 0.85, uAmbientSky * 1.15, clamp(R.y * 0.82 + 0.18, 0.0, 1.0));
                        skyReflect += uSunColor * pow(max(dot(R, L), 0.0001), 8.0) * 0.12;
                        skyReflect = mix(skyReflect, vec3(0.86, 0.84, 0.80), reflCloud * 0.18 * smoothstep(0.04, 0.44, R.y));
                        vec3 waterCol = mix(waterBase, skyReflect, clamp(fresnel * 0.62, 0.0, 0.62));

                        vec3 H = normalize(V + L);
                        float glintTight = pow(max(dot(Nw, H), 0.0001), 340.0) * 1.45;
                        float glintBroad = pow(max(dot(Nw, H), 0.0001), 46.0) * 0.20;
                        float glintStreak = smoothstep(0.70, 0.96, valueNoise(wp * vec2(0.45, 1.35) + vec2(uTime * 0.35, -uTime * 0.22)))
                                          * pow(max(dot(Nw, H), 0.0001), 64.0) * 0.32;
                        float crestMask = smoothstep(0.70, 0.94, waveHeight) * smoothstep(0.48, 0.84, valueNoise(wp * 0.19 + vec2(uTime * 0.30, -uTime * 0.18)));
                        float whitecap = crestMask * smoothstep(0.55, 2.4, depth) * 0.26;

                        float fNoise = valueNoise(wp * 0.28 + vec2(uTime * 0.26, uTime * 0.12)) * 0.50
                                     + valueNoise(wp * 0.86 - vec2(uTime * 0.24, uTime * 0.26)) * 0.34
                                     + abs(valueNoise(wp * 1.65 + vec2(-uTime * 0.18, uTime * 0.22)) * 2.0 - 1.0) * 0.16;
                        float surge = 0.28 * sin(uTime * 1.85 - depth * 7.2);
                        float outerWash = smoothstep(1.36, 0.08, depth) * smoothstep(0.36, 0.72, fNoise + surge * 0.85) * 0.38;
                        float foamEdge = smoothstep(0.94, 0.04, depth) * smoothstep(0.24, 0.64, fNoise + surge);
                        float innerFoam = smoothstep(0.30, 0.02, depth) * 0.68;
                        float surfSparkle = smoothstep(0.74, 0.96, valueNoise(wp * 1.4 + vec2(uTime * 0.65, -uTime * 0.48)))
                                          * smoothstep(1.10, 0.05, depth) * 0.18;
                        vec3 litWater = waterCol + uSunColor * (glintTight + glintBroad + glintStreak + surfSparkle * 0.45)
                                      + vec3(0.84, 0.86, 0.88) * max(max(max(foamEdge * 0.64, innerFoam), outerWash), whitecap);
                        if (uPointLightCount > 0) {
                            litWater += evalDynamicPointLights(vWorldPos, Nw, V, waterBase, 0.08, 0.24, uPointLightCount, uPointLightPosRad, uPointLightCol);
                        }

                        float fog = clamp(1.0 - exp(-pow(max(dist * uFogDensity, 0.0001), 1.24)), 0.0, 0.76);
                        vec3 wRayleigh = mix(fogLin, uAmbientSky * 1.02 + fogLin * 0.42, 0.24);
                        vec3 wHaze = mix(wRayleigh, uSunColor * 0.28, pow(max(dot(-V, L), 0.0001), 5.0) * 0.18);
                        litWater = mix(litWater, wHaze, fog);
                        fragColor = vec4(uLinearHdrOutput > 0.5 ? max(litWater, vec3(0.0)) : gradeMedievalFilm(litWater), 1.0);
                        return;
                    }

                    // Silky smooth photorealistic terrain normals with TRUE TRIPLANAR cliff rock projection
                    vec3 N = normalize(vNorm);
                    float steep = smoothstep(0.10, 0.40, 1.0 - clamp(N.y, 0.0, 1.0));

                    float wGrass = vSplat.x;
                    float wSoil = vSplat.y;
                    float wRock = vSplat.z + steep * 1.55;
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
                    wGrass *= (1.0 - steep * 0.90) * (1.0 - scarMud * 0.70);
                    wSoil *= (1.0 - steep * 0.50);

                    float sumW = max(wGrass + wSoil + wRock + wSnow, 0.001);
                    wGrass /= sumW; wSoil /= sumW; wRock /= sumW; wSnow /= sumW;

                    // Domain-warped triple-scale photographic PBR sampling: zero visible grid tiling at any altitude!
                    vec2 uvWarp  = (vec2(valueNoise(vWorldPos.xz * 0.017), valueNoise(vWorldPos.xz * 0.017 + vec2(5.2, 1.3))) - 0.5) * 0.42;
                    vec2 uvNear  = vWorldPos.xz * uUvScale + uvWarp;
                    // Subtle view-ray height parallax on nearby terrain earth & rock ledges for extra tactile ground depth
                    if (dist < 175.0 && (wSoil > 0.25 || wRock > 0.25)) {
                        float pFade = (1.0 - smoothstep(70.0, 175.0, dist)) * 0.011;
                        float pLayer = (wRock > wSoil) ? 5.0 : 1.0;
                        float hGround = 1.0 - dot(texture(uTexArray, vec3(uvNear, pLayer)).rgb, vec3(0.30, 0.59, 0.11));
                        uvNear -= clamp(V.xz / max(V.y, 0.42), vec2(-1.4), vec2(1.4)) * (hGround * pFade);
                    }
                    vec2 uvMid   = mat2(0.80, -0.60, 0.60, 0.80) * (vWorldPos.xz * uUvScale * 0.34) + vec2(5.1, -3.4);
                    vec2 uvMicro = mat2(0.60, 0.80, -0.80, 0.60) * (vWorldPos.xz * uUvScale * 2.75) + vec2(1.7, -2.9);
                    float farFade = smoothstep(180.0, 820.0, dist);
                    float microFade = 1.0 - smoothstep(45.0, 235.0, dist);
                    float midMix = 0.30 + farFade * 0.40;
                    float nFade = (1.0 - smoothstep(420.0, 1500.0, dist)) * 0.52;
                    bool sampleN = nFade > 0.02;

                    vec3 tGrass = vec3(0.34, 0.46, 0.20);
                    vec3 tSoil  = vec3(0.48, 0.37, 0.24);
                    vec3 tRock  = vec3(0.44, 0.43, 0.41);
                    vec3 tSnow  = vec3(0.90, 0.92, 0.95);
                    vec2 nBlend = vec2(0.0);
                    if (wGrass > 0.02) {
                        vec3 g0 = texture(uTexArray, vec3(uvNear, 0.0)).rgb;
                        tGrass = mix(g0, texture(uTexArray, vec3(uvMid, 0.0)).rgb, midMix);
                        if (microFade > 0.02) {
                            vec3 gm = texture(uTexArray, vec3(uvMicro, 0.0)).rgb;
                            tGrass *= mix(vec3(1.0), gm * 1.20, microFade * 0.40);
                        }
                        if (sampleN) {
                            nBlend += (texture(uPbrArray, vec3(uvNear, 0.0)).ba * 2.0 - 1.0) * (wGrass * 0.65);
                            if (microFade > 0.02) {
                                nBlend += (texture(uPbrArray, vec3(uvMicro, 0.0)).ba * 2.0 - 1.0) * (wGrass * microFade * 0.28);
                            }
                        }
                    }
                    if (wSoil > 0.02) {
                        vec3 s0 = texture(uTexArray, vec3(uvNear, 1.0)).rgb;
                        tSoil = mix(s0, texture(uTexArray, vec3(uvMid, 1.0)).rgb, midMix);
                        if (microFade > 0.02) {
                            vec3 sm = texture(uTexArray, vec3(uvMicro, 1.0)).rgb;
                            tSoil *= mix(vec3(1.0), sm * 1.10, microFade * 0.26);
                        }
                        if (sampleN) nBlend += (texture(uPbrArray, vec3(uvNear, 1.0)).ba * 2.0 - 1.0) * (wSoil * 0.82);
                    }
                    if (wRock > 0.02) {
                        vec3 triW = pow(max(abs(N), vec3(0.001)), vec3(3.0));
                        triW /= max(triW.x + triW.y + triW.z, 0.001);
                        float triScale = 0.055;
                        vec3 rY = mix(texture(uTexArray, vec3(uvNear * 0.85, 5.0)).rgb, texture(uTexArray, vec3(uvMid, 5.0)).rgb, midMix);
                        if (steep > 0.04) {
                            vec3 rX = texture(uTexArray, vec3(vWorldPos.zy * triScale, 5.0)).rgb;
                            vec3 rZ = texture(uTexArray, vec3(vWorldPos.xy * triScale, 5.0)).rgb;
                            tRock = rX * triW.x + rY * triW.y + rZ * triW.z;
                        } else {
                            tRock = rY;
                        }
                        if (sampleN) {
                            vec2 rn = (texture(uPbrArray, vec3(uvNear * 0.85, 5.0)).ba * 2.0 - 1.0) * triW.y;
                            if (steep > 0.04) {
                                rn += (texture(uPbrArray, vec3(vWorldPos.zy * triScale, 5.0)).ba * 2.0 - 1.0) * triW.x;
                                rn += (texture(uPbrArray, vec3(vWorldPos.xy * triScale, 5.0)).ba * 2.0 - 1.0) * triW.z;
                            }
                            nBlend += rn * (wRock * 1.05);
                        }
                    }
                    if (wSnow > 0.02) {
                        vec3 sn0 = texture(uTexArray, vec3(uvNear * 0.55, 6.0)).rgb;
                        vec3 sn1 = texture(uTexArray, vec3(uvMid * 0.72, 6.0)).rgb;
                        tSnow = mix(sn0, sn1, midMix * 0.82);
                        if (microFade > 0.02) {
                            vec3 snm = texture(uTexArray, vec3(uvMicro * 0.8, 6.0)).rgb;
                            tSnow *= mix(vec3(1.0), snm * 1.04, microFade * 0.16);
                        }
                        if (sampleN) {
                            nBlend += (texture(uPbrArray, vec3(uvNear, 6.0)).ba * 2.0 - 1.0) * (wSnow * 0.52);
                            if (microFade > 0.02) {
                                nBlend += (texture(uPbrArray, vec3(uvMicro * 0.8, 6.0)).ba * 2.0 - 1.0) * (wSnow * microFade * 0.18);
                            }
                        }
                    }
                    N = normalize(N + vec3(nBlend.x * nFade, 0.0, nBlend.y * nFade));

                    float macro = fbm2(vWorldPos.xz * 0.014);
                    float microMottle = fbm2(vWorldPos.xz * 0.048 + vec2(3.7, -2.1));
                    float dryPatch = smoothstep(0.36, 0.74, macro * 0.80 + 0.20 * sin(vWorldPos.x * 0.019 + vWorldPos.z * 0.013));
                    float windWave = sin(vWorldPos.x * 0.042 + vWorldPos.z * 0.028 - uTime * 1.35 + macro * 4.0) * 0.5 + 0.5;
                    float cloudDapple = 1.0;

                    float vLum = dot(vColor, vec3(0.299, 0.587, 0.114));
                    vec3 biomeHue = mix(vec3(1.0), vColor / max(vLum, 0.30), 0.24);
                    // Tone down photographic meadow grass to natural muted olive, dry straw, and earth
                    float gRawLum = dot(tGrass, vec3(0.299, 0.587, 0.114));
                    vec3 mutedGrass = mix(vec3(gRawLum), tGrass, 0.48) * vec3(1.06, 0.96, 0.78);
                    vec3 lushGrass = mutedGrass * mix(vec3(0.92, 0.91, 0.84), vec3(1.04, 1.00, 0.88), microMottle);
                    lushGrass *= (0.97 + windWave * 0.04);
                    float flowerFade = 1.0 - smoothstep(110.0, 320.0, dist);
                    float meadowFleck = smoothstep(0.88, 0.98, valueNoise(vWorldPos.xz * 0.42)) * flowerFade;
                    float daisyFleck = smoothstep(0.92, 0.99, valueNoise(vWorldPos.xz * 0.64 + vec2(7.3, -4.1))) * (1.0 - smoothstep(95.0, 260.0, dist));
                    lushGrass = mix(lushGrass, vec3(0.76, 0.72, 0.54), meadowFleck * 0.08);
                    lushGrass = mix(lushGrass, vec3(0.82, 0.80, 0.75), daisyFleck * 0.06);
                    vec3 dryStrawGrass = mix(vec3(gRawLum), tGrass, 0.36) * vec3(1.12, 1.00, 0.74);
                    vec3 grassCol = mix(lushGrass, dryStrawGrass, 0.28 + dryPatch * 0.46) * mix(vec3(1.0), biomeHue, 0.28);
                    vec3 soilCol  = tSoil * mix(0.86, 1.06, macro * 0.64 + microMottle * 0.36) * mix(vec3(1.0), biomeHue, 0.18);
                    soilCol *= mix(0.92, 1.06, smoothstep(0.20, 0.82, valueNoise(vWorldPos.xz * 0.32)));
                    float rutVar = sin(vWorldPos.z * 0.55 + macro * 2.4) * 0.5 + 0.5;
                    soilCol *= mix(0.97, 1.03, rutVar);
                    float strataBand = 0.86 + 0.16 * sin(vWorldPos.y * 0.96 + macro * 3.4);
                    float cragDetail = mix(0.92, 1.06, valueNoise(vWorldPos.xz * 0.38 + vec2(vWorldPos.y * 0.45, -vWorldPos.y * 0.35)));
                    float cliffCrevice = 1.0;
                    vec3 rockCol  = tRock * 0.96 * strataBand * cragDetail * cliffCrevice;
                    float rockMoss = smoothstep(0.66, 0.90, N.y) * smoothstep(0.48, 0.82, microMottle) * (1.0 - vSplat.w);
                    rockCol = mix(rockCol, vec3(0.36, 0.37, 0.28), rockMoss * 0.18);
                    float isDesert = smoothstep(0.10, 0.26, vColor.r - vColor.b);
                    vec3 snowTint = mix(vec3(0.92, 0.78, 0.52), vec3(0.95, 0.98, 1.00), 1.0 - isDesert);
                    vec3 snowCol  = snowTint * mix(vec3(0.86), tSnow * 1.08, 0.52);
                    // Delicate wind ripples on desert sands
                    if (isDesert > 0.2 && wSnow > 0.1) {
                        float duneRip = sin(vWorldPos.x * 0.38 + vWorldPos.z * 0.24 + macro * 5.0) * 0.5 + 0.5;
                        snowCol *= (0.93 + duneRip * 0.12);
                    }

                    // Height-based splat blending for crisp grass-to-soil, rock-to-mud & snow-hollow transitions (zero mushy seams!)
                    float hGrass = dot(tGrass, vec3(0.30, 0.59, 0.11));
                    float hSoil  = dot(tSoil,  vec3(0.30, 0.59, 0.11));
                    float hRock  = dot(tRock,  vec3(0.30, 0.59, 0.11));
                    float hSnow  = dot(tSnow,  vec3(0.30, 0.59, 0.11));
                    float bG = (wGrass > 0.001) ? (wGrass + hGrass * 0.42) : -1.0;
                    float bS = (wSoil  > 0.001) ? (wSoil  + hSoil  * 0.36) : -1.0;
                    float bR = (wRock  > 0.001) ? (wRock  + hRock  * 0.48) : -1.0;
                    float bN = (wSnow  > 0.001) ? (wSnow  + hSnow  * 0.34) : -1.0;
                    float bMax = max(max(bG, bS), max(bR, bN)) - 0.18;
                    float hwG = max(bG - bMax, 0.0);
                    float hwS = max(bS - bMax, 0.0);
                    float hwR = max(bR - bMax, 0.0);
                    float hwN = max(bN - bMax, 0.0);
                    float hwSum = max(hwG + hwS + hwR + hwN, 0.001);
                    hwG /= hwSum; hwS /= hwSum; hwR /= hwSum; hwN /= hwSum;

                    vec3 baseSrgb = grassCol * hwG + soilCol * hwS + rockCol * hwR + snowCol * hwN;
                    baseSrgb = mix(baseSrgb, vec3(0.24, 0.18, 0.12), scarMud * 0.58);
                    baseSrgb = mix(baseSrgb, vec3(0.44, 0.08, 0.07), scarBlood * 0.52);

                    // Subtle damp shoreline band without strong green tint or dark shadow ring
                    float shoreWet = (1.0 - smoothstep(uWaterLevel + 0.35, uWaterLevel + 2.05, vWorldPos.y)) * smoothstep(0.72, 0.96, N.y);
                    float shoreMoss = (1.0 - smoothstep(uWaterLevel + 0.85, uWaterLevel + 3.2, vWorldPos.y)) * smoothstep(0.45, 0.82, microMottle) * wGrass;
                    baseSrgb = mix(baseSrgb, baseSrgb * vec3(0.86, 0.90, 0.78), shoreMoss * 0.20);
                    // Rain wetness darkens earth/stone & rain puddles flatten into glossy sky-reflecting pools
                    float wetMask = clamp(max(max(uRainWetness * (0.68 + 0.32 * macro), puddleMask), shoreWet * 0.88), 0.0, 0.95);
                    baseSrgb *= (1.0 - wetMask * 0.31 - puddleMask * 0.21);
                    float terrainRough = mix(0.84, 0.18, wetMask * (0.55 + wSoil * 0.45));
                    terrainRough = mix(terrainRough, 0.04, puddleMask);
                    vec3 tdNdx = dFdx(N);
                    vec3 tdNdy = dFdy(N);
                    float tVar = min(0.45 * (dot(tdNdx, tdNdx) + dot(tdNdy, tdNdy)), 0.14);
                    terrainRough = clamp(sqrt(max(terrainRough * terrainRough + tVar, 0.0001)), 0.05, 0.96);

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
                    float shadow = 1.0;

                    float microReliefShadow = 1.0;
                    vec3 direct = pbrDirect(N, V, L, albedo, 0.0, terrainRough, uSunColor);
                    float NdotV = clamp(dot(N, V), 0.001, 0.999);
                    if (wGrass > 0.15) {
                        float meadowSheen = pow(clamp(1.0 - NdotV, 0.0001, 1.0), 3.2) * wGrass * smoothstep(-0.1, 0.6, ndotl);
                        float windWave = sin(vWorldPos.x * 0.055 + vWorldPos.z * 0.032 - uTime * 1.45 + macro * 3.8) * 0.5 + 0.5;
                        float gustHighlight = smoothstep(0.42, 0.95, windWave) * wGrass * max(ndotl, 0.0);
                        direct += uSunColor * vec3(0.16, 0.15, 0.10) * (meadowSheen * 0.08 + gustHighlight * 0.04);
                    }
                    if (wSnow > 0.25 && dist < 260.0) {
                        float spark = smoothstep(0.955, 0.996, hash21(floor(vWorldPos.xz * 2.6)));
                        direct += uSunColor * spark * wSnow * max(ndotl, 0.0) * 0.16;
                    } else if (wSoil > 0.35 && dist < 170.0) {
                        float quartz = smoothstep(0.965, 0.997, hash21(floor(vWorldPos.xz * 3.4)));
                        direct += uSunColor * quartz * wSoil * max(ndotl, 0.0) * 0.08;
                    }
                    float alpenglow = smoothstep(14.0, 56.0, vWorldPos.y) * smoothstep(-0.08, 0.55, ndotl) * (hwR * 0.55 + hwN * 0.85);
                    direct += uSunColor * vec3(1.04, 0.84, 0.64) * alpenglow * 0.05;

                    float ridgeLift = mix(0.96, 1.04, smoothstep(-1.5, 16.0, vWorldPos.y));
                    float hemi = N.y * 0.5 + 0.5;
                    vec3 ambient = albedo * mix(uAmbientGround * 1.04, uAmbientSky * 1.02, hemi) * ridgeLift;

                    if (wetMask > 0.02 || puddleMask > 0.02) {
                        vec3 R = reflect(-V, N);
                        float wetFres = pow(clamp(1.0 - NdotV, 0.0001, 1.0), mix(3.4, 2.4, puddleMask));
                        vec3 skyRefl = mix(uAmbientGround, uAmbientSky * 1.15, clamp(R.y * 0.5 + 0.5, 0.0, 1.0));
                        if (puddleMask > 0.08) {
                            float pCloud = smoothstep(0.42, 0.72, fbm2((vWorldPos.xz * 0.008) + R.xz * 0.9 + vec2(uTime * 0.015, 0.0)));
                            skyRefl = mix(skyRefl, vec3(0.86, 0.84, 0.80), pCloud * 0.22 * smoothstep(0.05, 0.45, R.y));
                        }
                        ambient += skyRefl * wetFres * (wetMask * 0.14 + puddleMask * 0.34);
                        if (puddleMask > 0.02) {
                            float pSpec = pow(max(dot(R, L), 0.0001), 124.0);
                            direct += uSunColor * pSpec * puddleMask * 0.24 * shadow;
                        }
                    }

                    vec3 hdr = direct + ambient;
                    if (uPointLightCount > 0) {
                        hdr += evalDynamicPointLights(vWorldPos, N, V, albedo, 0.0, terrainRough, uPointLightCount, uPointLightPosRad, uPointLightCol);
                    }
                    float heightFog = exp(-max(vWorldPos.y, 0.0) * 0.030) * 0.38 + 0.62;
                    float fog = clamp(1.0 - exp(-pow(max(dist * uFogDensity * heightFog, 0.0001), 1.24)), 0.0, 0.82);
                    float tMistNoise = fbm2(vWorldPos.xz * 0.0042 + vec2(uTime * 0.008, -uTime * 0.005));
                    float valleyMist = smoothstep(180.0, 740.0, dist) * exp(-max(vWorldPos.y, 0.0) * 0.09) * smoothstep(0.32, 0.78, tMistNoise) * 0.12;
                    fog = clamp(fog + valleyMist, 0.0, 0.82);
                    vec3 rayleighHaze = mix(fogLin, uAmbientSky * 1.02 + fogLin * 0.42, 0.25);
                    vec3 horizonTint = mix(rayleighHaze, uSunColor * 0.30, pow(max(dot(-V, L), 0.0001), 5.0) * 0.18);
                    hdr = mix(hdr, horizonTint, fog);

                    fragColor = vec4(uLinearHdrOutput > 0.5 ? max(hdr, vec3(0.0)) : gradeMedievalFilm(hdr), 1.0);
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
            uLinearHdrLoc = GLES30.glGetUniformLocation(programId, "uLinearHdrOutput")
            uPointLightCountLoc = GLES30.glGetUniformLocation(programId, "uPointLightCount")
            uPointLightPosRadLoc = GLES30.glGetUniformLocation(programId, "uPointLightPosRad")
            uPointLightColLoc = GLES30.glGetUniformLocation(programId, "uPointLightCol")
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
        val uRainWetnessLoc: Int
        val uLinearHdrLoc: Int
        val uPointLightCountLoc: Int
        val uPointLightPosRadLoc: Int
        val uPointLightColLoc: Int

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
                        float gust = 0.70 + 0.30 * sin(uTime * 0.78 + iFx.z * 0.25 + iM3.x * 0.025 + iM3.z * 0.018);
                        float tipW = clamp(lp.y * 0.16, 0.0, 0.26);
                        float sx = sin(uTime * 2.25 + iFx.z + lp.x * 1.4) * gust * tipW;
                        float sz = cos(uTime * 1.75 + iFx.z * 1.3 + lp.z * 1.1) * gust * tipW * 0.62;
                        lp.x += sx;
                        lp.z += sz;
                        lp.y -= (abs(sx) + abs(sz)) * 0.14;
                    } else if (abs(aMatLayer - 10.0) < 0.5 || abs(aMatLayer - 14.0) < 0.5) {
                        float gust = 0.72 + 0.28 * sin(uTime * 0.68 + iFx.z * 0.2 + iM3.x * 0.016);
                        float swayW = clamp((lp.y - 1.5) * 0.036, 0.0, 0.20);
                        lp.x += sin(uTime * 1.35 + iFx.z) * gust * swayW;
                        lp.z += cos(uTime * 1.08 + iFx.z * 1.27) * gust * swayW * 0.58;
                    } else if (iFx.z < -10.0 && lp.y < -0.25) {
                        // Hanging siege banner cloth billow (crossbar & crest at y >= 0 remain anchored)
                        float phase = -iFx.z - 12.0;
                        float hang = clamp(-lp.y / 18.0, 0.0, 1.25);
                        float wave = sin(uTime * 3.1 - lp.y * 0.28 + phase) * 0.95
                                   + sin(uTime * 5.2 - lp.y * 0.55 + lp.x * 0.45 + phase * 1.4) * 0.35;
                        lp.z += wave * hang * hang;
                        lp.x += cos(uTime * 2.1 - lp.y * 0.22 + phase) * 0.28 * hang;
                    } else if (iFx.z < -0.5 && lp.x > 0.04) {
                        // Horizontal royal pennant traveling cloth ripple (pole at x <= 0 remains rigid)
                        float phase = -iFx.z - 1.0;
                        float fly = clamp(lp.x * 0.95, 0.0, 1.25);
                        float wave = sin(uTime * 6.4 - lp.x * 5.0 + phase) * 0.095
                                   + sin(uTime * 10.2 - lp.x * 8.4 + lp.y * 2.2 + phase * 1.3) * 0.032;
                        lp.z += wave * fly;
                        lp.y += cos(uTime * 4.8 - lp.x * 4.2 + phase) * 0.025 * fly;
                    } else if (abs(aMatLayer - 13.0) < 0.5) {
                        if (iFx.y < -3.5) {
                            // Flat horizontal SDF ground ring (AoE2:DE selection/team/hero/waypoint ring)
                            lp = vec3((aUv.x - 0.5) * 2.0, 0.0, (aUv.y - 0.5) * 2.0);
                        } else if (iFx.y < -2.5) {
                            // Tapered glowing arrow air-streak / slash ribbon along local +X
                            lp = vec3((aUv.x - 1.0) * 1.0, (aUv.y - 0.5) * 0.26, 0.0);
                        } else if (iFx.y < -1.5) {
                            lp = vec3((aUv.x - 0.5) * 0.07, (aUv.y - 0.5) * 2.1, 0.0);
                        } else if (iFx.y < -0.5) {
                            lp = vec3((aUv.x - 0.5) * 2.0, 0.0, (aUv.y - 0.5) * 2.0);
                        } else if (iFx.y > 0.5 && iFx.z > 4.5) {
                            // Keep procedural flame tongues & rising sparks tightly anchored over braziers/fires
                            lp.x += sin(uTime * 3.8 + iFx.z) * 0.04;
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
                uniform float uTime;
                uniform sampler2DArray uTexArray;
                uniform sampler2DArray uPbrArray;
                uniform sampler2D uShadowMap;
                uniform float uLinearHdrOutput;
                uniform int uPointLightCount;
                uniform vec4 uPointLightPosRad[12];
                uniform vec4 uPointLightCol[12];
                uniform float uRainWetness;

                out vec4 fragColor;

                $GLSL_COMMON_FUNCTIONS
                $GLSL_PBR_OBJECT_SHADE

                void main() {
                    float layerIdx = floor(vMatLayer + 0.5);
                    vec4 texSample = texture(uTexArray, vec3(vUv, layerIdx));
                    vec3 fogLin = pow(max(uFogColor, vec3(0.01)), vec3(2.2));
                    float dist = length(uCamPos - vWorldPos);

                    if (abs(layerIdx - 13.0) < 0.5) {
                        if (vFx.y < -3.5) {
                            vec2 p = vUv * 2.0 - 1.0;
                            float r = length(p);
                            if (vFx.z > 3.5) {
                                // Procedural charred soot scorch decal with glowing pulsing ember cracks (breached gates / oil fire)
                                float n = valueNoise(p * 4.2 + vWorldPos.xz * 0.04);
                                float n2 = valueNoise(p * 9.5 - vWorldPos.xz * 0.07);
                                float edge = 1.0 - smoothstep(0.32, 0.96, r + (n - 0.5) * 0.28);
                                float crackMask = smoothstep(0.54, 0.84, n2) * (1.0 - smoothstep(0.18, 0.78, r));
                                float pulse = 0.72 + 0.28 * sin(uTime * 3.8 + n * 11.0);
                                float sootA = edge * clamp(vFx.w, 0.0, 0.92);
                                if (sootA < 0.02) discard;
                                vec3 sootCol = vec3(0.07, 0.055, 0.045);
                                vec3 coalCol = mix(vec3(0.95, 0.24, 0.04), vec3(1.0, 0.72, 0.20), n) * (1.15 * pulse);
                                vec3 outCol = mix(sootCol, coalCol, crackMask * 0.82);
                                fragColor = vec4(outCol, sootA);
                                return;
                            }
                            if (vFx.z > 2.5) {
                                // Soft flickering radial firelight ground glow pool illuminating sand, stone & grass beneath torches/fires
                                float flicker = 0.90 + 0.10 * sin(uTime * 8.2 + vWorldPos.x * 0.21 + vWorldPos.z * 0.17);
                                float glow = exp(-r * r * 4.2) * (1.0 - smoothstep(0.68, 1.0, r));
                                float glowA = glow * flicker * clamp(vFx.w, 0.0, 0.72);
                                if (glowA < 0.015) discard;
                                vec3 warmPool = mix(vTint.rgb, vec3(1.0, 0.88, 0.48), exp(-r * r * 9.0) * 0.55);
                                fragColor = vec4(warmPool, glowA);
                                return;
                            }
                            // Crisp anti-aliased SDF ground ring: vFx.z = 0 (team), 1 (hero double-ring), 2 (waypoint/rally)
                            float aa = max(fwidth(r), 0.028);
                            float ring = 0.0;
                            float fill = 0.0;
                            if (vFx.z > 1.5) {
                                float outer = 1.0 - smoothstep(0.055, 0.055 + aa, abs(r - 0.82));
                                float inner = 1.0 - smoothstep(0.045, 0.045 + aa, abs(r - 0.42));
                                ring = max(outer, inner * 0.85);
                                fill = (1.0 - smoothstep(0.0, 0.84, r)) * 0.12;
                            } else if (vFx.z > 0.5) {
                                float outer = 1.0 - smoothstep(0.075, 0.075 + aa, abs(r - 0.88));
                                float inner = 1.0 - smoothstep(0.05, 0.05 + aa, abs(r - 0.66));
                                ring = max(outer, inner * 0.78);
                                fill = (1.0 - smoothstep(0.0, 0.88, r)) * 0.16;
                            } else {
                                ring = 1.0 - smoothstep(0.085, 0.085 + aa, abs(r - 0.82));
                                fill = (1.0 - smoothstep(0.0, 0.82, r)) * 0.08;
                            }
                            float alpha = clamp((ring + fill) * clamp(vFx.w, 0.0, 1.0), 0.0, 0.96);
                            if (alpha < 0.02) discard;
                            vec3 ringCol = mix(vTint.rgb, vec3(1.0, 0.98, 0.92), ring * 0.24);
                            fragColor = vec4(ringCol, alpha);
                            return;
                        }
                        if (vFx.y < -2.5) {
                            // Tapered luminous arrow trail & weapon swing arc streak
                            float tailFade = smoothstep(0.0, 0.96, vUv.x);
                            float core = pow(clamp(1.0 - abs(vUv.y * 2.0 - 1.0), 0.0, 1.0), 1.35);
                            float streakA = tailFade * core * clamp(vFx.w, 0.0, 0.96);
                            if (streakA < 0.02) discard;
                            vec3 tCol = mix(vTint.rgb, vec3(1.0, 0.98, 0.90), 0.42 + core * 0.35);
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
                            discard;
                        }
                        if (vFx.y > 0.5 && vFx.z > 4.5) {
                            float fog = clamp(1.0 - exp(-pow(max(dist * uFogDensity, 0.0001), 1.24)), 0.0, 0.65);
                            if (vFx.z < 5.5) {
                                // Procedural flickering teardrop flame tongue with white-gold core -> amber -> scarlet tip
                                float y = clamp(vUv.y, 0.0, 1.0);
                                float x = vUv.x * 2.0 - 1.0;
                                float turb = valueNoise(vec2(x * 2.6 + vFx.w * 2.1, y * 4.2 - uTime * 5.6 + vFx.z * 0.7)) - 0.5;
                                float sway = sin(uTime * 7.8 + y * 5.4 + vFx.w * 6.0) * 0.18 * y;
                                float width = max(0.06, sin(pow(max(y, 0.0001), 0.62) * 3.14159) * 0.72 * (1.0 - y * 0.42));
                                float dx = abs(x - sway + turb * 0.42 * y) / width;
                                float mask = (1.0 - smoothstep(0.28, 1.0, dx)) * smoothstep(0.0, 0.16, y) * (1.0 - smoothstep(0.70, 1.0, y));
                                float flameA = clamp(mask * 1.18, 0.0, 0.96);
                                if (flameA < 0.03) discard;
                                float heat = clamp((1.0 - dx * 0.72) * (1.0 - y * 0.76), 0.0, 1.0);
                                vec3 scarlet = vec3(0.88, 0.14, 0.03);
                                vec3 amber = vec3(1.0, 0.52, 0.09);
                                vec3 hotCore = vec3(1.0, 0.95, 0.68);
                                vec3 fCol = mix(scarlet, amber, smoothstep(0.14, 0.58, heat));
                                fCol = mix(fCol, hotCore, smoothstep(0.56, 0.92, heat));
                                if (uLinearHdrOutput > 0.5) fCol *= mix(1.4, 2.9, heat);
                                fCol = mix(fCol, fogLin, fog * 0.35);
                                fragColor = vec4(fCol, flameA);
                                return;
                            } else {
                                // Incandescent radial pinpoint spark / rising ember with soft golden bloom halo
                                vec2 p = vUv * 2.0 - 1.0;
                                float r = length(p);
                                float core = exp(-r * r * 14.0);
                                float halo = exp(-r * r * 3.8) * 0.58;
                                float alpha = clamp((core + halo) * (1.0 - clamp(vFx.w, 0.0, 0.85)), 0.0, 0.98);
                                if (alpha < 0.025) discard;
                                vec3 eCol = mix(vTint.rgb, vec3(1.0, 0.96, 0.78), clamp(core * 1.1, 0.0, 1.0));
                                if (uLinearHdrOutput > 0.5) eCol *= (1.9 + core * 1.8);
                                eCol = mix(eCol, fogLin, fog * 0.25);
                                fragColor = vec4(eCol, alpha);
                                return;
                            }
                        }
                        float alpha = texSample.a * clamp(1.0 - vFx.w * 0.65, 0.18, 0.84);
                        if (alpha < 0.02) discard;
                        vec3 tintLin = pow(max(vTint.rgb, vec3(0.01)), vec3(2.2));
                        vec3 smokeBase = mix(pow(max(texSample.rgb, vec3(0.0001)), vec3(2.2)) * tintLin, fogLin, 0.22);
                        float fog = clamp(1.0 - exp(-pow(max(dist * uFogDensity, 0.0001), 1.24)), 0.0, 0.78);
                        vec3 col = mix(smokeBase * (0.70 + uAmbientSky * 0.62), fogLin, fog);
                        if (vFx.y > 0.05) {
                            col += tintLin * vFx.y * 3.4 * (1.0 - fog);
                        }
                        fragColor = vec4(uLinearHdrOutput > 0.5 ? max(col, vec3(0.0)) : gradeMedievalFilm(col), alpha);
                        return;
                    }

                    if (abs(layerIdx - 12.0) < 0.5 && texSample.a < 0.34) {
                        discard;
                    }

                    vec3 grassGradColor = (abs(layerIdx - 12.0) < 0.5)
                        ? vColor * mix(0.88, 1.04, clamp(vUv.y, 0.0, 1.0))
                        : vColor;
                    float flatAmt = 0.0;
                    vec2 pUv = (abs(layerIdx - 12.0) < 0.5 || abs(layerIdx - 10.0) < 0.5 || abs(layerIdx - 14.0) < 0.5)
                        ? vUv
                        : parallaxOffsetUv(vWorldPos, normalize(vNorm), normalize(uCamPos - vWorldPos), vUv, layerIdx, uTexArray, dist);
                    vec4 pTex = (distance(pUv, vUv) > 0.0001) ? texture(uTexArray, vec3(pUv, layerIdx)) : texSample;
                    vec4 pbrSample = texture(uPbrArray, vec3(pUv, layerIdx));
                    vec3 srgb = shadeObjectPbr(
                        vWorldPos, vNorm, pUv, grassGradColor, layerIdx, vTint, vFx, vLightPos,
                        uCamPos, uSunDir, uSunColor, uAmbientSky, uAmbientGround, uFogColor, uFogDensity,
                        uTexArray, uPbrArray, uShadowMap, pTex, pbrSample, flatAmt,
                        uPointLightCount, uPointLightPosRad, uPointLightCol, uLinearHdrOutput,
                        uTime, uRainWetness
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
            uRainWetnessLoc = GLES30.glGetUniformLocation(programId, "uRainWetness")
            uLinearHdrLoc = GLES30.glGetUniformLocation(programId, "uLinearHdrOutput")
            uPointLightCountLoc = GLES30.glGetUniformLocation(programId, "uPointLightCount")
            uPointLightPosRadLoc = GLES30.glGetUniformLocation(programId, "uPointLightPosRad")
            uPointLightColLoc = GLES30.glGetUniformLocation(programId, "uPointLightCol")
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
        val uTimeLoc: Int
        val uRainWetnessLoc: Int
        val uLinearHdrLoc: Int
        val uPointLightCountLoc: Int
        val uPointLightPosRadLoc: Int
        val uPointLightColLoc: Int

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
                uniform float uTime;
                uniform float uRainWetness;
                uniform float uLinearHdrOutput;
                uniform int uPointLightCount;
                uniform vec4 uPointLightPosRad[12];
                uniform vec4 uPointLightCol[12];

                out vec4 fragColor;

                $GLSL_COMMON_FUNCTIONS
                $GLSL_PBR_OBJECT_SHADE

                void main() {
                    float layerIdx = floor(vMatLayer + 0.5);
                    float distSk = length(uCamPos - vWorldPos);
                    vec2 pUvSk = parallaxOffsetUv(vWorldPos, normalize(vNorm), normalize(uCamPos - vWorldPos), vUv, layerIdx, uTexArray, distSk);
                    vec4 texSample = texture(uTexArray, vec3(pUvSk, layerIdx));
                    vec4 pbrSample = texture(uPbrArray, vec3(pUvSk, layerIdx));
                    vec3 srgb = shadeObjectPbr(
                        vWorldPos, vNorm, pUvSk, vColor, layerIdx, uTint, uFx, vLightPos,
                        uCamPos, uSunDir, uSunColor, uAmbientSky, uAmbientGround, uFogColor, uFogDensity,
                        uTexArray, uPbrArray, uShadowMap, texSample, pbrSample, 0.0,
                        uPointLightCount, uPointLightPosRad, uPointLightCol, uLinearHdrOutput,
                        uTime, uRainWetness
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
            uTimeLoc = GLES30.glGetUniformLocation(programId, "uTime")
            uRainWetnessLoc = GLES30.glGetUniformLocation(programId, "uRainWetness")
            uLinearHdrLoc = GLES30.glGetUniformLocation(programId, "uLinearHdrOutput")
            uPointLightCountLoc = GLES30.glGetUniformLocation(programId, "uPointLightCount")
            uPointLightPosRadLoc = GLES30.glGetUniformLocation(programId, "uPointLightPosRad")
            uPointLightColLoc = GLES30.glGetUniformLocation(programId, "uPointLightCol")
        }
    }
}
