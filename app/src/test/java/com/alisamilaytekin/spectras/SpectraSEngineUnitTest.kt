package com.alisamilaytekin.spectras

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets

class SpectraSEngineUnitTest {

    @Test
    fun toneCurveIdentity_evaluatesLinearAndUnmodified() {
        val identity = ToneCurveConfig()
        assertFalse(identity.isModified)

        val table = evaluateMonotoneCurve256(identity.master)
        assertEquals(256, table.size)
        assertEquals(0f, table[0], 1e-4f)
        assertEquals(128f / 255f, table[128], 1e-4f)
        assertEquals(1f, table[255], 1e-4f)
    }

    @Test
    fun toneCurvePresets_areMonotonicBoundedAndStylized() {
        for (preset in listOf(ToneCurvePreset.MEDIUM_S, ToneCurvePreset.STRONG_S)) {
            val cfg = preset.toConfig()
            assertTrue("${preset.name} should be marked modified", cfg.isModified)
            val tables = buildCurveLutTables(cfg)
            val m = tables.master
            assertEquals(256, m.size)
            for (i in m.indices) {
                assertTrue("Value out of [0,1] at $i: ${m[i]}", m[i] in 0f..1f)
                if (i > 0) {
                    assertTrue(
                        "Non-monotonic S-curve at $i: ${m[i - 1]} -> ${m[i]}",
                        m[i] >= m[i - 1] - 1e-4f
                    )
                }
            }
            val shadowIdx = 64 // ~0.25
            val highlightIdx = 192 // ~0.75
            assertTrue("Shadow pull expected at 0.25", m[shadowIdx] < shadowIdx / 255f)
            assertTrue("Highlight lift expected at 0.75", m[highlightIdx] > highlightIdx / 255f)
        }

        val matte = evaluateMonotoneCurve256(ToneCurvePreset.MATTE_FADE.toConfig().master)
        assertTrue("Matte fade lifts black point", matte[0] > 0.05f)
        assertTrue("Matte fade softens white point", matte[255] < 0.98f)
    }

    @Test
    fun sampleCurveLut1D_clampsAndInterpolatesMidpoints() {
        val table = FloatArray(256) { it / 255f }
        assertEquals(0f, sampleCurveLut1D(table, -0.5f), 1e-5f)
        assertEquals(1f, sampleCurveLut1D(table, 1.8f), 1e-5f)
        assertEquals(0.5f, sampleCurveLut1D(table, 0.5f), 1e-4f)
        assertEquals(0.25f, sampleCurveLut1D(table, 0.25f), 1e-4f)
    }

    @Test
    fun scaleToneCurve_andJsonRoundTrip_preserveControlPoints() {
        val strong = ToneCurvePreset.STRONG_S.toConfig()
        assertFalse(scaleToneCurve(strong, 0f).isModified)

        val full = scaleToneCurve(strong, 1f)
        assertEquals(strong, full)

        val half = scaleToneCurve(strong, 0.5f)
        val halfTable = evaluateMonotoneCurve256(half.master)
        val fullTable = evaluateMonotoneCurve256(strong.master)
        val linear25 = 64f / 255f
        val fullDelta = fullTable[64] - linear25
        val halfDelta = halfTable[64] - linear25
        assertEquals(fullDelta * 0.5f, halfDelta, 0.02f)

        val cross = ToneCurvePreset.CROSS_PROCESS.toConfig()
        val encoded = toneCurveToJson(cross)
        val decoded = jsonToToneCurve(encoded)

        fun assertPointsMatch(expected: List<CurvePoint>, actual: List<CurvePoint>) {
            assertEquals(expected.size, actual.size)
            for (i in expected.indices) {
                assertEquals(expected[i].x, actual[i].x, 0.002f)
                assertEquals(expected[i].y, actual[i].y, 0.002f)
            }
        }
        assertPointsMatch(cross.master, decoded.master)
        assertPointsMatch(cross.red, decoded.red)
        assertPointsMatch(cross.green, decoded.green)
        assertPointsMatch(cross.blue, decoded.blue)
    }

    @Test
    fun lookGradeAndTargetedColor_jsonRoundTripPreservesAllFields() {
        val curve = ToneCurvePreset.MEDIUM_S.toConfig()
        val originalLg = LookGradeParams(
            tempShift = 0.25f,
            tintShift = -0.18f,
            exposureEv = 0.42f,
            contrast = 0.19f,
            highlights = -0.35f,
            shadows = 0.44f,
            whites = 0.22f,
            blacks = -0.27f,
            clarity = 0.48f,
            dehaze = 0.36f,
            toneCurve = curve,
            vibrance = 0.28f,
            saturation = 0.14f,
            sharpness = 0.31f,
            shadowHue = 215f,
            shadowSat = 0.18f,
            midtoneHue = 42f,
            midtoneSat = 0.11f,
            highlightHue = 35f,
            highlightSat = 0.20f,
            monochromeMix = 0.15f,
            bwWeightR = 0.40f,
            bwWeightG = 0.45f,
            bwWeightB = 0.15f,
            halation = 0.33f,
            grain = 0.24f,
            vignette = 0.40f,
            dateStampEnabled = true
        )
        val decodedLg = jsonToLookGrade(lookGradeToJson(originalLg))
        assertEquals(originalLg.tempShift, decodedLg.tempShift, 0.005f)
        assertEquals(originalLg.tintShift, decodedLg.tintShift, 0.005f)
        assertEquals(originalLg.exposureEv, decodedLg.exposureEv, 0.005f)
        assertEquals(originalLg.contrast, decodedLg.contrast, 0.005f)
        assertEquals(originalLg.highlights, decodedLg.highlights, 0.005f)
        assertEquals(originalLg.shadows, decodedLg.shadows, 0.005f)
        assertEquals(originalLg.whites, decodedLg.whites, 0.005f)
        assertEquals(originalLg.blacks, decodedLg.blacks, 0.005f)
        assertEquals(originalLg.clarity, decodedLg.clarity, 0.005f)
        assertEquals(originalLg.dehaze, decodedLg.dehaze, 0.005f)
        assertTrue(decodedLg.toneCurve.isModified)
        assertEquals(originalLg.shadowHue, decodedLg.shadowHue, 0.5f)
        assertEquals(originalLg.shadowSat, decodedLg.shadowSat, 0.005f)
        assertEquals(originalLg.halation, decodedLg.halation, 0.005f)
        assertEquals(originalLg.grain, decodedLg.grain, 0.005f)
        assertEquals(originalLg.vignette, decodedLg.vignette, 0.005f)
        assertTrue(decodedLg.dateStampEnabled)

        val originalTc = TargetedColorConfig(
            targetHue = 120f,
            targetSat = 0.70f,
            targetLum = 0.50f,
            deltaHue = -60f,
            deltaSat = 0.20f,
            deltaLum = -0.10f,
            hueWidth = 24f,
            hueFeather = 20f,
            isActive = true,
            colorPop = true
        )
        val decodedTc = jsonToTargetedColor(targetedColorToJson(originalTc))
        assertEquals(originalTc.targetHue, decodedTc.targetHue, 0.2f)
        assertEquals(originalTc.targetSat, decodedTc.targetSat, 0.01f)
        assertEquals(originalTc.targetLum, decodedTc.targetLum, 0.01f)
        assertEquals(originalTc.deltaHue, decodedTc.deltaHue, 0.2f)
        assertEquals(originalTc.deltaSat, decodedTc.deltaSat, 0.01f)
        assertEquals(originalTc.deltaLum, decodedTc.deltaLum, 0.01f)
        assertEquals(originalTc.hueWidth, decodedTc.hueWidth, 0.2f)
        assertEquals(originalTc.hueFeather, decodedTc.hueFeather, 0.2f)
        assertEquals(originalTc.isActive, decodedTc.isActive)
        assertEquals(originalTc.colorPop, decodedTc.colorPop)
    }

