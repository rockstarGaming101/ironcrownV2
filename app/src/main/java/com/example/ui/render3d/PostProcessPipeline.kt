package com.example.ui.render3d

import android.opengl.GLES30
import android.util.Log
import kotlin.math.max

/**
 * Full-frame linear HDR post-processing pipeline for OpenGL ES 3.0:
 *  - Offscreen RGBA16F linear HDR scene render target + sampleable 24-bit depth texture (with graceful RBO fallback).
 *  - Half-res depth-based Screen-Space Ambient Occlusion (SSAO) for grounded contact shadows under boots, hooves, walls & trees.
 *  - 4-level Dual-Kawase bloom mip pyramid so sun, sunlit steel glints, flames, embers & water sparkle genuinely bloom.
 *  - Final unified bilateral SSAO + local macro-clarity + ACES filmic tone map + warm/cool cinema color grading + CAS sharpening + subtle vignette.
 */
class PostProcessPipeline {

    companion object {
        private const val TAG = "PostProcessPipeline"
        private const val BLOOM_LEVELS = 4
        private const val GL_EXT_COLOR_BUFFER_FLOAT = "GL_EXT_color_buffer_float"
        private const val GL_EXT_COLOR_BUFFER_HALF_FLOAT = "GL_EXT_color_buffer_half_float"
    }

    private var quadVao = 0
    private var quadVbo = 0

    private var sceneFbo = 0
    private var sceneColorTex = 0
    private var sceneDepthTex = 0
    private var sceneDepthRbo = 0
    private var hasDepthTex = false

    private var ssaoFbo = 0
    private var ssaoTex = 0
    private var ssaoW = 0
    private var ssaoH = 0
    private var hasSsao = false

    private var aaFbo = 0
    private var aaTex = 0
    private var hasAa = false

    private val bloomFbos = IntArray(BLOOM_LEVELS)
    private val bloomTexs = IntArray(BLOOM_LEVELS)
    private val bloomWidths = IntArray(BLOOM_LEVELS)
    private val bloomHeights = IntArray(BLOOM_LEVELS)

    private var width = 0
    private var height = 0
    private var hdrFormatSupported = false
    private var ready = false

    // Programs & uniform locations
    private var brightDownProg = 0
    private var bdTexLoc = -1
    private var bdTexelLoc = -1
    private var bdThresholdLoc = -1
    private var bdKneeLoc = -1
    private var bdIsFirstLoc = -1

    private var upProg = 0
    private var upTexLoc = -1
    private var upTexelLoc = -1
    private var upWeightLoc = -1

    private var ssaoProg = 0
    private var ssDepthLoc = -1
    private var ssTexelLoc = -1
    private var ssNearLoc = -1
    private var ssFarLoc = -1
    private var ssRadiusLoc = -1

    private var compProg = 0
    private var cSceneLoc = -1
    private var cBloomLoc = -1
    private var cDepthLoc = -1
    private var cSsaoLoc = -1
    private var cTexelLoc = -1
    private var cBloomStrLoc = -1
    private var cSsaoStrLoc = -1
    private var cSharpenLoc = -1
    private var cClarityLoc = -1
    private var cExposureLoc = -1
    private var cNightLoc = -1
    private var cNearLoc = -1
    private var cFarLoc = -1
    private var cApplyDitherLoc = -1

    private var fxaaProg = 0
    private var fxTexLoc = -1
    private var fxTexelLoc = -1

    val isReady: Boolean get() = ready && sceneFbo != 0

    private var hdrSupportChecked = false

    fun stepInit(viewW: Int, viewH: Int): Boolean {
        val w = viewW.coerceAtLeast(1)
        val h = viewH.coerceAtLeast(1)
        if (ready && w == width && h == height) return true

        if (quadVao == 0) {
            if (!hdrSupportChecked) {
                hdrSupportChecked = true
                hdrFormatSupported = checkHdrRenderTargetSupport()
                if (!hdrFormatSupported) {
                    Log.w(TAG, "Half-float color buffer unsupported; falling back to direct SDR pass.")
                    return false
                }
            }
            if (!hdrFormatSupported) return false
            if (!initShadersAndQuad()) {
                release()
                hdrFormatSupported = false
                return false
            }
            return false
        }
        return allocateTargets(w, h)
    }

    fun init(viewW: Int, viewH: Int): Boolean {
        val w = viewW.coerceAtLeast(1)
        val h = viewH.coerceAtLeast(1)
        if (ready && w == width && h == height) return true

        if (quadVao == 0) {
            hdrSupportChecked = true
            hdrFormatSupported = checkHdrRenderTargetSupport()
            if (!hdrFormatSupported) {
                Log.w(TAG, "Half-float color buffer unsupported; falling back to direct SDR pass.")
                return false
            }
            if (!initShadersAndQuad()) {
                release()
                return false
            }
        }
        return allocateTargets(w, h)
    }

