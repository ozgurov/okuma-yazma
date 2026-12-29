package com.okumayazma.app

import android.graphics.PathMeasure
import androidx.compose.ui.geometry.Offset
import androidx.core.graphics.PathParser
import kotlin.math.ceil

// 100 x 120 writing grid. Cap line 20, x-height 45, baseline 90.
// Each M starts a separate pen stroke, including dots and accents.
private val scripts = buildMap {
    val oval = "M69 67 C69 37 31 37 31 67 C31 98 69 98 69 67"
    val ring = "M50 20 C10 20 10 90 50 90 C90 90 90 20 50 20"
    val dots = " M39 9 v1 M61 9 v1"
    val lowDots = " M39 31 v1 M61 31 v1"
    val tail = " M50 91 l-5 8 q15 1 2 10"
    val stem = "M50 20 V90"
    put("A","M50 20 L21 90 M50 20 L79 90 M32 64 H68")
    put("a","M69 54 C55 34 30 45 30 68 C30 91 55 99 69 81 M69 45 V90")
    put("B","M26 20 V90 M26 20 H51 C81 20 81 53 51 53 H26 M26 53 H54 C86 53 86 90 54 90 H26")
    put("b","M31 20 V90 M31 55 C46 34 70 45 70 67 C70 91 46 99 31 81")
    put("C","M76 31 C59 8 22 20 22 55 C22 90 59 102 76 79")
    put("c","M68 51 C52 37 31 46 31 67 C31 88 52 98 68 84")
    put("Ç",getValue("C")+tail)
    put("ç",getValue("c")+tail)
    put("D","M25 20 V90 M25 20 H43 C88 20 88 90 43 90 H25")
    put("d","M69 55 C54 34 30 45 30 67 C30 91 54 99 69 81 M69 20 V90")
    put("E","M27 20 V90 M27 20 H75 M27 54 H67 M27 90 H75")
    put("e","M30 66 H70 C70 36 30 37 30 67 C30 91 54 96 69 83")
    put("F","M27 20 V90 M27 20 H75 M27 54 H67")
    put("f","M66 24 Q45 12 45 37 V90 M30 47 H62")
    put("G","M76 31 C59 8 22 20 22 55 C22 89 55 100 76 80 M76 80 V59 H53")
    put("g","M69 54 C55 34 30 45 30 67 C30 89 55 97 69 79 M69 45 V91 Q68 116 34 104")
    put("Ğ",getValue("G")+" M38 6 Q50 17 62 6")
    put("ğ",getValue("g")+" M37 26 Q50 41 63 26")
    put("H","M24 20 V90 M76 20 V90 M24 55 H76")
    put("h","M31 20 V90 M31 60 C34 40 69 37 69 61 V90")
    put("I",stem)
    put("ı","M50 45 V90")
    put("İ",stem+" M50 7 v1")
    put("i","M50 45 V90 M50 29 v1")
    put("J","M69 20 V69 C69 98 29 98 29 72")
    put("j","M56 45 V96 Q56 112 37 107 M56 29 v1")
    put("K","M25 20 V90 M75 20 L25 61 M46 44 L77 90")
    put("k","M32 20 V90 M68 45 L32 73 M47 61 L70 90")
    put("L","M27 20 V90 H75")
    put("l",stem)
    put("M","M19 90 V20 L50 65 L81 20 V90")
    put("m","M18 45 V90 M18 59 C20 40 50 39 50 60 V90 M50 59 C52 40 82 39 82 60 V90")
    put("N","M23 90 V20 L77 90 V20")
    put("n","M31 45 V90 M31 60 C34 40 69 37 69 61 V90")
    put("O",ring)
    put("o",oval)
    put("Ö",ring+dots)
    put("ö",oval+lowDots)
    put("P","M26 20 V90 M26 20 H54 C85 20 85 58 54 58 H26")
    put("p","M31 45 V108 M31 55 C46 34 70 45 70 67 C70 91 46 99 31 81")
    put("R",getValue("P")+" M49 58 L77 90")
    put("r","M37 45 V90 M37 63 Q43 43 65 46")
    put("S","M73 30 C58 11 26 20 26 37 C26 59 75 49 75 72 C75 92 40 97 23 80")
    put("s","M66 51 C54 39 34 46 34 56 C34 70 67 64 67 79 C67 91 44 95 32 84")
    put("Ş",getValue("S")+tail)
    put("ş",getValue("s")+tail)
    put("T",stem+" M20 20 H80")
    put("t","M45 27 V78 Q45 94 63 88 M30 46 H62")
    put("U","M23 20 V64 C23 99 77 99 77 64 V20")
    put("u","M31 45 V74 C31 95 62 96 69 76 M69 45 V90")
    put("Ü",getValue("U")+dots)
    put("ü",getValue("u")+lowDots)
    put("V","M20 20 L50 90 L80 20")
    put("v","M29 45 L50 90 L71 45")
    put("Y","M20 20 L50 55 M80 20 L50 55 V90")
    put("y","M29 45 L50 89 M71 45 L46 98 Q41 110 29 107")
    put("Z","M23 20 H77 L23 90 H77")
    put("z","M32 45 H68 L32 90 H68")
}

internal fun strokes(letter: String): List<List<Offset>> {
    val path = requireNotNull(PathParser.createPathFromPathData(scripts.getValue(letter)))
    val measure = PathMeasure(path, false)
    val pos = FloatArray(2)
    return buildList {
        do {
            val length = measure.length
            if (length <= 0f) continue
            val count = ceil(length / 1.5f).toInt()
            add(List(count + 1) { index ->
                check(measure.getPosTan(length * (index.toFloat() / count), pos, null))
                Offset(pos[0], pos[1])
            })
        } while (measure.nextContour())
    }
}