    @Test
    fun decodePresetShareCode_parsesRawJsonWithToneCurveAndLookGrade() {
        val lg = LookGradeParams(
            clarity = 0.55f,
            dehaze = 0.42f,
            toneCurve = ToneCurvePreset.HIGH_KEY.toConfig()
        )
        val tc = TargetedColorConfig(
            targetHue = 210f,
            targetSat = 0.8f,
            targetLum = 0.45f,
            deltaHue = -35f,
            deltaSat = 0.15f,
            deltaLum = 0.05f,
            isActive = true
        )
        val payload = JSONObject().apply {
            put("n", "Test Cine")
            put("k", 6200.0)
            put("t", -5.0)
            put("c", 1.12)
            put("s", 1.08)
            put("sw", false)
            put("lg", lookGradeToJson(lg))
            put("tc", targetedColorToJson(tc))
        }.toString()

        val decoded = decodePresetShareCode(payload)
        assertNotNull(decoded)
        decoded!!
        assertEquals("Test Cine", decoded.name)
        assertEquals(6200f, decoded.kelvin, 0.5f)
        assertEquals(-5f, decoded.tint, 0.5f)
        assertEquals(1.12f, decoded.contrast, 0.005f)
        assertEquals(1.08f, decoded.saturation, 0.005f)
        assertFalse(decoded.channelSwap)
        assertEquals(0.55f, decoded.lookGrade.clarity, 0.005f)
        assertEquals(0.42f, decoded.lookGrade.dehaze, 0.005f)
        assertTrue(decoded.lookGrade.toneCurve.isModified)
        assertTrue(decoded.targetedColor.isActive)
    }

    @Test
    fun cubeLutEngine_parsesValidCubeAndTrilinearSamples() {
        val cubeText = buildString {
            appendLine("# Inverted identity 2x2x2 LUT")
            appendLine("TITLE \"Test Invert\"")
            appendLine("LUT_3D_SIZE 2")
            for (b in 0..1) {
                for (g in 0..1) {
                    for (r in 0..1) {
                        appendLine("${1f - r} ${1f - g} ${1f - b}")
                    }
                }
            }
        }
        val stream = ByteArrayInputStream(cubeText.toByteArray(StandardCharsets.UTF_8))
        val parsed = CubeLutEngine.parseCubeTableOnly(stream, "Fallback")
        assertNotNull(parsed)
        val (title, table) = parsed!!
        assertEquals("Test Invert", title)
        val expectedCanonicalSize = CubeLutEngine.LUT_SIZE * CubeLutEngine.LUT_SIZE * CubeLutEngine.LUT_SIZE * 3
        assertEquals(expectedCanonicalSize, table.size)

        val out = FloatArray(3)
        CubeLutEngine.sampleArbitrary3dTable(table, CubeLutEngine.LUT_SIZE, 0f, 0f, 0f, out)
        assertEquals(1f, out[0], 1e-4f)
        assertEquals(1f, out[1], 1e-4f)
        assertEquals(1f, out[2], 1e-4f)

        CubeLutEngine.sampleArbitrary3dTable(table, CubeLutEngine.LUT_SIZE, 1f, 1f, 1f, out)
        assertEquals(0f, out[0], 1e-4f)
        assertEquals(0f, out[1], 1e-4f)
        assertEquals(0f, out[2], 1e-4f)

        CubeLutEngine.sampleArbitrary3dTable(table, CubeLutEngine.LUT_SIZE, 0.25f, 0.5f, 0.75f, out)
        assertEquals(0.75f, out[0], 1e-3f)
        assertEquals(0.5f, out[1], 1e-3f)
        assertEquals(0.25f, out[2], 1e-3f)

        val miniTable = FloatArray(2 * 2 * 2 * 3)
        var idx = 0
        for (b in 0..1) {
            for (g in 0..1) {
                for (r in 0..1) {
                    miniTable[idx++] = 1f - r
                    miniTable[idx++] = 1f - g
                    miniTable[idx++] = 1f - b
                }
            }
        }
        CubeLutEngine.sampleArbitrary3dTable(miniTable, 2, 0.5f, 0.5f, 0.5f, out)
        assertEquals(0.5f, out[0], 1e-4f)
        assertEquals(0.5f, out[1], 1e-4f)
        assertEquals(0.5f, out[2], 1e-4f)
    }

    @Test
    fun hueWrapAndShutterFormatting_handleBoundariesAccurately() {
        assertEquals(330f, normalizedHue(-30f), 1e-4f)
        assertEquals(30f, normalizedHue(390f), 1e-4f)

        assertEquals(20f, shortestHueDelta(350f, 10f), 1e-4f)
        assertEquals(-20f, shortestHueDelta(10f, 350f), 1e-4f)

        assertEquals("1s", formatShutterSpeed(1_000_000_000L))
        assertEquals("1.5s", formatShutterSpeed(1_500_000_000L))
        assertEquals("1/1000s", formatShutterSpeed(1_000_000L))
        assertEquals("1/60s", formatShutterSpeed(16_666_667L))
    }