    private fun checkHdrRenderTargetSupport(): Boolean {
        return try {
            val exts = GLES30.glGetString(GLES30.GL_EXTENSIONS) ?: ""
            exts.contains(GL_EXT_COLOR_BUFFER_FLOAT) || exts.contains(GL_EXT_COLOR_BUFFER_HALF_FLOAT)
        } catch (_: Throwable) {
            false
        }
    }

    private fun initShadersAndQuad(): Boolean {
        val quad = floatArrayOf(
            -1f, -1f, 0f, 0f,
            1f, -1f, 1f, 0f,
            1f, 1f, 1f, 1f,
            -1f, -1f, 0f, 0f,
            1f, 1f, 1f, 1f,
            -1f, 1f, 0f, 1f
        )
        val vao = IntArray(1)
        GLES30.glGenVertexArrays(1, vao, 0)
        quadVao = vao[0]
        quadVbo = MedievalShaders.uploadStaticFloatBuffer(quad).first
        GLES30.glBindVertexArray(quadVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, 8)
        GLES30.glBindVertexArray(0)

        val commonVert = """
            #version 300 es
            precision highp float;
            layout(location = 0) in vec2 aPos;
            layout(location = 1) in vec2 aUv;
            out vec2 vUv;
            void main() {
                vUv = aUv;
                gl_Position = vec4(aPos, 0.0, 1.0);
            }
        """.trimIndent()

        // Dual-Kawase downsample + smooth soft-knee bright-pass filter on level 0
        val brightDownFrag = """
            #version 300 es
            precision highp float;
            in vec2 vUv;
            uniform sampler2D uTex;
            uniform vec2 uTexel;
            uniform float uThreshold;
            uniform float uKnee;
            uniform float uIsFirst;
            out vec4 fragColor;

            vec3 softPrefilter(vec3 c) {
                float lum = max(max(c.r, c.g), c.b);
                float soft = clamp(lum - uThreshold + uKnee, 0.0, 2.0 * uKnee);
                soft = (soft * soft) / max(4.0 * uKnee, 0.0001);
                float contrib = max(soft, lum - uThreshold) / max(lum, 0.0001);
                return c * max(contrib, 0.0);
            }

            void main() {
                vec3 sum = texture(uTex, vUv).rgb * 4.0;
                sum += texture(uTex, vUv + vec2(-uTexel.x, -uTexel.y)).rgb;
                sum += texture(uTex, vUv + vec2( uTexel.x, -uTexel.y)).rgb;
                sum += texture(uTex, vUv + vec2(-uTexel.x,  uTexel.y)).rgb;
                sum += texture(uTex, vUv + vec2( uTexel.x,  uTexel.y)).rgb;
                vec3 col = clamp(sum * (1.0 / 8.0), vec3(0.0), vec3(12.0));
                if (uIsFirst > 0.5) {
                    col = softPrefilter(col);
                }
                fragColor = vec4(col, 1.0);
            }
        """.trimIndent()

        // Dual-Kawase tent upsample pass for silky wide-radius bloom halos
        val upFrag = """
            #version 300 es
            precision highp float;
            in vec2 vUv;
            uniform sampler2D uTex;
            uniform vec2 uTexel;
            uniform float uWeight;
            out vec4 fragColor;

            void main() {
                vec3 sum = vec3(0.0);
                sum += texture(uTex, vUv + vec2(-uTexel.x * 2.0, 0.0)).rgb;
                sum += texture(uTex, vUv + vec2(-uTexel.x,  uTexel.y)).rgb * 2.0;
                sum += texture(uTex, vUv + vec2( 0.0,  uTexel.y * 2.0)).rgb;
                sum += texture(uTex, vUv + vec2( uTexel.x,  uTexel.y)).rgb * 2.0;
                sum += texture(uTex, vUv + vec2( uTexel.x * 2.0, 0.0)).rgb;
                sum += texture(uTex, vUv + vec2( uTexel.x, -uTexel.y)).rgb * 2.0;
                sum += texture(uTex, vUv + vec2( 0.0, -uTexel.y * 2.0)).rgb;
                sum += texture(uTex, vUv + vec2(-uTexel.x, -uTexel.y)).rgb * 2.0;
                fragColor = vec4(sum * (1.0 / 12.0) * uWeight, 1.0);
            }
        """.trimIndent()

        // Half-res Screen-Space Ambient Occlusion (12-tap golden-angle spiral with range-check halo suppression)
        val ssaoFrag = """
            #version 300 es
            precision highp float;
            in vec2 vUv;
            uniform highp sampler2D uDepth;
            uniform vec2 uTexel;
            uniform float uNear;
            uniform float uFar;
            uniform float uRadiusPx;
            out vec4 fragColor;

            float linearizeDepth(float zNdc01) {
                float z = zNdc01 * 2.0 - 1.0;
                return (2.0 * uNear * uFar) / max(uFar + uNear - z * (uFar - uNear), 0.0001);
            }

            void main() {
                float d0 = texture(uDepth, vUv).r;
                if (d0 >= 0.9992) {
                    fragColor = vec4(1.0);
                    return;
                }
                float cDepth = linearizeDepth(d0);
                // Distance fade keeps contact AO crisp on foreground armies/castles without darkening distant haze
                float distFade = 1.0 - smoothstep(240.0, 780.0, cDepth);
                if (distFade <= 0.005) {
                    fragColor = vec4(1.0);
                    return;
                }

                // Scale screen-space kernel slightly smaller with distance for physically plausible world-space contact radius
                float kernelPx = clamp(uRadiusPx * (95.0 / max(cDepth, 18.0)), 2.2, 13.5);
                float rot = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) * 6.283185;
                float bias = max(0.32, cDepth * 0.0055);
                float rangeMax = max(6.5, cDepth * 0.068);

                float occ = 0.0;
                const int TAPS = 10;
                for (int i = 0; i < TAPS; i++) {
                    float fi = float(i) + 0.5;
                    float fracR = sqrt(fi / float(TAPS));
                    float ang = rot + fi * 2.3999632;
                    vec2 off = vec2(cos(ang), sin(ang)) * (fracR * kernelPx) * uTexel;
                    float sd = texture(uDepth, clamp(vUv + off, vec2(0.002), vec2(0.998))).r;
                    if (sd >= 0.9992) continue;
                    float sDepth = linearizeDepth(sd);
                    float delta = cDepth - sDepth;
                    if (delta > bias && delta < rangeMax) {
                        float falloff = 1.0 - smoothstep(bias, rangeMax, delta);
                        float weight = smoothstep(0.0, 1.0, falloff);
                        occ += weight * (1.0 - fracR * 0.32);
                    }
                }
                float ao = clamp(1.0 - (occ / float(TAPS)) * 0.95 * distFade, 0.62, 1.0);
                fragColor = vec4(ao, ao, ao, 1.0);
            }
        """.trimIndent()

        // Final unified bilateral SSAO + CAS sharpness + local clarity + bloom + ACES filmic grade + vignette
        val compFrag = """
            #version 300 es
            precision highp float;
            in vec2 vUv;
            uniform sampler2D uScene;
            uniform sampler2D uBloom;
            uniform highp sampler2D uDepth;
            uniform sampler2D uSsao;
            uniform vec2 uTexel;
            uniform float uBloomStrength;
            uniform float uSsaoStrength;
            uniform float uSharpen;
            uniform float uClarity;
            uniform float uExposure;
            uniform float uNightFactor;
            uniform float uNear;
            uniform float uFar;
            uniform float uApplyDither;
            out vec4 fragColor;

            float linearizeDepth(float zNdc01) {
                float z = zNdc01 * 2.0 - 1.0;
                return (2.0 * uNear * uFar) / max(uFar + uNear - z * (uFar - uNear), 0.0001);
            }

            vec3 acesToneMap(vec3 x) {
                const float a = 2.51;
                const float b = 0.03;
                const float c = 2.43;
                const float d = 0.59;
                const float e = 0.14;
                return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
            }

            vec3 gradeMedievalFilm(vec3 linearHdr) {
                vec3 mapped = acesToneMap(linearHdr * uExposure);
                float lum = dot(mapped, vec3(0.299, 0.587, 0.114));
                mapped += mix(vec3(0.012, 0.013, 0.015), vec3(0.008, 0.010, 0.018), uNightFactor) * (1.0 - smoothstep(0.0, 0.24, lum));
                vec3 shadowTint = mix(vec3(0.96, 0.98, 1.02), vec3(0.88, 0.93, 1.08), uNightFactor);
                vec3 midTint = mix(vec3(1.00, 1.00, 1.00), vec3(0.96, 0.97, 1.03), uNightFactor);
                vec3 highlightTint = mix(vec3(1.02, 1.00, 0.97), vec3(1.02, 0.98, 0.95), uNightFactor);
                vec3 gradeTint = mix(shadowTint, midTint, smoothstep(0.06, 0.38, lum));
                gradeTint = mix(gradeTint, highlightTint, smoothstep(0.38, 0.78, lum));
                vec3 tinted = mapped * gradeTint;
                vec3 contrast = clamp((tinted - 0.5) * 1.04 + 0.5, 0.0, 1.0);
                float satLum = dot(contrast, vec3(0.299, 0.587, 0.114));
                vec3 sat = mix(vec3(satLum), contrast, mix(0.96, 0.92, uNightFactor));
                return pow(clamp(sat, 0.0001, 1.0), vec3(1.0 / 2.2));
            }

            float sampleBilateralAo(vec2 uv, float cDepth) {
                vec2 stepUv = uTexel * 2.0;
                float aoSum = texture(uSsao, uv).r * 2.0;
                float wSum = 2.0;
                vec2 offs[4];
                offs[0] = vec2( stepUv.x, 0.0);
                offs[1] = vec2(-stepUv.x, 0.0);
                offs[2] = vec2(0.0,  stepUv.y);
                offs[3] = vec2(0.0, -stepUv.y);
                float invSigma = 1.0 / max(cDepth * 0.040, 1.9);
                for (int i = 0; i < 4; i++) {
                    vec2 suv = clamp(uv + offs[i], vec2(0.002), vec2(0.998));
                    float sd = linearizeDepth(texture(uDepth, suv).r);
                    float w = exp(-abs(cDepth - sd) * invSigma);
                    aoSum += texture(uSsao, suv).r * w;
                    wSum += w;
                }
                return aoSum / max(wSum, 0.001);
            }

            void main() {
                // Contrast-Adaptive Sharpening (AMD FidelityFX CAS-inspired) in linear HDR before tone map
                vec3 c = texture(uScene, vUv).rgb;
                if (uSharpen > 0.001) {
                    vec3 n = texture(uScene, vUv + vec2(0.0, -uTexel.y)).rgb;
                    vec3 s = texture(uScene, vUv + vec2(0.0,  uTexel.y)).rgb;
                    vec3 e = texture(uScene, vUv + vec2( uTexel.x, 0.0)).rgb;
                    vec3 w = texture(uScene, vUv + vec2(-uTexel.x, 0.0)).rgb;
                    vec3 mn = min(min(min(n, s), min(e, w)), c);
                    vec3 mx = max(max(max(n, s), max(e, w)), c);
                    // Attenuate sharpening near extreme HDR peaks so specular glints & flames never ring
                    vec3 amp = clamp(min(mn, max(vec3(2.0) - mx, vec3(0.0))) / max(mx, vec3(0.001)), 0.0001, 1.0);
                    float peak = -0.20 * uSharpen;
                    vec3 wgt = sqrt(amp) * peak;
                    vec3 sharp = (c + (n + s + e + w) * wgt) / max(vec3(1.0) + 4.0 * wgt, vec3(0.25));
                    c = max(sharp, vec3(0.0));
                }

                // Subtle depth-aware local contact AO darkening crevices, boots, hooves & wall bases
                if (uSsaoStrength > 0.001) {
                    float rawD = texture(uDepth, vUv).r;
                    if (rawD < 0.9992) {
                        float cDepth = linearizeDepth(rawD);
                        float ao = sampleBilateralAo(vUv, cDepth);
                        // Protect blazing flames & sunlit steel highlights from being darkened by AO
                        float cLum = dot(c, vec3(0.299, 0.587, 0.114));
                        float aoMask = 1.0 - smoothstep(0.95, 2.2, cLum);
                        float aoFactor = mix(1.0, ao, uSsaoStrength * aoMask);
                        // Cool-tinted ambient occlusion shadows keep crevices richly colored rather than gray
                        c *= mix(vec3(0.92, 0.94, 0.98), vec3(1.0), aoFactor);
                    }
                }

                // Gentle macro-clarity boost separating crisp armor silhouettes & masonry from surrounding terrain
                if (uClarity > 0.001) {
                    vec3 blurWide = (
                        texture(uScene, vUv + vec2( uTexel.x * 3.0,  uTexel.y * 3.0)).rgb +
                        texture(uScene, vUv + vec2(-uTexel.x * 3.0,  uTexel.y * 3.0)).rgb +
                        texture(uScene, vUv + vec2( uTexel.x * 3.0, -uTexel.y * 3.0)).rgb +
                        texture(uScene, vUv + vec2(-uTexel.x * 3.0, -uTexel.y * 3.0)).rgb
                    ) * 0.25;
                    vec3 detail = clamp(c - blurWide, vec3(-0.35), vec3(0.35));
                    float lumC = dot(c, vec3(0.299, 0.587, 0.114));
                    float midMask = 1.0 - smoothstep(0.95, 2.4, lumC);
                    c = max(c + detail * (uClarity * midMask), vec3(0.0));
                }

                vec3 bloom = texture(uBloom, vUv).rgb;
                vec3 hdr = c + bloom * vec3(1.02, 0.99, 0.95) * uBloomStrength;

                vec3 outSrgb = gradeMedievalFilm(hdr);

                vec2 vigUv = vUv * 2.0 - 1.0;
                float r2 = dot(vigUv, vigUv);
                float vignette = 1.0 - smoothstep(0.75, 2.20, r2) * 0.07;
                outSrgb *= vignette;

                // Ultra-subtle film dither eliminates 8-bit sky gradient banding (deferred to FXAA when active)
                float dither = uApplyDither * (fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) * (1.0 / 255.0);
                fragColor = vec4(clamp(outSrgb + dither, 0.0, 1.0), 1.0);
            }
        """.trimIndent()

        // FXAA 3.11 luma-guided edge anti-aliasing pass (smooths spears, grass blades, leaves, banners & battlements while preserving interior PBR sharpness)
        val fxaaFrag = """
            #version 300 es
            precision highp float;
            in vec2 vUv;
            uniform sampler2D uTex;
            uniform vec2 uTexel;
            out vec4 fragColor;

            float fxaaLuma(vec3 rgb) {
                return dot(rgb, vec3(0.299, 0.587, 0.114));
            }

            void main() {
                vec3 rgbM = texture(uTex, vUv).rgb;
                float lumaM = fxaaLuma(rgbM);

                vec3 rgbN = texture(uTex, vUv + vec2(0.0, -uTexel.y)).rgb;
                vec3 rgbS = texture(uTex, vUv + vec2(0.0,  uTexel.y)).rgb;
                vec3 rgbW = texture(uTex, vUv + vec2(-uTexel.x, 0.0)).rgb;
                vec3 rgbE = texture(uTex, vUv + vec2( uTexel.x, 0.0)).rgb;

                float lumaN = fxaaLuma(rgbN);
                float lumaS = fxaaLuma(rgbS);
                float lumaW = fxaaLuma(rgbW);
                float lumaE = fxaaLuma(rgbE);

                float lumaMin = min(lumaM, min(min(lumaN, lumaS), min(lumaW, lumaE)));
                float lumaMax = max(lumaM, max(max(lumaN, lumaS), max(lumaW, lumaE)));
                float lumaRange = lumaMax - lumaMin;

                float edgeThreshold = max(0.0312, lumaMax * 0.0833);
                if (lumaRange < edgeThreshold) {
                    float dither = (fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) * (1.0 / 255.0);
                    fragColor = vec4(clamp(rgbM + dither, 0.0, 1.0), 1.0);
                    return;
                }

                float lumaNW = fxaaLuma(texture(uTex, vUv + vec2(-uTexel.x, -uTexel.y)).rgb);
                float lumaNE = fxaaLuma(texture(uTex, vUv + vec2( uTexel.x, -uTexel.y)).rgb);
                float lumaSW = fxaaLuma(texture(uTex, vUv + vec2(-uTexel.x,  uTexel.y)).rgb);
                float lumaSE = fxaaLuma(texture(uTex, vUv + vec2( uTexel.x,  uTexel.y)).rgb);

                float lumaNS = lumaN + lumaS;
                float lumaWE = lumaW + lumaE;
                float subpixNSWE = lumaNS + lumaWE;
                float subpixCorners = lumaNW + lumaNE + lumaSW + lumaSE;
                float subpixAvg = (subpixNSWE * 2.0 + subpixCorners) * (1.0 / 12.0);
                float subpixDelta = clamp(abs(subpixAvg - lumaM) / max(lumaRange, 0.0001), 0.0, 1.0);
                float subpixBlend = subpixDelta * subpixDelta * (3.0 - 2.0 * subpixDelta);
                subpixBlend = subpixBlend * subpixBlend * 0.55;

                vec2 dir;
                dir.x = -((lumaNW + lumaNE) - (lumaSW + lumaSE));
                dir.y =  ((lumaNW + lumaSW) - (lumaNE + lumaSE));

                float dirReduce = max((subpixCorners) * (0.25 * 0.125), 1.0 / 128.0);
                float rcpDirMin = 1.0 / (min(abs(dir.x), abs(dir.y)) + dirReduce);
                dir = clamp(dir * rcpDirMin, vec2(-6.0), vec2(6.0)) * uTexel;

                vec3 rgbA = 0.5 * (
                    texture(uTex, vUv + dir * (1.0 / 3.0 - 0.5)).rgb +
                    texture(uTex, vUv + dir * (2.0 / 3.0 - 0.5)).rgb
                );
                vec3 rgbB = rgbA * 0.5 + 0.25 * (
                    texture(uTex, vUv + dir * -0.5).rgb +
                    texture(uTex, vUv + dir *  0.5).rgb
                );

                float lumaB = fxaaLuma(rgbB);
                vec3 edgeCol = (lumaB < lumaMin || lumaB > lumaMax) ? rgbA : rgbB;

                // Blend gently with low-pass cardinal average on thin subpixel lines (spears, bowstrings, grass tips)
                vec3 lowPass = (rgbN + rgbS + rgbW + rgbE + rgbM * 2.0) * (1.0 / 6.0);
                vec3 outCol = mix(edgeCol, lowPass, subpixBlend * 0.45);

                float dither = (fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) * (1.0 / 255.0);
                fragColor = vec4(clamp(outCol + dither, 0.0, 1.0), 1.0);
            }
        """.trimIndent()

        brightDownProg = MedievalShaders.compileProgram(commonVert, brightDownFrag)
        upProg = MedievalShaders.compileProgram(commonVert, upFrag)
        ssaoProg = MedievalShaders.compileProgram(commonVert, ssaoFrag)
        compProg = MedievalShaders.compileProgram(commonVert, compFrag)
        fxaaProg = MedievalShaders.compileProgram(commonVert, fxaaFrag)
        if (brightDownProg == 0 || upProg == 0 || compProg == 0) return false

        bdTexLoc = GLES30.glGetUniformLocation(brightDownProg, "uTex")
        bdTexelLoc = GLES30.glGetUniformLocation(brightDownProg, "uTexel")
        bdThresholdLoc = GLES30.glGetUniformLocation(brightDownProg, "uThreshold")
        bdKneeLoc = GLES30.glGetUniformLocation(brightDownProg, "uKnee")
        bdIsFirstLoc = GLES30.glGetUniformLocation(brightDownProg, "uIsFirst")

        upTexLoc = GLES30.glGetUniformLocation(upProg, "uTex")
        upTexelLoc = GLES30.glGetUniformLocation(upProg, "uTexel")
        upWeightLoc = GLES30.glGetUniformLocation(upProg, "uWeight")

        if (ssaoProg != 0) {
            ssDepthLoc = GLES30.glGetUniformLocation(ssaoProg, "uDepth")
            ssTexelLoc = GLES30.glGetUniformLocation(ssaoProg, "uTexel")
            ssNearLoc = GLES30.glGetUniformLocation(ssaoProg, "uNear")
            ssFarLoc = GLES30.glGetUniformLocation(ssaoProg, "uFar")
            ssRadiusLoc = GLES30.glGetUniformLocation(ssaoProg, "uRadiusPx")
        }

        cSceneLoc = GLES30.glGetUniformLocation(compProg, "uScene")
        cBloomLoc = GLES30.glGetUniformLocation(compProg, "uBloom")
        cDepthLoc = GLES30.glGetUniformLocation(compProg, "uDepth")
        cSsaoLoc = GLES30.glGetUniformLocation(compProg, "uSsao")
        cTexelLoc = GLES30.glGetUniformLocation(compProg, "uTexel")
        cBloomStrLoc = GLES30.glGetUniformLocation(compProg, "uBloomStrength")
        cSsaoStrLoc = GLES30.glGetUniformLocation(compProg, "uSsaoStrength")
        cSharpenLoc = GLES30.glGetUniformLocation(compProg, "uSharpen")
        cClarityLoc = GLES30.glGetUniformLocation(compProg, "uClarity")
        cExposureLoc = GLES30.glGetUniformLocation(compProg, "uExposure")
        cNightLoc = GLES30.glGetUniformLocation(compProg, "uNightFactor")
        cNearLoc = GLES30.glGetUniformLocation(compProg, "uNear")
        cFarLoc = GLES30.glGetUniformLocation(compProg, "uFar")
        cApplyDitherLoc = GLES30.glGetUniformLocation(compProg, "uApplyDither")

        if (fxaaProg != 0) {
            fxTexLoc = GLES30.glGetUniformLocation(fxaaProg, "uTex")
            fxTexelLoc = GLES30.glGetUniformLocation(fxaaProg, "uTexel")
        }
        return true
    }

