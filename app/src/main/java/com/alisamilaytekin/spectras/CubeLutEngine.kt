package com.alisamilaytekin.spectras

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Color as AndroidColor
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Canonical 32×32×32 3D LUT container backed by both:
 *  - [atlasBitmap]: 1024×32 horizontal strip 2D Hald/Atlas texture (32 slices of 32×32) for 60fps AGSL & GLES2 GPU shaders
 *  - [rgbTable]: flat FloatArray(32 * 32 * 32 * 3) for 100% parity full-res CPU photo export
 */
internal class CubeLutData(
    val id: String,
    val name: String,
    val rgbTable: FloatArray,
    val atlasBitmap: Bitmap
)

internal object CubeLutEngine {
    private const val TAG = "CubeLutEngine"
    const val LUT_SIZE = 32
    const val ATLAS_WIDTH = LUT_SIZE * LUT_SIZE // 1024
    const val ATLAS_HEIGHT = LUT_SIZE           // 32
    private const val CACHE_MAGIC = 0x534C5554  // "SLUT"
    private const val CACHE_VERSION = 1

    // Never-recycled 1×1 dummy bitmap + cached AGSL shader so RuntimeShader always has uLut bound without per-frame allocation
    val DUMMY_LUT_BITMAP: Bitmap by lazy {
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
            eraseColor(AndroidColor.BLACK)
        }
    }

    private var cachedDummyLutShader: BitmapShader? = null

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createAgslLutShader(lut: CubeLutData?): BitmapShader {
        val validLut = lut?.takeIf { !it.atlasBitmap.isRecycled }
        if (validLut == null) {
            cachedDummyLutShader?.let { return it }
            return BitmapShader(DUMMY_LUT_BITMAP, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
            }.also { cachedDummyLutShader = it }
        }
        return BitmapShader(validLut.atlasBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
        }
    }

    private fun getLutDir(context: Context): File =
        File(context.filesDir, "cube_luts").apply { if (!exists()) mkdirs() }

    fun loadSavedLuts(context: Context): List<CubeLutData> {
        val dir = getLutDir(context)
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".lutbin") }
            ?.sortedByDescending { it.lastModified() }
            ?: return emptyList()
        val result = ArrayList<CubeLutData>(files.size)
        for (file in files) {
            readBinaryLutFile(file)?.let { result.add(it) }
        }
        return result
    }

    fun deleteSavedLut(context: Context, lutId: String) {
        try {
            val file = File(getLutDir(context), "$lutId.lutbin")
            if (file.exists()) file.delete()
        } catch (t: Throwable) {
            SpectraLog.w(TAG, "Failed to delete LUT $lutId", t)
        }
    }

    fun importCubeFromUri(context: Context, uri: Uri): CubeLutData? {
        return try {
            val rawName = queryDisplayName(context, uri)
                ?.removeSuffix(".cube")
                ?.removeSuffix(".CUBE")
                ?.trim()
                ?.ifBlank { "Custom LUT" }
                ?: "Custom LUT"
            val parsed = context.contentResolver.openInputStream(uri)?.use { stream ->
                parseCubeStream(stream, rawName)
            } ?: return null

            val file = File(getLutDir(context), "${parsed.id}.lutbin")
            writeBinaryLutFile(file, parsed)
            parsed
        } catch (t: Throwable) {
            SpectraLog.e(TAG, "Failed to import .cube LUT", t)
            null
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: uri.lastPathSegment
        } catch (_: Throwable) {
            uri.lastPathSegment
        }
    }

    /**
     * Pure-JVM Adobe .cube parser & 32×32×32 canonical resampler (zero Bitmap allocations so
     * unit tests can verify .cube parsing & trilinear math directly on JVM).
     */
    internal fun parseCubeTableOnly(inputStream: InputStream, fallbackName: String): Pair<String, FloatArray>? {
        val reader = BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8), 32768)
        var title: String? = null
        var size3d = 0
        var size1d = 0
        val domainMin = floatArrayOf(0f, 0f, 0f)
        val domainMax = floatArrayOf(1f, 1f, 1f)

        var rawTable: FloatArray? = null
        var writeIdx = 0
        val tripleBuf = FloatArray(3)

        var line: String? = reader.readLine()
        while (line != null) {
            val trimmed = line.trim()
            if (trimmed.isNotEmpty() && !trimmed.startsWith("#")) {
                when {
                    trimmed.startsWith("TITLE", ignoreCase = true) -> {
                        val firstQuote = trimmed.indexOf('"')
                        val lastQuote = trimmed.lastIndexOf('"')
                        title = if (firstQuote >= 0 && lastQuote > firstQuote) {
                            trimmed.substring(firstQuote + 1, lastQuote).trim()
                        } else {
                            trimmed.substring(5).trim()
                        }
                    }
                    trimmed.startsWith("LUT_3D_SIZE", ignoreCase = true) -> {
                        val parts = trimmed.split(Regex("\\s+"))
                        val n = parts.getOrNull(1)?.toIntOrNull() ?: 0
                        if (n in 2..129) {
                            size3d = n
                            rawTable = FloatArray(n * n * n * 3)
                            writeIdx = 0
                        } else {
                            return null
                        }
                    }
                    trimmed.startsWith("LUT_1D_SIZE", ignoreCase = true) -> {
                        val parts = trimmed.split(Regex("\\s+"))
                        val n = parts.getOrNull(1)?.toIntOrNull() ?: 0
                        if (n in 2..8192) {
                            size1d = n
                            rawTable = FloatArray(n * 3)
                            writeIdx = 0
                        } else {
                            return null
                        }
                    }
                    trimmed.startsWith("DOMAIN_MIN", ignoreCase = true) -> {
                        if (parseThreeFloats(trimmed.substring(10), tripleBuf)) {
                            domainMin[0] = tripleBuf[0]
                            domainMin[1] = tripleBuf[1]
                            domainMin[2] = tripleBuf[2]
                        }
                    }
                    trimmed.startsWith("DOMAIN_MAX", ignoreCase = true) -> {
                        if (parseThreeFloats(trimmed.substring(10), tripleBuf)) {
                            domainMax[0] = tripleBuf[0]
                            domainMax[1] = tripleBuf[1]
                            domainMax[2] = tripleBuf[2]
                        }
                    }
                    trimmed[0].isDigit() || trimmed[0] == '-' || trimmed[0] == '+' || trimmed[0] == '.' -> {
                        val table = rawTable
                        if (table != null && writeIdx + 2 < table.size) {
                            if (parseThreeFloats(trimmed, tripleBuf)) {
                                table[writeIdx++] = tripleBuf[0]
                                table[writeIdx++] = tripleBuf[1]
                                table[writeIdx++] = tripleBuf[2]
                            }
                        }
                    }
                }
            }
            line = reader.readLine()
        }

        val src = rawTable ?: return null
        val cleanName = (title?.takeIf { it.isNotBlank() } ?: fallbackName).take(28)

        val spanR = (domainMax[0] - domainMin[0]).takeIf { kotlin.math.abs(it) > 1e-5f } ?: 1f
        val spanG = (domainMax[1] - domainMin[1]).takeIf { kotlin.math.abs(it) > 1e-5f } ?: 1f
        val spanB = (domainMax[2] - domainMin[2]).takeIf { kotlin.math.abs(it) > 1e-5f } ?: 1f

        val canonical = FloatArray(LUT_SIZE * LUT_SIZE * LUT_SIZE * 3)
        val tmp = FloatArray(3)

        if (size3d >= 2 && writeIdx >= size3d * size3d * size3d * 3) {
            for (bz in 0 until LUT_SIZE) {
                val bNorm = ((bz / (LUT_SIZE - 1f)) - domainMin[2]) / spanB
                for (gy in 0 until LUT_SIZE) {
                    val gNorm = ((gy / (LUT_SIZE - 1f)) - domainMin[1]) / spanG
                    for (rx in 0 until LUT_SIZE) {
                        val rNorm = ((rx / (LUT_SIZE - 1f)) - domainMin[0]) / spanR
                        sampleArbitrary3dTable(src, size3d, rNorm, gNorm, bNorm, tmp)
                        val dstOff = ((bz * LUT_SIZE + gy) * LUT_SIZE + rx) * 3
                        canonical[dstOff] = tmp[0].coerceIn(0f, 1f)
                        canonical[dstOff + 1] = tmp[1].coerceIn(0f, 1f)
                        canonical[dstOff + 2] = tmp[2].coerceIn(0f, 1f)
                    }
                }
            }
        } else if (size1d >= 2 && writeIdx >= size1d * 3) {
            fun sample1d(channel: Int, norm: Float): Float {
                val pos = norm.coerceIn(0f, 1f) * (size1d - 1)
                val i0 = floor(pos).toInt().coerceIn(0, size1d - 1)
                val i1 = (i0 + 1).coerceAtMost(size1d - 1)
                val f = pos - i0
                val v0 = src[i0 * 3 + channel]
                val v1 = src[i1 * 3 + channel]
                return (v0 + (v1 - v0) * f).coerceIn(0f, 1f)
            }
            for (bz in 0 until LUT_SIZE) {
                val bOut = sample1d(2, ((bz / (LUT_SIZE - 1f)) - domainMin[2]) / spanB)
                for (gy in 0 until LUT_SIZE) {
                    val gOut = sample1d(1, ((gy / (LUT_SIZE - 1f)) - domainMin[1]) / spanG)
                    for (rx in 0 until LUT_SIZE) {
                        val rOut = sample1d(0, ((rx / (LUT_SIZE - 1f)) - domainMin[0]) / spanR)
                        val dstOff = ((bz * LUT_SIZE + gy) * LUT_SIZE + rx) * 3
                        canonical[dstOff] = rOut
                        canonical[dstOff + 1] = gOut
                        canonical[dstOff + 2] = bOut
                    }
                }
            }
        } else {
            return null
        }

        return cleanName to canonical
    }

    /**
     * Parses Adobe .cube 3D (and 1D) LUT files of any size (e.g. 16, 17, 25, 32, 33, 64, 65)
     * and resamples into our canonical 32×32×32 table + 1024×32 GPU atlas bitmap.
     */
    fun parseCubeStream(inputStream: InputStream, fallbackName: String): CubeLutData? {
        val (cleanName, canonical) = parseCubeTableOnly(inputStream, fallbackName) ?: return null
        val id = "lut_${System.currentTimeMillis()}"
        val atlas = buildAtlasBitmapFromTable(canonical)
        return CubeLutData(id = id, name = cleanName, rgbTable = canonical, atlasBitmap = atlas)
    }

    private fun parseThreeFloats(s: String, out: FloatArray): Boolean {
        val len = s.length
        var i = 0
        var count = 0
        while (i < len && count < 3) {
            while (i < len && s[i] <= ' ') i++
            if (i >= len) break
            val start = i
            while (i < len && s[i] > ' ') i++
            val v = s.substring(start, i).toFloatOrNull() ?: return false
            out[count++] = v
        }
        return count == 3
    }

    internal fun sampleArbitrary3dTable(
        table: FloatArray,
        n: Int,
        rNorm: Float,
        gNorm: Float,
        bNorm: Float,
        out: FloatArray
    ) {
        val maxIdx = n - 1
        val rf = rNorm.coerceIn(0f, 1f) * maxIdx
        val gf = gNorm.coerceIn(0f, 1f) * maxIdx
        val bf = bNorm.coerceIn(0f, 1f) * maxIdx

        val r0 = floor(rf).toInt().coerceIn(0, maxIdx)
        val g0 = floor(gf).toInt().coerceIn(0, maxIdx)
        val b0 = floor(bf).toInt().coerceIn(0, maxIdx)
        val r1 = (r0 + 1).coerceAtMost(maxIdx)
        val g1 = (g0 + 1).coerceAtMost(maxIdx)
        val b1 = (b0 + 1).coerceAtMost(maxIdx)

        val dr = rf - r0
        val dg = gf - g0
        val db = bf - b0

        val n2 = n * n
        val i000 = (b0 * n2 + g0 * n + r0) * 3
        val i100 = (b0 * n2 + g0 * n + r1) * 3
        val i010 = (b0 * n2 + g1 * n + r0) * 3
        val i110 = (b0 * n2 + g1 * n + r1) * 3
        val i001 = (b1 * n2 + g0 * n + r0) * 3
        val i101 = (b1 * n2 + g0 * n + r1) * 3
        val i011 = (b1 * n2 + g1 * n + r0) * 3
        val i111 = (b1 * n2 + g1 * n + r1) * 3

        for (c in 0..2) {
            val c00 = table[i000 + c] + (table[i100 + c] - table[i000 + c]) * dr
            val c10 = table[i010 + c] + (table[i110 + c] - table[i010 + c]) * dr
            val c01 = table[i001 + c] + (table[i101 + c] - table[i001 + c]) * dr
            val c11 = table[i011 + c] + (table[i111 + c] - table[i011 + c]) * dr
            val c0 = c00 + (c10 - c00) * dg
            val c1 = c01 + (c11 - c01) * dg
            out[c] = c0 + (c1 - c0) * db
        }
    }

    private fun buildAtlasBitmapFromTable(canonical: FloatArray): Bitmap {
        val pixels = IntArray(ATLAS_WIDTH * ATLAS_HEIGHT)
        for (bz in 0 until LUT_SIZE) {
            val sliceX = bz * LUT_SIZE
            for (gy in 0 until LUT_SIZE) {
                val rowOff = gy * ATLAS_WIDTH + sliceX
                for (rx in 0 until LUT_SIZE) {
                    val srcOff = ((bz * LUT_SIZE + gy) * LUT_SIZE + rx) * 3
                    val ri = (canonical[srcOff] * 255f).roundToInt().coerceIn(0, 255)
                    val gi = (canonical[srcOff + 1] * 255f).roundToInt().coerceIn(0, 255)
                    val bi = (canonical[srcOff + 2] * 255f).roundToInt().coerceIn(0, 255)
                    pixels[rowOff + rx] = -0x1000000 or (ri shl 16) or (gi shl 8) or bi
                }
            }
        }
        return Bitmap.createBitmap(pixels, ATLAS_WIDTH, ATLAS_HEIGHT, Bitmap.Config.ARGB_8888)
    }

    private fun writeBinaryLutFile(file: File, lut: CubeLutData) {
        DataOutputStream(BufferedOutputStream(FileOutputStream(file))).use { out ->
            out.writeInt(CACHE_MAGIC)
            out.writeInt(CACHE_VERSION)
            out.writeUTF(lut.id)
            out.writeUTF(lut.name)
            val table = lut.rgbTable
            out.writeInt(table.size)
            for (v in table) {
                out.writeShort((v.coerceIn(0f, 1f) * 65535f).roundToInt())
            }
        }
    }

    private fun readBinaryLutFile(file: File): CubeLutData? {
        return try {
            DataInputStream(FileInputStream(file).buffered()).use { inp ->
                val magic = inp.readInt()
                val ver = inp.readInt()
                if (magic != CACHE_MAGIC || ver != CACHE_VERSION) return null
                val id = inp.readUTF()
                val name = inp.readUTF()
                val len = inp.readInt()
                if (len != LUT_SIZE * LUT_SIZE * LUT_SIZE * 3) return null
                val table = FloatArray(len)
                val inv = 1f / 65535f
                for (i in 0 until len) {
                    table[i] = (inp.readUnsignedShort() * inv).coerceIn(0f, 1f)
                }
                CubeLutData(
                    id = id,
                    name = name,
                    rgbTable = table,
                    atlasBitmap = buildAtlasBitmapFromTable(table)
                )
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Corrupt LUT cache ${file.name}", t)
            null
        }
    }

    /**
     * Fast CPU trilinear lookup on canonical 32×32×32 table for full-resolution photo export.
     */
    fun sampleTrilinearCpu(
        lut: CubeLutData,
        r: Float,
        g: Float,
        b: Float,
        intensity: Float,
        outRgb: FloatArray
    ) {
        val mix = intensity.coerceIn(0f, 1f)
        if (mix <= 0.002f) {
            outRgb[0] = r
            outRgb[1] = g
            outRgb[2] = b
            return
        }
        sampleArbitrary3dTable(lut.rgbTable, LUT_SIZE, r, g, b, outRgb)
        if (mix < 0.998f) {
            outRgb[0] = (r + (outRgb[0] - r) * mix).coerceIn(0f, 1f)
            outRgb[1] = (g + (outRgb[1] - g) * mix).coerceIn(0f, 1f)
            outRgb[2] = (b + (outRgb[2] - b) * mix).coerceIn(0f, 1f)
        }
    }

    /**
     * Exports any SpectraS PhotoEditConfig (WB, Exposure, Contrast, Sat, LookGrade, IR Swap,
     * 12-band HSL, 2D Color Table / Color Pop, and active LUT) as a standard 33×33×33 .cube file
     * ready for DaVinci Resolve, Premiere Pro, Final Cut Pro, Lightroom, and CapCut Desktop.
     */
    fun exportGradeAsCube(
        context: Context,
        title: String,
        config: PhotoEditConfig,
        activeLut: CubeLutData? = null,
        lutIntensity: Float = 1f,
        shareAfterSave: Boolean = true
    ): Uri? {
        return try {
            val n = 33
            val w = n * n // 1089
            val h = n     // 33
            val identityPixels = IntArray(w * h)
            for (bz in 0 until n) {
                val bi = (bz * 255f / (n - 1f)).roundToInt().coerceIn(0, 255)
                for (gy in 0 until n) {
                    val gi = (gy * 255f / (n - 1f)).roundToInt().coerceIn(0, 255)
                    val rowOff = gy * w + bz * n
                    for (rx in 0 until n) {
                        val ri = (rx * 255f / (n - 1f)).roundToInt().coerceIn(0, 255)
                        identityPixels[rowOff + rx] = -0x1000000 or (ri shl 16) or (gi shl 8) or bi
                    }
                }
            }
            val identityBmp = Bitmap.createBitmap(identityPixels, w, h, Bitmap.Config.ARGB_8888)
            // Exclude spatial-only clarity/sharpness/vignette/grain/halation when baking pure color 3D LUT
            val pureColorConfig = config.copy(
                lookGrade = config.lookGrade.copy(
                    clarity = 0f,
                    sharpness = 0f,
                    halation = 0f,
                    grain = 0f,
                    vignette = 0f,
                    dateStampEnabled = false
                )
            )
            val gradedBmp = applyFullPhotoEditToBitmap(
                source = identityBmp,
                config = pureColorConfig,
                activeLut = activeLut,
                lutIntensity = lutIntensity
            )
            val gradedPixels = IntArray(w * h)
            gradedBmp.getPixels(gradedPixels, 0, w, 0, 0, w, h)
            if (gradedBmp !== identityBmp) gradedBmp.recycle()
            identityBmp.recycle()

            val safeTitle = title.trim().ifBlank { "SpectraS_Look" }
                .replace(Regex("[^A-Za-z0-9_\\- ]"), "")
                .trim()
                .replace(' ', '_')
                .ifBlank { "SpectraS_Look" }
            val fileName = "${safeTitle}.cube"

            fun writeCubeContent(os: OutputStream) {
                os.bufferedWriter(Charsets.UTF_8).use { bw ->
                    bw.write("# Generated by SpectraS Studio\n")
                    bw.write("TITLE \"${title.replace("\"", "'")}\"\n")
                    bw.write("DOMAIN_MIN 0.0 0.0 0.0\n")
                    bw.write("DOMAIN_MAX 1.0 1.0 1.0\n")
                    bw.write("LUT_3D_SIZE $n\n")
                    val inv255 = 1f / 255f
                    for (bz in 0 until n) {
                        for (gy in 0 until n) {
                            val rowOff = gy * w + bz * n
                            for (rx in 0 until n) {
                                val px = gradedPixels[rowOff + rx]
                                val rf = ((px ushr 16) and 0xFF) * inv255
                                val gf = ((px ushr 8) and 0xFF) * inv255
                                val bf = (px and 0xFF) * inv255
                                bw.write(
                                    String.format(
                                        Locale.US,
                                        "%.6f %.6f %.6f\n",
                                        rf,
                                        gf,
                                        bf
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Always write a shareable copy via FileProvider + save into Downloads/SpectraS on API 29+
            val shareDir = File(context.cacheDir, "exported_luts").apply { if (!exists()) mkdirs() }
            val shareFile = File(shareDir, fileName)
            FileOutputStream(shareFile).use { writeCubeContent(it) }
            val providerUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                shareFile
            )

            var downloadsUri: Uri? = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                        put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/SpectraS")
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val inserted = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    if (inserted != null) {
                        resolver.openOutputStream(inserted)?.use { writeCubeContent(it) }
                        val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                        resolver.update(inserted, done, null, null)
                        downloadsUri = inserted
                    }
                } catch (t: Throwable) {
                    SpectraLog.w(TAG, "MediaStore.Downloads write skipped, using FileProvider URI", t)
                }
            }

            if (shareAfterSave) {
                try {
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/octet-stream"
                        putExtra(Intent.EXTRA_STREAM, providerUri)
                        putExtra(Intent.EXTRA_SUBJECT, fileName)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(sendIntent, fileName).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                } catch (t: Throwable) {
                    SpectraLog.w(TAG, "Share .cube chooser failed", t)
                }
            }
            downloadsUri ?: providerUri
        } catch (t: Throwable) {
            SpectraLog.e(TAG, "Failed to export .cube LUT", t)
            null
        }
    }
}