    @Test
    fun studioUndoStack_handlesUndoRedoBranchingDedupAndMaxDepth() {
        fun snap(ev: Float) = StudioHistorySnapshot(
            editConfig = PhotoEditConfig(exposureEv = ev),
            activePresetName = null,
            activeLutId = null,
            lutIntensity = 1.0f,
            cropConfig = StudioCropConfig()
        )

        val stack = StudioUndoStack(maxDepth = 3)
        val s0 = snap(0f)
        val s1 = snap(0.5f)
        val s2 = snap(1.0f)
        val sBranch = snap(-0.5f)

        stack.reset(s0)
        assertFalse(stack.canUndo)
        assertFalse(stack.canRedo)
        assertEquals(s0, stack.current())

        assertFalse(stack.pushIfChanged(s0)) // deduplicated
        assertTrue(stack.pushIfChanged(s1))
        assertTrue(stack.pushIfChanged(s2))
        assertTrue(stack.canUndo)
        assertFalse(stack.canRedo)

        assertEquals(s1, stack.undo())
        assertEquals(s0, stack.undo())
        assertNull(stack.undo())
        assertTrue(stack.canRedo)

        assertEquals(s1, stack.redo())
        assertTrue(stack.pushIfChanged(sBranch)) // clears forward redo history
        assertFalse(stack.canRedo)
        assertEquals(sBranch, stack.current())

        // Test maxDepth = 3 eviction
        val capped = StudioUndoStack(maxDepth = 3)
        capped.reset(snap(0f))
        capped.pushIfChanged(snap(1f))
        capped.pushIfChanged(snap(2f))
        capped.pushIfChanged(snap(3f))
        assertEquals(3, capped.size)
        assertEquals(snap(2f), capped.undo())
        assertEquals(snap(1f), capped.undo())
        assertNull(capped.undo()) // snap(0f) evicted
    }

    @Test
    fun processZeroResolvesLeastIntrusiveIspModes() {
        assertEquals(
            ProcessZeroEngine.EDGE_OFF,
            ProcessZeroEngine.resolveEdgeMode(intArrayOf(ProcessZeroEngine.EDGE_FAST, ProcessZeroEngine.EDGE_OFF))
        )
        assertEquals(
            ProcessZeroEngine.EDGE_ZSL,
            ProcessZeroEngine.resolveEdgeMode(intArrayOf(ProcessZeroEngine.EDGE_FAST, ProcessZeroEngine.EDGE_ZSL))
        )
        assertEquals(
            ProcessZeroEngine.EDGE_FAST,
            ProcessZeroEngine.resolveEdgeMode(intArrayOf(ProcessZeroEngine.EDGE_FAST))
        )

        assertEquals(
            ProcessZeroEngine.NR_OFF,
            ProcessZeroEngine.resolveNoiseReductionMode(
                intArrayOf(ProcessZeroEngine.NR_OFF, ProcessZeroEngine.NR_FAST, ProcessZeroEngine.NR_MINIMAL)
            )
        )
        assertEquals(
            ProcessZeroEngine.NR_MINIMAL,
            ProcessZeroEngine.resolveNoiseReductionMode(
                intArrayOf(ProcessZeroEngine.NR_FAST, ProcessZeroEngine.NR_MINIMAL)
            )
        )
        assertEquals(
            ProcessZeroEngine.NR_FAST,
            ProcessZeroEngine.resolveNoiseReductionMode(intArrayOf(ProcessZeroEngine.NR_FAST))
        )
    }

    @Test
    fun processZeroFilmicDevelopActivatesOnlyWhenNoPresetOverrides() {
        val neutral = LookGradeParams()
        val customPreset = LookGradeParams(contrast = 0.25f, highlights = -0.3f)

        // When P0 is off, always return user look untouched
        assertEquals(neutral, ProcessZeroEngine.resolveEffectiveLookGrade(neutral, processZeroEnabled = false))
        assertEquals(customPreset, ProcessZeroEngine.resolveEffectiveLookGrade(customPreset, processZeroEnabled = false))

        // When P0 is on and no preset is active, activate universal Filmic Develop
        val p0Look = ProcessZeroEngine.resolveEffectiveLookGrade(neutral, processZeroEnabled = true)
        assertEquals(ProcessZeroEngine.FILMIC_DEVELOP_LOOK, p0Look)
        assertTrue(p0Look.isActive)

        // When P0 is on and user picked a custom preset, keep the preset without double-stacking
        assertEquals(customPreset, ProcessZeroEngine.resolveEffectiveLookGrade(customPreset, processZeroEnabled = true))
    }

    @Test
    fun processZeroFilmicTonemapCurveIsMonotonicAndBounded() {
        val pts = ProcessZeroEngine.buildProcessZeroCurvePoints(33)
        assertEquals(66, pts.size)
        assertEquals(0f, pts[0], 1e-6f)
        assertEquals(0f, pts[1], 1e-6f)
        assertEquals(1f, pts[pts.size - 2], 1e-6f)
        assertEquals(1f, pts[pts.size - 1], 1e-6f)

        var prevX = -1f
        var prevY = -1f
        for (i in 0 until 33) {
            val x = pts[i * 2]
            val y = pts[i * 2 + 1]
            assertTrue("x finite & in [0,1]", x.isFinite() && x in 0f..1f)
            assertTrue("y finite & in [0,1]", y.isFinite() && y in 0f..1f)
            assertTrue("x strictly increasing", x > prevX)
            assertTrue("y monotonic non-decreasing", y >= prevY)
            prevX = x
            prevY = y
        }
    }

    @Test
    fun focusLoupeCropBoundsClampSafelyInsideSource() {
        val center2x = FocusLoupeMath.computeLoupeCropRect(400, 600, 0.5f, 0.5f, 2f)
        assertEquals(200, center2x.size)
        assertEquals(100, center2x.left)
        assertEquals(200, center2x.top)

        val cornerTopLeft = FocusLoupeMath.computeLoupeCropRect(400, 600, 0f, 0f, 4f)
        assertEquals(100, cornerTopLeft.size)
        assertEquals(0, cornerTopLeft.left)
        assertEquals(0, cornerTopLeft.top)

        val cornerBottomRight = FocusLoupeMath.computeLoupeCropRect(400, 600, 1f, 1f, 4f)
        assertEquals(100, cornerBottomRight.size)
        assertEquals(300, cornerBottomRight.left)
        assertEquals(500, cornerBottomRight.top)
    }