    private fun allocateTargets(w: Int, h: Int): Boolean {
        deleteTargets()
        width = w
        height = h

        val fboArr = IntArray(1)
        val texArr = IntArray(1)
        val rboArr = IntArray(1)

        GLES30.glGenFramebuffers(1, fboArr, 0)
        GLES30.glGenTextures(1, texArr, 0)
        sceneFbo = fboArr[0]
        sceneColorTex = texArr[0]

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sceneColorTex)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA16F, w, h, 0, GLES30.GL_RGBA, GLES30.GL_HALF_FLOAT, null)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        // Try sampleable 24-bit depth texture first (enables real depth-based contact SSAO!)
        GLES30.glGenTextures(1, texArr, 0)
        sceneDepthTex = texArr[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sceneDepthTex)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24, w, h, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, sceneFbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, sceneColorTex, 0)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, sceneDepthTex, 0)

        if (GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE) {
            hasDepthTex = true
        } else {
            // Graceful fallback to depth renderbuffer when depth texture FBO attachment is unsupported
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, 0, 0)
            GLES30.glDeleteTextures(1, intArrayOf(sceneDepthTex), 0)
            sceneDepthTex = 0
            hasDepthTex = false

            GLES30.glGenRenderbuffers(1, rboArr, 0)
            sceneDepthRbo = rboArr[0]
            GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, sceneDepthRbo)
            GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT24, w, h)
            GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, sceneDepthRbo)
            if (GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) != GLES30.GL_FRAMEBUFFER_COMPLETE) {
                Log.w(TAG, "RGBA16F scene FBO incomplete; falling back to direct SDR pass.")
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
                deleteTargets()
                hdrFormatSupported = false
                ready = false
                return false
            }
        }

        // Half-resolution SSAO contact-shadow target (universal RGBA8 color-renderable format)
        hasSsao = false
        if (hasDepthTex && ssaoProg != 0) {
            ssaoW = max(w / 2, 1)
            ssaoH = max(h / 2, 1)
            GLES30.glGenFramebuffers(1, fboArr, 0)
            GLES30.glGenTextures(1, texArr, 0)
            ssaoFbo = fboArr[0]
            ssaoTex = texArr[0]
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ssaoTex)
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, ssaoW, ssaoH, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, ssaoFbo)
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, ssaoTex, 0)
            hasSsao = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
            if (!hasSsao) {
                GLES30.glDeleteFramebuffers(1, intArrayOf(ssaoFbo), 0); ssaoFbo = 0
                GLES30.glDeleteTextures(1, intArrayOf(ssaoTex), 0); ssaoTex = 0
            }
        }

        // 4-level Dual-Kawase bloom mip pyramid (1/2, 1/4, 1/8, 1/16 resolution)
        var bw = max(w / 2, 1)
        var bh = max(h / 2, 1)
        for (i in 0 until BLOOM_LEVELS) {
            GLES30.glGenFramebuffers(1, fboArr, 0)
            GLES30.glGenTextures(1, texArr, 0)
            bloomFbos[i] = fboArr[0]
            bloomTexs[i] = texArr[0]
            bloomWidths[i] = bw
            bloomHeights[i] = bh

            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTexs[i])
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA16F, bw, bh, 0, GLES30.GL_RGBA, GLES30.GL_HALF_FLOAT, null)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFbos[i])
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, bloomTexs[i], 0)
            if (GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) != GLES30.GL_FRAMEBUFFER_COMPLETE) {
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
                deleteTargets()
                ready = false
                return false
            }
            bw = max(bw / 2, 1)
            bh = max(bh / 2, 1)
        }

        // Full-resolution RGBA8 intermediate target for FXAA 3.11 edge anti-aliasing
        hasAa = false
        if (fxaaProg != 0) {
            GLES30.glGenFramebuffers(1, fboArr, 0)
            GLES30.glGenTextures(1, texArr, 0)
            aaFbo = fboArr[0]
            aaTex = texArr[0]
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, aaTex)
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, aaFbo)
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, aaTex, 0)
            hasAa = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
            if (!hasAa) {
                GLES30.glDeleteFramebuffers(1, intArrayOf(aaFbo), 0); aaFbo = 0
                GLES30.glDeleteTextures(1, intArrayOf(aaTex), 0); aaTex = 0
            }
        }

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, 0)
        ready = true
        return true
    }

    fun beginSceneCapture() {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, sceneFbo)
        GLES30.glViewport(0, 0, width, height)
    }

    fun endAndComposite(
        bloomStrength: Float = 0.08f,
        sharpenStrength: Float = 0.25f,
        exposure: Float = 0.92f,
        nightFactor: Float = 0f,
        aoStrength: Float = 0f,
        clarityStrength: Float = 0.04f,
        nearPlane: Float = 10f,
        farPlane: Float = 4200f
    ) {
        if (!isReady) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            return
        }

        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glBindVertexArray(quadVao)

        // 1) Half-res depth-based Contact SSAO pass
        val effAo = if (hasSsao && hasDepthTex && aoStrength > 0.01f) aoStrength else 0f
        if (effAo > 0.01f) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, ssaoFbo)
            GLES30.glViewport(0, 0, ssaoW, ssaoH)
            GLES30.glUseProgram(ssaoProg)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sceneDepthTex)
            GLES30.glUniform1i(ssDepthLoc, 0)
            GLES30.glUniform2f(ssTexelLoc, 1f / width, 1f / height)
            GLES30.glUniform1f(ssNearLoc, nearPlane)
            GLES30.glUniform1f(ssFarLoc, farPlane)
            GLES30.glUniform1f(ssRadiusLoc, 9.5f)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
        }

        // 2) Bright-pass + 4-level Dual-Kawase downsample chain
        GLES30.glUseProgram(brightDownProg)
        GLES30.glUniform1f(bdThresholdLoc, 1.35f)
        GLES30.glUniform1f(bdKneeLoc, 0.35f)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glUniform1i(bdTexLoc, 0)

        var srcTex = sceneColorTex
        var srcW = width
        var srcH = height
        for (i in 0 until BLOOM_LEVELS) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFbos[i])
            GLES30.glViewport(0, 0, bloomWidths[i], bloomHeights[i])
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, srcTex)
            GLES30.glUniform2f(bdTexelLoc, 1f / srcW, 1f / srcH)
            GLES30.glUniform1f(bdIsFirstLoc, if (i == 0) 1f else 0f)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
            srcTex = bloomTexs[i]
            srcW = bloomWidths[i]
            srcH = bloomHeights[i]
        }

        // 3) Additive Dual-Kawase tent upsample back up to level 0
        GLES30.glUseProgram(upProg)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE)
        GLES30.glUniform1i(upTexLoc, 0)
        for (i in BLOOM_LEVELS - 1 downTo 1) {
            val dst = i - 1
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFbos[dst])
            GLES30.glViewport(0, 0, bloomWidths[dst], bloomHeights[dst])
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTexs[i])
            GLES30.glUniform2f(upTexelLoc, 1f / bloomWidths[i], 1f / bloomHeights[i])
            GLES30.glUniform1f(upWeightLoc, 0.85f)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
        }
        GLES30.glDisable(GLES30.GL_BLEND)

        // 4) Composite HDR -> sRGB (into AA buffer when FXAA is enabled, otherwise straight to screen)
        val useFxaa = hasAa && fxaaProg != 0 && aaFbo != 0
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, if (useFxaa) aaFbo else 0)
        GLES30.glViewport(0, 0, width, height)
        GLES30.glUseProgram(compProg)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sceneColorTex)
        GLES30.glUniform1i(cSceneLoc, 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTexs[0])
        GLES30.glUniform1i(cBloomLoc, 1)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, if (hasDepthTex) sceneDepthTex else sceneColorTex)
        GLES30.glUniform1i(cDepthLoc, 2)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, if (effAo > 0.01f) ssaoTex else sceneColorTex)
        GLES30.glUniform1i(cSsaoLoc, 3)

        GLES30.glUniform2f(cTexelLoc, 1f / width, 1f / height)
        GLES30.glUniform1f(cBloomStrLoc, bloomStrength)
        GLES30.glUniform1f(cSsaoStrLoc, effAo)
        GLES30.glUniform1f(cSharpenLoc, sharpenStrength)
        GLES30.glUniform1f(cClarityLoc, clarityStrength)
        GLES30.glUniform1f(cExposureLoc, exposure)
        GLES30.glUniform1f(cNightLoc, nightFactor)
        GLES30.glUniform1f(cNearLoc, nearPlane)
        GLES30.glUniform1f(cFarLoc, farPlane)
        GLES30.glUniform1f(cApplyDitherLoc, if (useFxaa) 0f else 1f)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)

        // 5) Full-frame FXAA 3.11 edge anti-aliasing pass to screen framebuffer
        if (useFxaa) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, width, height)
            GLES30.glUseProgram(fxaaProg)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, aaTex)
            GLES30.glUniform1i(fxTexLoc, 0)
            GLES30.glUniform2f(fxTexelLoc, 1f / width, 1f / height)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
        }

        GLES30.glBindVertexArray(0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    private fun deleteTargets() {
        if (!hasValidGlContext()) {
            sceneFbo = 0; sceneColorTex = 0; sceneDepthTex = 0; sceneDepthRbo = 0
            ssaoFbo = 0; ssaoTex = 0; hasDepthTex = false; hasSsao = false
            aaFbo = 0; aaTex = 0; hasAa = false
            for (i in 0 until BLOOM_LEVELS) { bloomFbos[i] = 0; bloomTexs[i] = 0 }
            ready = false
            return
        }
        if (sceneFbo != 0) { GLES30.glDeleteFramebuffers(1, intArrayOf(sceneFbo), 0); sceneFbo = 0 }
        if (sceneColorTex != 0) { GLES30.glDeleteTextures(1, intArrayOf(sceneColorTex), 0); sceneColorTex = 0 }
        if (sceneDepthTex != 0) { GLES30.glDeleteTextures(1, intArrayOf(sceneDepthTex), 0); sceneDepthTex = 0 }
        if (sceneDepthRbo != 0) { GLES30.glDeleteRenderbuffers(1, intArrayOf(sceneDepthRbo), 0); sceneDepthRbo = 0 }
        if (ssaoFbo != 0) { GLES30.glDeleteFramebuffers(1, intArrayOf(ssaoFbo), 0); ssaoFbo = 0 }
        if (ssaoTex != 0) { GLES30.glDeleteTextures(1, intArrayOf(ssaoTex), 0); ssaoTex = 0 }
        if (aaFbo != 0) { GLES30.glDeleteFramebuffers(1, intArrayOf(aaFbo), 0); aaFbo = 0 }
        if (aaTex != 0) { GLES30.glDeleteTextures(1, intArrayOf(aaTex), 0); aaTex = 0 }
        hasDepthTex = false
        hasSsao = false
        hasAa = false
        for (i in 0 until BLOOM_LEVELS) {
            if (bloomFbos[i] != 0) { GLES30.glDeleteFramebuffers(1, intArrayOf(bloomFbos[i]), 0); bloomFbos[i] = 0 }
            if (bloomTexs[i] != 0) { GLES30.glDeleteTextures(1, intArrayOf(bloomTexs[i]), 0); bloomTexs[i] = 0 }
        }
        ready = false
    }

    fun resetGl() {
        quadVao = 0; quadVbo = 0
        sceneFbo = 0; sceneColorTex = 0; sceneDepthTex = 0; sceneDepthRbo = 0
        ssaoFbo = 0; ssaoTex = 0; hasDepthTex = false; hasSsao = false
        aaFbo = 0; aaTex = 0; hasAa = false
        for (i in 0 until BLOOM_LEVELS) { bloomFbos[i] = 0; bloomTexs[i] = 0 }
        brightDownProg = 0; upProg = 0; ssaoProg = 0; compProg = 0; fxaaProg = 0
        width = 0; height = 0; ready = false
        hdrSupportChecked = false; hdrFormatSupported = false
    }

    fun release() {
        if (hasValidGlContext()) {
            deleteTargets()
            if (quadVao != 0 && GLES30.glIsVertexArray(quadVao)) GLES30.glDeleteVertexArrays(1, intArrayOf(quadVao), 0)
            if (quadVbo != 0 && GLES30.glIsBuffer(quadVbo)) GLES30.glDeleteBuffers(1, intArrayOf(quadVbo), 0)
            MedievalShaders.deleteProgram(brightDownProg)
            MedievalShaders.deleteProgram(upProg)
            MedievalShaders.deleteProgram(ssaoProg)
            MedievalShaders.deleteProgram(compProg)
            MedievalShaders.deleteProgram(fxaaProg)
        }
        resetGl()
    }
}
