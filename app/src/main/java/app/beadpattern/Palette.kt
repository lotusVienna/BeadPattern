package app.beadpattern

import android.content.Context
import java.io.File
import kotlin.math.pow

object ColorMath {
    private fun lin(c: Int): Double {
        val v = c / 255.0
        return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    private fun f(t: Double): Double =
        if (t > 216.0 / 24389.0) Math.cbrt(t) else (24389.0 / 27.0 * t + 16.0) / 116.0

    /** sRGB(0..255) -> CIE Lab (D65) */
    fun rgbToLab(r: Int, g: Int, b: Int): FloatArray {
        val lr = lin(r)
        val lg = lin(g)
        val lb = lin(b)
        val x = (0.4124564 * lr + 0.3575761 * lg + 0.1804375 * lb) / 0.95047
        val y = 0.2126729 * lr + 0.7151522 * lg + 0.0721750 * lb
        val z = (0.0193339 * lr + 0.1191920 * lg + 0.9503041 * lb) / 1.08883
        val fx = f(x)
        val fy = f(y)
        val fz = f(z)
        return floatArrayOf(
            (116.0 * fy - 16.0).toFloat(),
            (500.0 * (fx - fy)).toFloat(),
            (200.0 * (fy - fz)).toFloat()
        )
    }

    fun argbToLab(argb: Int): FloatArray =
        rgbToLab((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF)

    /** 浅色底上用黑字，深色底上用白字 */
    fun isLight(argb: Int): Boolean {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return 0.299 * r + 0.587 * g + 0.114 * b > 150.0
    }
}

class BeadColor(val code: String, val name: String, val argb: Int) {
    val lab: FloatArray = ColorMath.argbToLab(argb)

    /** 名称与色号相同时只显示一次，例如 MARD 的 "A10" */
    val label: String get() = if (name == code) code else "$code $name"
}

/** 内置色板：MARD 221 色（见 MardPalette.kt）。 */
object DefaultPalette {
    val colors: List<BeadColor> by lazy { PaletteStore.parse(MARD_CSV) }
}

/**
 * 自定义色板：每行 `色号,名称,#RRGGBB`（名称可省略，即 `色号,#RRGGBB`）。
 * 分隔符支持逗号、分号、制表符；无法解析出颜色的行（例如表头）会被跳过。
 */
object PaletteStore {
    private const val FILE = "palette.csv"

    fun load(context: Context): List<BeadColor> {
        val f = File(context.filesDir, FILE)
        if (f.exists()) {
            val parsed = runCatching { parse(f.readText()) }.getOrNull()
            if (parsed != null && parsed.size >= 2) return parsed
        }
        return DefaultPalette.colors
    }

    fun parse(text: String): List<BeadColor> {
        val out = ArrayList<BeadColor>()
        for (raw in text.lineSequence()) {
            val line = raw.trim().trimStart('﻿')
            if (line.isEmpty() || line.startsWith("//") || line.startsWith("#")) continue
            val parts = line.split(',', ';', '\t').map { it.trim() }
            if (parts.size < 2) continue
            val rgb = parseHex(parts.last()) ?: continue
            val code = parts[0]
            val name = if (parts.size >= 3) parts[1] else code
            if (code.isEmpty()) continue
            out.add(BeadColor(code, name, 0xFF000000.toInt() or rgb))
        }
        return out
    }

    private fun parseHex(s: String): Int? {
        val h = s.trim().removePrefix("#")
        if (h.length != 6) return null
        return h.toIntOrNull(16)
    }

    fun save(context: Context, text: String) {
        File(context.filesDir, FILE).writeText(text)
    }

    fun reset(context: Context) {
        File(context.filesDir, FILE).delete()
    }
}