    @Test
    fun focusLoupeSharpnessScoreDistinguishesFlatVsSharpEdges() {
        val w = 16
        val h = 16
        val flat = FloatArray(w * h) { 0.5f }
        val sharp = FloatArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            if ((x + y) % 2 == 0) 0.9f else 0.1f
        }
        val flatScore = FocusLoupeMath.computeFocusSharpnessScore(flat, w, h)
        val sharpScore = FocusLoupeMath.computeFocusSharpnessScore(sharp, w, h)
        assertEquals(0f, flatScore, 1e-4f)
        assertTrue("Sharp checkerboard should score much higher than flat ($sharpScore)", sharpScore > 60f)
    }

    @Test
    fun parametricMaskAsymmetricHueTrapezoidHandlesWrapAroundAndMidpoints() {
        // Target red near 356°: narrow on orange/skin side (+8° / feather 10°), wide on magenta side (-30° / feather 20°)
        val targetHue = 356f
        val wLow = 30f
        val wHigh = 8f
        val fLow = 20f
        val fHigh = 10f

        // Inside core on left (330° -> delta = -26°) => 1.0
        assertEquals(1f, ParametricMaskMath.computeHueTrapezoidWeight(330f, targetHue, wLow, wHigh, fLow, fHigh), 1e-4f)
        // Inside core wrapping across 360° (2° -> delta = +6°) => 1.0
        assertEquals(1f, ParametricMaskMath.computeHueTrapezoidWeight(2f, targetHue, wLow, wHigh, fLow, fHigh), 1e-4f)
        // Exact midpoint of right feather (9° -> delta = +13° = 8 + 5) => 0.5
        assertEquals(0.5f, ParametricMaskMath.computeHueTrapezoidWeight(9f, targetHue, wLow, wHigh, fLow, fHigh), 1e-4f)
        // Outside right feather (20° -> delta = +24° > 18°) => 0.0
        assertEquals(0f, ParametricMaskMath.computeHueTrapezoidWeight(20f, targetHue, wLow, wHigh, fLow, fHigh), 1e-4f)
        // Exact midpoint of left feather (316° -> delta = -40° = -(30 + 10)) => 0.5
        assertEquals(0.5f, ParametricMaskMath.computeHueTrapezoidWeight(316f, targetHue, wLow, wHigh, fLow, fHigh), 1e-4f)
        // Outside left feather (300° -> delta = -56° < -50°) => 0.0
        assertEquals(0f, ParametricMaskMath.computeHueTrapezoidWeight(300f, targetHue, wLow, wHigh, fLow, fHigh), 1e-4f)
    }

    @Test
    fun parametricMaskSatLumGatesFilterLowSatAndHighlights() {
        val cfg = TargetedColorConfig(
            targetHue = 120f,
            hueWidth = 20f,
            hueFeather = 10f,
            satMin = 0.35f,
            satMax = 0.90f,
            satFeather = 0.10f,
            lumMin = 0.20f,
            lumMax = 0.80f,
            lumFeather = 0.10f,
            isActive = true
        )
        // Mid-range vivid green => full weight 1.0
        assertEquals(1f, ParametricMaskMath.computeMaskWeight(120f, 0.65f, 0.50f, cfg), 1e-4f)
        // Desaturated green (S = 0.25 < satMin 0.35) => 0.0
        assertEquals(0f, ParametricMaskMath.computeMaskWeight(120f, 0.25f, 0.50f, cfg), 1e-4f)
        // Near-white highlight (L = 0.85 > lumMax 0.80) => 0.0
        assertEquals(0f, ParametricMaskMath.computeMaskWeight(120f, 0.65f, 0.85f, cfg), 1e-4f)
        // Open upper bound (satMax = 1.0) always keeps S = 1.0 at full weight
        assertEquals(1f, ParametricMaskMath.computeRangeGateWeight(1.0f, 0.06f, 1.0f, 0.14f), 1e-4f)
    }

    @Test
    fun targetedColorConfigPresetAndCustomMaskHelpersWork() {
        val base = TargetedColorConfig(targetHue = 210f, hueWidth = 22f, hueFeather = 18f, isActive = true)
        assertFalse(base.hasCustomMask)
        assertEquals(22f, base.effectiveHueWidthLow, 1e-4f)
        assertEquals(22f, base.effectiveHueWidthHigh, 1e-4f)

        val asym = base.copy(hueWidthLow = 12f, hueWidthHigh = 34f)
        assertTrue(asym.hasCustomMask)
        assertEquals(12f, asym.effectiveHueWidthLow, 1e-4f)
        assertEquals(34f, asym.effectiveHueWidthHigh, 1e-4f)

        val reset = asym.withDefaultMask()
        assertFalse(reset.hasCustomMask)
        assertEquals(22f, reset.effectiveHueWidthLow, 1e-4f)

        // Approximate spectral wavelengths
        assertTrue((ParametricMaskMath.hueToApproxWavelengthNm(0f) ?: 0) in 640..660)
        assertTrue((ParametricMaskMath.hueToApproxWavelengthNm(120f) ?: 0) in 520..555)
        assertEquals(null, ParametricMaskMath.hueToApproxWavelengthNm(305f))
    }

    @Test
    fun colorZonesPeriodicSplineWrapsSmoothlyWithZeroOvershootAndExactNeutralEncoding() {
        // Exact neutral encoding at 127/255 -> 0.0
        assertEquals(127, encodeZoneDeltaByte(0f))
        assertEquals(0f, decodeZoneDeltaNormalized(127f / 255f), 1e-6f)
        assertEquals(-1f, decodeZoneDeltaNormalized(encodeZoneDeltaByte(-1f) / 255f), 1e-4f)
        assertEquals(1f, decodeZoneDeltaNormalized(encodeZoneDeltaByte(1f) / 255f), 1e-4f)

        // Raise red node at 0° to +0.5 while all other anchors remain 0.0
        val nodes = ColorZonesConfig.DEFAULT_NODES.map {
            if (it.hue == 0f) it.copy(value = 0.5f) else it
        }
        val lut = evaluatePeriodicMonotoneCurve256(nodes)
        assertEquals(0.5f, lut[0], 1e-3f)
        // Periodic wrap: 358.6° (bin 255) must approach 0.5 smoothly from the left
        assertTrue("Periodic wrap near 360° should stay close to 0.5 (${lut[255]})", lut[255] > 0.45f)
        // Zero overshoot: no bin may exceed 0.5 or dip below 0.0
        for (v in lut) {
            assertTrue("Spline should not overshoot above 0.5 ($v)", v <= 0.501f)
            assertTrue("Spline should not undershoot below 0.0 ($v)", v >= -0.001f)
        }
        // Opposite hue (180° = bin 128) remains untouched at 0.0
        assertEquals(0f, lut[128], 1e-4f)
    }

    @Test
    fun proModifiersInvertSkinProtectAndUniformityWorkAccurately() {
        val cfg = TargetedColorConfig(
            targetHue = 10f,
            hueWidth = 20f,
            hueFeather = 10f,
            deltaHue = 90f,
            skinProtect = true,
            uniformity = 1.0f,
            isActive = true
        )
        // Vivid red at 10° (S=0.90) is NOT skin -> weight remains ~1.0
        val vividRedW = ParametricMaskMath.computeEffectiveMaskWeight(10f, 0.90f, 0.50f, cfg)
        assertTrue("Vivid red should not be blocked by skin protect ($vividRedW)", vividRedW > 0.95f)

        // Warm skin tone at 22°, moderate sat 0.35, mid lum 0.55 -> strongly attenuated
        val skinW = ParametricMaskMath.computeEffectiveMaskWeight(22f, 0.35f, 0.55f, cfg)
        assertTrue("Skin tone should be strongly protected ($skinW)", skinW < 0.15f)

        // Inverted mask flips weight: blue (210°) becomes selected (1.0), target red (10°) becomes 0.0
        val invCfg = cfg.copy(invertMask = true, skinProtect = false)
        assertEquals(0f, ParametricMaskMath.computeEffectiveMaskWeight(10f, 0.90f, 0.50f, invCfg), 1e-4f)
        assertEquals(1f, ParametricMaskMath.computeEffectiveMaskWeight(210f, 0.85f, 0.50f, invCfg), 1e-4f)

        // Uniformity = 1.0 locks shifted hue of 20° (delta +10° from target 10°) to exact target+deltaHue = 100°
        assertEquals(100f, ParametricMaskMath.computeShiftedHue(20f, 10f, 90f, 1.0f, false), 1e-3f)
        // Uniformity = 0.0 preserves relative shift: 20° + 90° = 110°
        assertEquals(110f, ParametricMaskMath.computeShiftedHue(20f, 10f, 90f, 0.0f, false), 1e-3f)
        // When inverted, uniformity is bypassed so relative shift is preserved
        assertEquals(300f, ParametricMaskMath.computeShiftedHue(210f, 10f, 90f, 1.0f, true), 1e-3f)
    }

    @Test
    fun oklchRoundTripAndPerceptualLightnessPreservation() {
        val lab = FloatArray(3)
        val back = FloatArray(3)
        OklchColorMath.srgbToOklab(0.22f, 0.54f, 0.86f, lab)
        OklchColorMath.oklabToSrgb(lab[0], lab[1], lab[2], back)
        assertEquals(0.22f, back[0], 1e-3f)
        assertEquals(0.54f, back[1], 1e-3f)
        assertEquals(0.86f, back[2], 1e-3f)

        // Shifting hue by +120° in OKLCH preserves perceptual lightness L
        val shifted = FloatArray(3)
        val shiftedLab = FloatArray(3)
        OklchColorMath.applyOklchShift(
            r = 0.22f, g = 0.54f, b = 0.86f,
            pixelHueDeg = 210f, targetHueDeg = 210f,
            deltaHueDeg = 120f, deltaSat = 0f, deltaLum = 0f,
            uniformity = 0f, invertMask = false, outRgb = shifted
        )
        OklchColorMath.srgbToOklab(shifted[0], shifted[1], shifted[2], shiftedLab)
        assertEquals(lab[0], shiftedLab[0], 0.03f)
    }

    @Test
    fun smartPipetteExpandAndShrinkAndMultiSlotAndSpatialMaskWork() {
        val base = TargetedColorConfig(targetHue = 120f, hueWidth = 14f, hueFeather = 12f, isActive = true)
        // +Add tone at 150° (+30° right) should expand hueWidthHigh > 30°
        val expanded = SmartPipetteEngine.expandMaskToInclude(base, 150f, 0.75f, 0.50f)
        assertTrue("Expected expanded hueWidthHigh >= 30 (${expanded.effectiveHueWidthHigh})", expanded.effectiveHueWidthHigh >= 30f)
        assertEquals(14f, expanded.effectiveHueWidthLow, 1e-3f)

        // -Exclude tone at 136° (+16° right) should pull hueWidthHigh + hueFeatherHigh below 16°
        val shrunk = SmartPipetteEngine.shrinkMaskToExclude(expanded, 136f, 0.75f, 0.50f)
        assertTrue(
            "Excluded tone at +16° should fall outside core+feather (${shrunk.effectiveHueWidthHigh + shrunk.effectiveHueFeatherHigh})",
            shrunk.effectiveHueWidthHigh + shrunk.effectiveHueFeatherHigh < 16f
        )

        // Multi-slot helper: add up to 4 slots and update independently
        var root = base
        assertEquals(1, MultiSlotColorHelper.slotCount(root))
        val (r2, idx2) = MultiSlotColorHelper.addSlot(root)
        root = r2
        assertEquals(2, MultiSlotColorHelper.slotCount(root))
        assertEquals(1, idx2)
        val slot1Updated = MultiSlotColorHelper.getSlot(root, 1).copy(deltaHue = -75f, perceptualMode = true)
        root = MultiSlotColorHelper.updateSlot(root, 1, slot1Updated)
        assertEquals(-75f, MultiSlotColorHelper.getSlot(root, 1).deltaHue, 1e-3f)
        assertEquals(0f, MultiSlotColorHelper.getSlot(root, 0).deltaHue, 1e-3f)
        assertEquals(4f, MultiSlotColorHelper.packSlotFlags(slot1Updated), 1e-3f)

        // Radial spatial mask: center = 1.0, far corner = 0.0, inverted flips
        assertEquals(1f, SpatialMaskMath.computeRadialWeight(0.5f, 0.5f, 1f, 0.5f, 0.5f, 0.25f, 0.10f, false), 1e-4f)
        assertEquals(0f, SpatialMaskMath.computeRadialWeight(0.95f, 0.95f, 1f, 0.5f, 0.5f, 0.25f, 0.10f, false), 1e-4f)
        assertEquals(1f, SpatialMaskMath.computeRadialWeight(0.95f, 0.95f, 1f, 0.5f, 0.5f, 0.25f, 0.10f, true), 1e-4f)
    }

    @Test
    fun gradeArgbBuffer_12BandHslAltersRedAndPreservesBlueAndNeutral() {
        val pixels = intArrayOf(
            0xFFEC2424.toInt(), // red
            0xFF2050EE.toInt(), // blue
            0xFF808080.toInt()  // neutral gray
        )
        val bands = ColorBandsConfig().update(ColorBand.RED) {
            it.copy(deltaHue = 120f, deltaSat = 0.20f, deltaLum = -0.10f)
        }
        val out = gradeArgbBuffer(
            pixels = pixels,
            w = 3,
            h = 1,
            colorBands = bands
        )
        val redR = (out[0] ushr 16) and 0xFF
        val redG = (out[0] ushr 8) and 0xFF
        assertTrue("Expected shifted red to move strongly toward green (R=$redR, G=$redG)", redG > redR + 40)

        val blueDiffR = kotlin.math.abs(((out[1] ushr 16) and 0xFF) - 0x20)
        val blueDiffG = kotlin.math.abs(((out[1] ushr 8) and 0xFF) - 0x50)
        val blueDiffB = kotlin.math.abs((out[1] and 0xFF) - 0xEE)
        assertTrue("Expected blue pixel to stay nearly untouched ($blueDiffR,$blueDiffG,$blueDiffB)", maxOf(blueDiffR, maxOf(blueDiffG, blueDiffB)) <= 2)

        val grayR = (out[2] ushr 16) and 0xFF
        val grayG = (out[2] ushr 8) and 0xFF
        val grayB = out[2] and 0xFF
        assertTrue("Expected neutral gray to remain neutral ($grayR,$grayG,$grayB)", kotlin.math.abs(grayR - grayG) <= 1 && kotlin.math.abs(grayG - grayB) <= 1)
    }

    @Test
    fun gradeArgbBuffer_dehazePositiveDeepensAndNegativeLiftsHaze() {
        val hazyPixel = intArrayOf(0xFF969696.toInt(), 0xFF907070.toInt())
        val clearOut = gradeArgbBuffer(
            pixels = hazyPixel,
            w = 2,
            h = 1,
            lookGrade = LookGradeParams(dehaze = 0.6f)
        )
        val veilOut = gradeArgbBuffer(
            pixels = hazyPixel,
            w = 2,
            h = 1,
            lookGrade = LookGradeParams(dehaze = -0.5f)
        )
        val clearR = (clearOut[0] ushr 16) and 0xFF
        val veilR = (veilOut[0] ushr 16) and 0xFF
        assertTrue("Positive dehaze should deepen hazy gray ($clearR < 0x96)", clearR < 0x96)
        assertTrue("Negative dehaze should lift hazy gray toward veil ($veilR > 0x96)", veilR > 0x96)

        val clearChroma = ((clearOut[1] ushr 16) and 0xFF) - (clearOut[1] and 0xFF)
        val origChroma = 0x90 - 0x70
        assertTrue("Positive dehaze should boost local chroma ($clearChroma > $origChroma)", clearChroma > origChroma)
    }

    @Test
    fun gradeArgbBuffer_clarityAdjustsMidtoneLocalContrastOn9x9Patch() {
        val w = 9
        val h = 9
        val pixels = IntArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            if (x in 3..5 && y in 3..5) 0xFF969696.toInt() else 0xFF484848.toInt()
        }
        val posOut = gradeArgbBuffer(pixels, w, h, lookGrade = LookGradeParams(clarity = 0.7f))
        val negOut = gradeArgbBuffer(pixels, w, h, lookGrade = LookGradeParams(clarity = -0.7f))

        val centerIdx = 4 * w + 4
        val origCenterR = (pixels[centerIdx] ushr 16) and 0xFF
        val posCenterR = (posOut[centerIdx] ushr 16) and 0xFF
        val negCenterR = (negOut[centerIdx] ushr 16) and 0xFF
        assertTrue("Positive clarity should boost bright center ($posCenterR > $origCenterR)", posCenterR > origCenterR + 8)
        assertTrue("Negative clarity should soften bright center ($negCenterR < $origCenterR)", negCenterR < origCenterR - 8)
    }

    @Test
    fun gradeArgbBuffer_channelSwapAndMonochromeChannelMixerWork() {
        val src = intArrayOf(0xFFCC4411.toInt(), 0xFFCC6622.toInt())
        val swapped = gradeArgbBuffer(src, w = 2, h = 1, channelSwap = true)
        assertEquals(0xFF1144CC.toInt(), swapped[0])
        assertEquals(0xFF2266CC.toInt(), swapped[1])

        val monoOut = gradeArgbBuffer(
            src,
            w = 2,
            h = 1,
            lookGrade = LookGradeParams(
                monochromeMix = 1.0f,
                bwWeightR = 0.50f,
                bwWeightG = 0.35f,
                bwWeightB = 0.15f
            )
        )
        val r0 = (monoOut[0] ushr 16) and 0xFF
        val g0 = (monoOut[0] ushr 8) and 0xFF
        val b0 = monoOut[0] and 0xFF
        assertEquals(r0, g0)
        assertEquals(g0, b0)
        val expectedLuma = ((0xCC / 255f * 0.50f + 0x44 / 255f * 0.35f + 0x11 / 255f * 0.15f) * 255f)
        assertEquals(expectedLuma, r0.toFloat(), 1.5f)
    }

    @Test
    fun computeSplitWheelTint_producesZeroLumaChromaOffsets() {
        val zero = computeSplitWheelTint(hueDeg = 45f, sat = 0f)
        assertEquals(0f, zero.first, 1e-6f)
        assertEquals(0f, zero.second, 1e-6f)
        assertEquals(0f, zero.third, 1e-6f)

        for (hue in listOf(0f, 60f, 120f, 240f, 315f)) {
            val (r, g, b) = computeSplitWheelTint(hue, 0.5f)
            val netLuma = 0.2126f * r + 0.7152f * g + 0.0722f * b
            assertEquals("Zero-luma split tint violated at hue=$hue", 0f, netLuma, 1e-4f)
        }
        val (redR, _, redB) = computeSplitWheelTint(0f, 0.5f)
        assertTrue(redR > 0f && redB < 0f)
        val (blueR, _, blueB) = computeSplitWheelTint(240f, 0.5f)
        assertTrue(blueB > 0f && blueR < 0f)
    }

    @Test
    fun allBuiltInPresets_surviveJsonRoundTripCleanly() {
        val allBuiltIns = (
            AESTHETIC_PRESETS +
                getAllBuiltInPresetsForMode(ExperienceMode.COLOR_SWAP) +
                getAllBuiltInPresetsForMode(ExperienceMode.AESTHETIC) +
                getAllBuiltInPresetsForMode(ExperienceMode.PRO)
            ).distinctBy { it.name }
        assertTrue("Expected at least 20 distinct built-in presets (got ${allBuiltIns.size})", allBuiltIns.size >= 20)

        for (preset in allBuiltIns) {
            val jsonObj = presetToJson(preset)
            val parsed = jsonToPreset(jsonObj)
            val viaRawShare = decodePresetShareCode(jsonObj.toString())
            assertNotNull("decodePresetShareCode failed for ${preset.name}", viaRawShare)

            val expectedName = preset.name.take(24)
            assertEquals(expectedName, parsed.name)
            assertEquals(preset.kelvin.coerceIn(KELVIN_MIN, KELVIN_MAX), parsed.kelvin, 1f)
            assertEquals(preset.tint.coerceIn(-100f, 100f), parsed.tint, 1f)
            assertEquals(preset.contrast.coerceIn(0.5f, 2.0f), parsed.contrast, 0.02f)
            assertEquals(preset.saturation.coerceIn(0f, 2.2f), parsed.saturation, 0.02f)
            assertEquals(preset.channelSwap, parsed.channelSwap)
            assertEquals(preset.colorBands.hasAnyModification, parsed.colorBands.hasAnyModification)
            assertEquals(preset.lookGrade.isActive, parsed.lookGrade.isActive)
            assertEquals(parsed.name, viaRawShare!!.name)
        }
    }

    @Test
    fun studioSessionAndUndoHistory_jsonRoundTripPreservesState() {
        val cfg = PhotoEditConfig(
            kelvin = 6100f,
            tint = -12.5f,
            exposureEv = 0.45f,
            saturation = 1.25f,
            contrast = 1.15f,
            channelSwap = true,
            colorBands = ColorBandsConfig().update(ColorBand.GREEN) { it.copy(deltaHue = -90f, deltaSat = 0.35f) },
            targetedColor = TargetedColorConfig(targetHue = 45f, deltaHue = 30f, isActive = true),
            lookGrade = LookGradeParams(dehaze = 0.25f, vignette = 0.30f)
        )
        val crop = StudioCropConfig(
            rotationQuarterTurns = 1,
            flipHorizontal = true,
            straightenDegrees = 2.5f,
            aspectPreset = CropAspectPreset.STORY_9_16,
            cropLeft = 0.08f,
            cropTop = 0.05f,
            cropRight = 0.92f,
            cropBottom = 0.95f
        )
        val session = StudioSession(
            isActive = true,
            sourceUri = "content://media/external/images/media/42",
            cachedPhotoPath = "/data/user/0/com.alisamilaytekin.spectras/cache/studio_session_source.jpg",
            isDemoSample = false,
            isVideoMedia = true,
            editConfig = cfg,
            activePresetName = "Aerochrome",
            activeLutId = "lut_7",
            lutIntensity = 0.72f,
            cropConfig = crop,
            videoTrimStartMs = 1200L,
            videoTrimEndMs = 8400L,
            videoMuted = true,
            hasUnsavedChanges = true
        )
        val restoredSession = jsonToStudioSession(studioSessionToJson(session))
        assertNotNull(restoredSession)
        restoredSession!!
        assertEquals(session.isActive, restoredSession.isActive)
        assertEquals(session.sourceUri, restoredSession.sourceUri)
        assertEquals(session.cachedPhotoPath, restoredSession.cachedPhotoPath)
        assertEquals(session.isVideoMedia, restoredSession.isVideoMedia)
        assertEquals(session.activePresetName, restoredSession.activePresetName)
        assertEquals(session.activeLutId, restoredSession.activeLutId)
        assertEquals(session.lutIntensity, restoredSession.lutIntensity, 0.02f)
        assertEquals(session.videoTrimStartMs, restoredSession.videoTrimStartMs)
        assertEquals(session.videoTrimEndMs, restoredSession.videoTrimEndMs)
        assertEquals(session.videoMuted, restoredSession.videoMuted)
        assertEquals(session.hasUnsavedChanges, restoredSession.hasUnsavedChanges)
        assertEquals(crop.rotationQuarterTurns, restoredSession.cropConfig.rotationQuarterTurns)
        assertEquals(crop.aspectPreset, restoredSession.cropConfig.aspectPreset)
        assertEquals(cfg.kelvin, restoredSession.editConfig.kelvin, 1f)
        assertEquals(cfg.channelSwap, restoredSession.editConfig.channelSwap)
        assertTrue(restoredSession.editConfig.colorBands.hasBandModification)

        val entries = listOf(
            StudioHistorySnapshot(PhotoEditConfig(), null, null, 1f, StudioCropConfig()),
            StudioHistorySnapshot(cfg, "Aerochrome", "lut_7", 0.72f, crop)
        )
        val decodedHistory = jsonToUndoHistory(undoHistoryToJson(entries, cursor = 1))
        assertNotNull(decodedHistory)
        assertEquals(2, decodedHistory!!.first.size)
        assertEquals(1, decodedHistory.second)
        assertEquals("Aerochrome", decodedHistory.first[1].activePresetName)
        assertEquals(CropAspectPreset.STORY_9_16, decodedHistory.first[1].cropConfig.aspectPreset)
    }

    @Test
    fun diagnosticsRingBuffer_evictsOldestAndClearsCleanly() {
        val ring = DiagnosticsRingBuffer(capacity = 3)
        for (i in 1..5) {
            ring.append("W", "CamTag", "msg-$i", throwableSummary = "Err$i", timestampUtc = "2026-01-01T00:00:0${i}Z")
        }
        assertEquals(3, ring.size())
        val lines = ring.snapshot()
        assertEquals(3, lines.size)
        assertTrue(lines[0].contains("msg-3"))
        assertTrue(lines[2].contains("[W/CamTag] msg-5 | Err5"))
        assertEquals(lines.joinToString("\n"), ring.renderText())

        ring.clear()
        assertEquals(0, ring.size())
        assertTrue(ring.snapshot().isEmpty())
    }

    @Test
    fun cameraOrientationHelpers_computeRotationAspectAndJpegDegrees() {
        assertEquals(0, displayRotationToDegrees(0))
        assertEquals(90, displayRotationToDegrees(1))
        assertEquals(180, displayRotationToDegrees(2))
        assertEquals(270, displayRotationToDegrees(3))

        assertEquals(1080f / 1920f, computeEffectivePreviewAspectRatio(1920, 1080, 90, 0), 1e-4f)
        assertEquals(1920f / 1080f, computeEffectivePreviewAspectRatio(1920, 1080, 90, 90), 1e-4f)
        assertEquals(1920f / 1080f, computeEffectivePreviewAspectRatio(1920, 1080, 90, 270), 1e-4f)

        // Back camera (sensor 90)
        assertEquals(90, computeCaptureJpegOrientation(90, 0, 0, isFrontCamera = false))
        assertEquals(180, computeCaptureJpegOrientation(90, 90, 0, isFrontCamera = false))
        assertEquals(270, computeCaptureJpegOrientation(90, 180, 0, isFrontCamera = false))
        assertEquals(0, computeCaptureJpegOrientation(90, 270, 0, isFrontCamera = false))
        // Front camera (sensor 270)
        assertEquals(270, computeCaptureJpegOrientation(270, 0, 0, isFrontCamera = true))
        assertEquals(180, computeCaptureJpegOrientation(270, 90, 0, isFrontCamera = true))
        assertEquals(0, computeCaptureJpegOrientation(270, -1, 90, isFrontCamera = true))
        assertEquals(0, computeCaptureJpegOrientation(90, -1, 90, isFrontCamera = false))
    }

    @Test
    fun targetedColorJson_preservesInactiveFlagAndSanitizesZombiePrefs() {
        val inactive = TargetedColorConfig(isActive = false)
        val inactiveJson = targetedColorToJson(inactive)
        assertFalse(inactiveJson.optBoolean("act", true))
        val decodedInactive = jsonToTargetedColor(inactiveJson)
        assertFalse(decodedInactive.isActive)

        val sanitizedInactive = sanitizeRestoredTargetedColor(decodedInactive)
        assertFalse(sanitizedInactive.isActive)

        // Simulate legacy broken prefs JSON lacking "act" where TargetedColorConfig() was serialized as zeroed defaults
        val legacyZombieJson = JSONObject().apply {
            put("th", 0.0)
            put("ts", 0.0)
            put("tl", 0.0)
            put("dh", 0.0)
            put("ds", 0.0)
            put("dl", 0.0)
            put("col", 0)
        }
        val legacyDecoded = jsonToTargetedColor(legacyZombieJson)
        assertTrue(legacyDecoded.isActive)
        val sanitizedLegacyZombie = sanitizeRestoredTargetedColor(legacyDecoded)
        assertFalse("Zero-effect zombie targeted color must sanitize to inactive", sanitizedLegacyZombie.isActive)

        val activeSwap = TargetedColorConfig(
            targetHue = 354f,
            targetSat = 0.88f,
            targetLum = 0.42f,
            deltaHue = -74f,
            isActive = true,
            previewColorInt = 0xFFD90429.toInt()
        )
        val sanitizedRealSwap = sanitizeRestoredTargetedColor(jsonToTargetedColor(targetedColorToJson(activeSwap)))
        assertTrue(sanitizedRealSwap.isActive)
        assertEquals(-74f, sanitizedRealSwap.deltaHue, 0.5f)
    }

    @Test
    fun selectPreferredDisplayMode_picksHighestMatchingResolutionHzAnd60HzFallback() {
        val modes = listOf(
            DisplayModeCandidate(modeId = 1, physicalWidth = 1080, physicalHeight = 2400, refreshRate = 60f),
            DisplayModeCandidate(modeId = 2, physicalWidth = 1080, physicalHeight = 2400, refreshRate = 90f),
            DisplayModeCandidate(modeId = 3, physicalWidth = 1080, physicalHeight = 2400, refreshRate = 120f),
            // Higher Hz at different panel resolution must not override native 1080x2400 panel resolution
            DisplayModeCandidate(modeId = 4, physicalWidth = 720, physicalHeight = 1600, refreshRate = 144f)
        )

        val highChosen = selectPreferredDisplayMode(
            modes = modes,
            currentWidth = 1080,
            currentHeight = 2400,
            highRefreshEnabled = true
        )
        assertNotNull(highChosen)
        assertEquals(3, highChosen!!.modeId)
        assertEquals(120f, highChosen.refreshRate, 0.01f)

        val standardChosen = selectPreferredDisplayMode(
            modes = modes,
            currentWidth = 1080,
            currentHeight = 2400,
            highRefreshEnabled = false
        )
        assertNotNull(standardChosen)
        assertEquals(1, standardChosen!!.modeId)
        assertEquals(60f, standardChosen.refreshRate, 0.01f)

        // When a panel only advertises 90Hz/120Hz and standard 60Hz toggle is off, picks lowest >=59Hz
        val no60Modes = listOf(
            DisplayModeCandidate(modeId = 10, physicalWidth = 1440, physicalHeight = 3200, refreshRate = 90f),
            DisplayModeCandidate(modeId = 11, physicalWidth = 1440, physicalHeight = 3200, refreshRate = 120f)
        )
        val lowestFallback = selectPreferredDisplayMode(
            modes = no60Modes,
            currentWidth = 1440,
            currentHeight = 3200,
            highRefreshEnabled = false
        )
        assertEquals(10, lowestFallback?.modeId)

        assertNull(selectPreferredDisplayMode(emptyList(), 1080, 2400, true))
    }

    @Test
    fun studioPinchTransform_accumulatesZoomKeepsCentroidAndClampsPan() {
        val vpW = 1000f
        val vpH = 2000f

        // 1. Multi-step pinch accumulates cleanly instead of resetting to base 1f
        val (z1, p1) = computeStudioPinchTransform(
            oldZoom = 1f,
            oldPan = androidx.compose.ui.geometry.Offset.Zero,
            centroid = androidx.compose.ui.geometry.Offset(500f, 1000f),
            panDelta = androidx.compose.ui.geometry.Offset.Zero,
            zoomFactor = 1.5f,
            viewportWidth = vpW,
            viewportHeight = vpH
        )
        assertEquals(1.5f, z1, 0.001f)
        assertEquals(0f, p1.x, 0.01f)
        assertEquals(0f, p1.y, 0.01f)

        val (z2, _) = computeStudioPinchTransform(
            oldZoom = z1,
            oldPan = p1,
            centroid = androidx.compose.ui.geometry.Offset(500f, 1000f),
            panDelta = androidx.compose.ui.geometry.Offset.Zero,
            zoomFactor = 2.0f,
            viewportWidth = vpW,
            viewportHeight = vpH
        )
        assertEquals(3.0f, z2, 0.001f)

        // Clamped at maxZoom = 5f
        val (zMax, _) = computeStudioPinchTransform(
            oldZoom = z2,
            oldPan = androidx.compose.ui.geometry.Offset.Zero,
            centroid = androidx.compose.ui.geometry.Offset(500f, 1000f),
            panDelta = androidx.compose.ui.geometry.Offset.Zero,
            zoomFactor = 3.0f,
            viewportWidth = vpW,
            viewportHeight = vpH
        )
        assertEquals(5.0f, zMax, 0.001f)

        // 2. Off-center pinch centroid stays anchored in screen coordinates
        val focal = androidx.compose.ui.geometry.Offset(650f, 800f)
        val (zf, pf) = computeStudioPinchTransform(
            oldZoom = 1f,
            oldPan = androidx.compose.ui.geometry.Offset.Zero,
            centroid = focal,
            panDelta = androidx.compose.ui.geometry.Offset.Zero,
            zoomFactor = 2.0f,
            viewportWidth = vpW,
            viewportHeight = vpH
        )
        assertEquals(2.0f, zf, 0.001f)
        // Expected shift: center (500, 1000), focal rel (+150, -200) -> pan = (-150, +200)
        assertEquals(-150f, pf.x, 0.05f)
        assertEquals(200f, pf.y, 0.05f)

        // 3. Pan is clamped within scaled viewport bounds
        val (_, clampedPan) = computeStudioPinchTransform(
            oldZoom = 2.0f,
            oldPan = androidx.compose.ui.geometry.Offset.Zero,
            centroid = androidx.compose.ui.geometry.Offset(500f, 1000f),
            panDelta = androidx.compose.ui.geometry.Offset(5000f, -5000f),
            zoomFactor = 1.0f,
            viewportWidth = vpW,
            viewportHeight = vpH
        )
        assertEquals(500f, clampedPan.x, 0.01f)
        assertEquals(-1000f, clampedPan.y, 0.01f)

        // 4. Pinching back out <= 1.01f resets cleanly to 1f & Offset.Zero
        val (zReset, pReset) = computeStudioPinchTransform(
            oldZoom = 1.2f,
            oldPan = androidx.compose.ui.geometry.Offset(40f, -30f),
            centroid = androidx.compose.ui.geometry.Offset(500f, 1000f),
            panDelta = androidx.compose.ui.geometry.Offset(10f, 10f),
            zoomFactor = 0.8f,
            viewportWidth = vpW,
            viewportHeight = vpH
        )
        assertEquals(1f, zReset, 0.001f)
        assertEquals(0f, pReset.x, 0.001f)
        assertEquals(0f, pReset.y, 0.001f)
    }
}



