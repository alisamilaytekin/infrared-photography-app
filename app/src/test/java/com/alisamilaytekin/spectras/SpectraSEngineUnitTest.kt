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
            ProcessZeroEngine.NR_MINIMAL,
            ProcessZeroEngine.resolveNoiseReductionMode(
                intArrayOf(ProcessZeroEngine.NR_OFF, ProcessZeroEngine.NR_FAST, ProcessZeroEngine.NR_MINIMAL)
            )
        )
        assertEquals(
            ProcessZeroEngine.NR_FAST,
            ProcessZeroEngine.resolveNoiseReductionMode(intArrayOf(ProcessZeroEngine.NR_OFF, ProcessZeroEngine.NR_FAST))
        )
        assertEquals(
            ProcessZeroEngine.NR_OFF,
            ProcessZeroEngine.resolveNoiseReductionMode(intArrayOf(ProcessZeroEngine.NR_OFF))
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
}



