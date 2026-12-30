package app.grindquest.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** A small grid of palette letters that becomes a picture. All of Trail's art is made with it. */
internal class Pixels(val w: Int, val h: Int) {
    private val cells = CharArray(w * h) { CLEAR }

    operator fun get(x: Int, y: Int) = cells[y * w + x]

    fun set(x: Int, y: Int, c: Char) {
        if (c != CLEAR && x in 0 until w && y in 0 until h) cells[y * w + x] = c
    }

    fun rect(x: Int, y: Int, a: Int, b: Int, c: Char) {
        for (j in 0 until b) for (i in 0 until a) set(x + i, y + j, c)
    }

    fun sprite(x: Int, y: Int, art: List<String>) = art.forEachIndexed { j, row -> row.forEachIndexed { i, c -> set(x + i, y + j, c) } }

    fun picture(): ImageBitmap {
        val image = ImageBitmap(w, h)
        val canvas = Canvas(image)
        val paint = Paint().apply { isAntiAlias = false }
        for (y in 0 until h) {
            var x = 0
            while (x < w) {
                val c = this[x, y]
                var end = x
                while (end < w && this[end, y] == c) end++
                if (c != CLEAR) {
                    paint.color = PALETTE.getValue(c)
                    canvas.drawRect(Rect(x.toFloat(), y.toFloat(), end.toFloat(), y + 1f), paint)
                }
                x = end
            }
        }
        return image
    }

    companion object {
        const val CLEAR = '.'
        fun of(art: List<String>) = Pixels(art.maxOf { it.length }, art.size).apply { sprite(0, 0, art) }.picture()
    }
}

/** Every art pixel becomes a whole number of screen pixels, so nothing is ever blurred. */
internal fun DrawScope.pixels(image: ImageBitmap, x: Int, y: Int, scale: Int) = drawImage(
    image, dstOffset = IntOffset(x, y), dstSize = IntSize(image.width * scale, image.height * scale), filterQuality = FilterQuality.None,
)

internal val PALETTE: Map<Char, Color> = mapOf(
    'k' to 0xFF1C2333, 'w' to 0xFFFFFFFF, 'r' to 0xFFE23A34, 's' to 0xFFF0B487, 'h' to 0xFF63391F, 'b' to 0xFF2F4F8F,
    'p' to 0xFF9A6A35, 'P' to 0xFF6F4A22, 't' to 0xFF4A546E, 'o' to 0xFF7A4A24, 'u' to 0xFF4FB3E8, 'U' to 0xFF2D8AC4,
    'y' to 0xFFFFD666, 'Y' to 0xFFF0A93A, 'g' to 0xFF58B368, 'G' to 0xFF3B8C55, 'd' to 0xFF2A6A47, 'S' to 0xFF79CBEE,
    'T' to 0xFFA3DEF3, 'V' to 0xFFD0F0F5, 'c' to 0xFFFFFFFF, 'm' to 0xFF8B93A8, 'n' to 0xFF6B7389, 'N' to 0xFF565E75,
    'i' to 0xFFF4F8FB, 'I' to 0xFFCFDCE8, 'e' to 0xFFF0DCA4, 'E' to 0xFFD9BD78, '1' to 0xFF274B6D, '2' to 0xFF35638A,
    '3' to 0xFF5B86A4, 'l' to 0xFFC9CED8, 'f' to 0xFFFF8C3A,
).mapValues { Color(it.value) }

internal object Art {
    private val body = listOf(
        "....kkkkkk....", "...khhhhhhk...", "..khhhhhhhhk..", "..khhhssssk...", "..khhsskssk...", "..khhsssssk...",
        "...krrrrrrk...", ".kkrrrrrrrk...", "kpprrkbbbbk...", "kpppkbbbbbbk..", "kpPpkbbbbkssk.", "kpPpkbbbbbkk..", "kpppkbbbbbk...",
        ".kkkttttttk...",
    )
    private val legs = listOf(
        listOf("...kttkkttk...", "...kttk.kttk..", "..kook..kook..", "..kkkk..kkkk.."),
        listOf("..kttk.kttk...", ".kttk...kttk..", "kook.....kook.", "kkkk.....kkkk."),
        listOf("....kttttk....", "....kttttk....", "....kookook...", "....kkkkkkk..."),
    )

    /** Standing, stride, legs together. */
    val hiker by lazy { legs.map { Pixels.of(body + it) } }
    val water = listOf(
        "....kkkk....", "....kwwk....", "....kwwk....", "...kwwwwk...", "..kwwwwwwk..", ".kwwwwwwwwk.",
        ".kwwwwwwwwk.", ".kwwwwwwwwk.", ".kwwwwwwwwk.", "..kwwwwwwk..", "...kkkkkk...",
    )
    val steps by lazy {
        Pixels.of(listOf("..kkkkk.....", "..kpppk.....", "..kpppk.....", "..kpppkk....", "..kpppprkk..", "..kppppppkk.", "..kppppppppk", "..kppppppppk", "..kkkkkkkkkk", "..kPPPPPPPPk", "..kkkkkkkkkk"))
    }
    val sleep by lazy {
        Pixels.of(listOf("....kkkk....", "..kkyyk.....", ".kyyyk......", ".kyyk.......", "kyyyk.......", "kyyyk.......", "kyyyyk...kk.", ".kyyyykkkyk.", ".kYyyyyyyyk.", "..kkYYYYkk..", "....kkkk...."))
    }
    val tub by lazy {
        Pixels.of(listOf(".kkkkkkkkkk.", ".kllllllllk.", ".kkkkkkkkkk.", "..kwwwwwwk..", "..krrrrrrk..", "..krwrwwrk..", "..krwwrwrk..", "..krrrrrrk..", "..kwwwwwlk..", "..kkkkkkkk.."))
    }
    val capsule by lazy {
        Pixels.of(listOf("............", ".......kkkk.", "......kwwwwk", ".....kwwwwwk", "....krwwwwwk", "...krrrwwwk.", "..krrrrrwk..", ".krrrrrrk...", ".krrrrrk....", ".krrrrk.....", "..kkkk......"))
    }
    /** A bowl of soup. */
    val food by lazy {
        Pixels.of(listOf("...l...l....", "..l...l.....", "...l...l....", "............", "kkkkkkkkkkkk", "kffgffyfgffk", ".kwwwwwwwwk.", ".krrrrrrrrk.", ".kwwwwwwwlk.", "..kwwwwwlk..", "...kkkkkk..."))
    }
    val basket = listOf("...kkkkkk...", "..k......k..", ".k........k.", "kkkkkkkkkkkk", "kpPppPppPppk", "kPppPppPppPk", "kppPppPppPpk", "kpPppPppPppk", "kkkkkkkkkkkk")
    val tick by lazy { Pixels.of(listOf(".......dd", "......ddd", ".....ddd.", "dd..ddd..", "ddd.dd...", ".ddddd...", "..ddd....", "...d.....")) }
    val pine = listOf("....d....", "...ddd...", "...dGd...", "..ddGdd..", "..dGGdd..", ".ddGGddd.", "...ddd...", "..dGGdd..", ".ddGGddd.", "ddGGGdddd", "....P....", "....P....")
    fun flag(c: Char) = listOf("kk....", "kcccck", "kccck.", "kcccck", "kkkkkk", "k.....", "k.....", "k.....").map { it.replace('c', c) }
    val flagDone by lazy { Pixels.of(flag('r')) }
    val flagAhead by lazy { Pixels.of(flag('w')) }
    val flagGrey by lazy { Pixels.of(flag('l')) }
    val tent = listOf(
        ".........k.........", "........kwk........", ".......kwwlk.......", "......kwwwllk......", ".....kwwwwlllk.....", "....kwwwkkllllk....",
        "...kwwwkNNklllk....", "..kwwwkNNNNkllllk..", ".kwwwkNNNNNNkllllk.", "kwwwkNNNNNNNNkllllk", "kkkkkkkkkkkkkkkkkkk",
    )

    /** The hiker sitting down, for a rest between sets. */
    val sit by lazy {
        Pixels.of(listOf(
            "....kkkkkk....", "...khhhhhhk...", "..khhhhhhhhk..", "..khhhssssk...", "..khhsskssk...", "..khhsssssk...", "...krrrrrrk...", "..krrrrrrrk...",
            "..krkbbbbk....", "...kbbbbbkkk..", "...kbbbbkssk..", "...kbbbbbkkkk.", "...ktttttttttk", "...kttttttkttk", "...kkkkkkkook.", ".........kkkk.",
        ))
    }
    private val embers = listOf(".PkkkkkkP..", "PP.kPPk.PP.")
    val fire by lazy {
        listOf(
            listOf(".....f.....", "....ff.....", "...fff.f...", "...fyff....", "..ffyyff...", "..fyyyyf...", "..fyywyf...", "...fyyf...."),
            listOf("...........", ".....ff....", "..f..fff...", "....ffyf...", "...ffyyff..", "...fyyyyf..", "...fywyyf..", "....fyyf..."),
        ).map { Pixels.of(it + embers) }
    }

    /** A loaded bar. The plates have the colours and sizes that they have in a gym. */
    fun barbell(side: List<Double>): ImageBitmap {
        val art = Pixels(80, 18)
        art.rect(0, 8, 80, 2, 'n')
        art.rect(0, 8, 80, 1, 'l')
        for (x in listOf(21, 57)) art.rect(x, 6, 2, 6, 'n')
        side.take(6).forEachIndexed { i, kg ->
            val (tall, colour) = when (kg) {
                25.0 -> 18 to 'r'
                20.0 -> 16 to 'b'
                15.0 -> 14 to 'y'
                10.0 -> 12 to 'g'
                5.0 -> 10 to 'w'
                2.5 -> 8 to 'r'
                else -> 6 to 'l'
            }
            for (x in listOf(17 - 3 * i, 59 + 3 * i)) {
                art.rect(x, 9 - tall / 2, 4, tall, 'k')
                art.rect(x + 1, 10 - tall / 2, 2, tall - 2, colour)
            }
        }
        return art.picture()
    }

    /** The flask in eleven levels, 0 to 10. [dark] is for black screens: a light outline, an unlit inside. */
    fun flask(level: Int, dark: Boolean = false): ImageBitmap {
        val art = Pixels(12, 11).apply { sprite(0, 0, water) }
        val inside = (9 downTo 4).flatMap { y -> (0 until 12).filter { art[it, y] == 'w' }.map { it to y } }
        val filled = inside.size * level.coerceIn(0, 10) / 10
        val shown = Pixels(12, 11)
        for (y in 0 until 11) for (x in 0 until 12) when (art[x, y]) {
            'k' -> shown.set(x, y, if (dark) 'l' else 'k')
            'w' -> shown.set(x, y, if (dark) '1' else 'w')
        }
        inside.take(filled).forEach { (x, y) -> shown.set(x, y, if (y == 9 && x > 6 || y == 8 && x > 8) 'U' else 'u') }
        if (filled > inside.size / 3) shown.set(4, 7, 'w')
        return shown.picture()
    }
}

private fun Pixels.cloud(x: Int, y: Int) {
    rect(x + 3, y, 6, 1, 'c')
    rect(x + 1, y + 1, 11, 1, 'c')
    rect(x, y + 2, 15, 2, 'c')
}

private fun Pixels.mountain(cx: Int, top: Int, base: Int, l: Double, r: Double, snow: Int) {
    for (y in top..base) {
        val d = y - top
        val jag = Math.floorMod(y * 7, 3) - 1
        val from = (cx - d * l + jag * .6).roundToInt()
        val to = (cx + d * r - jag * .6).roundToInt()
        val mid = cx + (d * .18).roundToInt() + (y shr 1) % 2
        for (x in from..to) {
            val white = d < snow - Math.floorMod(x * 5 + 3, 4)
            set(x, y, if (x < mid) (if (white) 'i' else 'm') else (if (white) 'I' else 'n'))
        }
    }
}

/** Today's mountain: a picture [w] cells wide and the trail on it, in the order it is climbed. */
internal class Mountain(val w: Int) {
    private val shift = (w - 90) / 2
    private val turns = listOf(8 to 69, 34 to 65, 58 to 59, 73 to 53, 50 to 47, 40 to 42, 52 to 38, 64 to 34, 57 to 30, 60 to 26)
        .map { (x, y) -> (x + shift).toDouble() to y.toDouble() }
    private val lengths = turns.zipWithNext { a, b -> hypot(b.first - a.first, b.second - a.second) }

    /** Cells of the trail that nothing stands in front of, with how far up the climb each one is. */
    val trail: List<Triple<Int, Int, Float>>
    val picture: ImageBitmap

    init {
        val art = Pixels(w, HEIGHT)
        val climb = HashMap<Int, Float>()
        fun step(q: Double, wide: Int) {
            val (x, y) = at(q)
            for (j in 0 until 2) for (i in 0 until wide) {
                val cx = x.roundToInt() + i
                val cy = y.roundToInt() + j
                if (cx in 0 until w && cy < HEIGHT) {
                    art.set(cx, cy, 'e')
                    climb.putIfAbsent(cy * w + cx, q.toFloat())
                }
            }
        }
        art.rect(0, 0, w, 26, 'S')
        art.rect(0, 26, w, 16, 'T')
        art.rect(0, 42, w, HEIGHT - 42, 'V')
        art.cloud(shift + 3, 38)
        art.cloud(shift + 74, 30)
        art.mountain(shift + 14, 44, 72, 1.1, 1.2, 5)
        art.mountain(shift + 60, 25, 72, 1.2, 1.05, 11)
        for (i in 0..500) at(i / 500.0).let { (_, y) -> step(i / 500.0, if (y > 55) 3 else 2) }
        for (x in 0 until w) {
            val a = x - shift
            val top = 66 + (2.2 * sin(a / 9.0) + 1.2 * sin(a / 4.0)).roundToInt()
            for (y in top until HEIGHT) {
                art.set(x, y, if (y < top + 2) 'g' else 'G')
                climb.remove(y * w + x)
            }
            if (Math.floorMod(a, 11) == 4) art.rect(x, top + 4, 2, 1, 'd')
        }
        for (i in 0..120) step(i / 500.0, 3)
        listOf(2 to 56, 78 to 55, 70 to 59, 84 to 60, -14 to 57, 97 to 57).forEach { (x, y) ->
            Art.pine.forEachIndexed { j, row -> row.forEachIndexed { i, c ->
                if (c != Pixels.CLEAR && x + shift + i in 0 until w) {
                    art.set(x + shift + i, y + j, c)
                    climb.remove((y + j) * w + x + shift + i)
                }
            } }
        }
        art.sprite(shift + 60, 17, Art.flag('r'))
        trail = climb.map { (cell, q) -> Triple(cell % w, cell / w, q) }
        picture = art.picture()
    }

    fun at(part: Double): Pair<Double, Double> {
        var left = part.coerceIn(0.0, 1.0) * lengths.sum()
        lengths.forEachIndexed { i, length ->
            if (left <= length) {
                val t = left / length
                return turns[i].first + (turns[i + 1].first - turns[i].first) * t to turns[i].second + (turns[i + 1].second - turns[i].second) * t
            }
            left -= length
        }
        return turns.last()
    }

    companion object {
        const val HEIGHT = 80
        /** Row of the scene where a panel may start to cover it. */
        const val GROUND = 73
    }
}

/** The week as one trail, with a flag for each day. */
internal class WeekScene(val w: Int) {
    val picture: ImageBitmap
    fun ground(x: Int): Int = 43 - (x / w.toDouble() * 14 + 3 * sin(x / 15.0) + 1.5 * sin(x / 6.0)).roundToInt()
    fun flagAt(day: Int): Int = (w * (0.072 + day * 0.14)).roundToInt()

    init {
        val art = Pixels(w, HEIGHT)
        art.rect(0, 0, w, 18, 'S')
        art.rect(0, 18, w, 14, 'T')
        art.rect(0, 32, w, HEIGHT - 32, 'V')
        art.cloud(w * 92 / 250, 7)
        art.cloud(w * 130 / 250, 16)
        art.mountain(w * 40 / 250, 24, 56, 1.4, 1.3, 5)
        art.mountain(w * 104 / 250, 20, 56, 1.3, 1.4, 6)
        art.mountain(w * 212 / 250, 15, 56, 1.4, 1.5, 8)
        for (x in 0 until w) {
            val top = ground(x)
            art.rect(x, top, 1, 2, 'e')
            art.rect(x, top + 2, 1, 2, 'g')
            art.rect(x, top + 4, 1, 40, 'G')
        }
        listOf(2, 34, 70, 106, 176, 208, 240).map { it * w / 250 }.forEach { art.sprite(it, ground(it + 4) - 11, Art.pine) }
        picture = art.picture()
    }

    companion object { const val HEIGHT = 56 }
}

/** Night at camp, for the sleep screen. */
internal fun nightCamp(w: Int): ImageBitmap {
    val art = Pixels(w, 56)
    art.rect(0, 0, w, 20, '1')
    art.rect(0, 20, w, 14, '2')
    art.rect(0, 34, w, 10, '3')
    val moon = w * 3 / 5
    for (i in 0 until w / 9) {
        val (x, y) = Math.floorMod(i * 37 + 6, w) to Math.floorMod(i * 13 + 5, 24)
        // Stars stay clear of the title, the date and the moon.
        if ((y < 8 || x in w / 4..w * 3 / 4) && abs(x - moon) > 8) art.set(x, y, 'w')
    }
    for (y in -6..6) for (x in -6..6) if (x * x + y * y <= 38 && (x - 4) * (x - 4) + (y + 2) * (y + 2) > 30) art.set(moon + x, 15 + y, 'y')
    for (x in 0 until w) {
        val top = 34 - (6 * abs(sin(x / 13.0 + .6)) + 3 * abs(sin(x / 5.0))).roundToInt()
        art.rect(x, top, 1, 30, 'N')
        val grass = 44 + (1.4 * sin(x / 8.0)).roundToInt()
        art.rect(x, grass, 1, 1, 'G')
        art.rect(x, grass + 1, 1, 14, 'd')
    }
    val tent = max(4, w / 2 - 10)
    art.sprite(tent, 35, Art.tent)
    listOf(tent - 20, tent + 27, tent + 36, tent - 34, tent + 60).forEach { art.sprite(it, 34 + Math.floorMod(it, 3), Art.pine) }
    return art.picture()
}

/** Lunch in a meadow under the mountains, for the food screens. */
internal fun meadow(w: Int, wide: Boolean): ImageBitmap {
    val art = Pixels(w, MEADOW)
    art.rect(0, 0, w, 18, 'S')
    art.rect(0, 18, w, 14, 'T')
    art.rect(0, 32, w, MEADOW - 32, 'V')
    val middle = if (wide) w * 2 / 3 else w * 3 / 5
    if (wide) art.cloud(w / 3, 18) else art.cloud(middle - 8, 17)
    art.mountain(middle - 46, 25, 50, 1.5, 1.4, 6)
    art.mountain(middle + 26, 22, 50, 1.3, 1.5, 7)
    if (wide) art.mountain(w / 6, 20, 50, 1.5, 1.6, 7)
    for (x in 0 until w) {
        val a = x - middle
        val top = 42 + (1.8 * sin(a / 11.0) + sin(a / 5.0)).roundToInt()
        art.rect(x, top, 1, 2, 'g')
        art.rect(x, top + 2, 1, MEADOW, 'G')
        if (Math.floorMod(a, 13) == 5) art.rect(x, top + 5, 2, 1, 'd')
        if (Math.floorMod(a, 23) == 9) art.set(x, top + 3, if (a % 2 == 0) 'y' else 'w')
    }
    listOf(-48 to 33, -38 to 35, 30 to 33, 40 to 35, 62 to 33, 84 to 34, -70 to 34, -104 to 33).forEach { (x, y) -> art.sprite(middle + x, y - 1, Art.pine) }
    // The blanket, red and white squares, with the hiker and the basket on it
    for (y in 0 until 5) for (x in 0 until 36) {
        val at = middle - 20 + x - y
        art.set(at, 50 + y, if ((x / 3 + y / 2) % 2 == 0) 'r' else 'w')
    }
    art.sprite(middle + 2, 43, Art.basket)
    return art.picture()
}
internal const val MEADOW = 60

/** Camp in the evening with the fire going, for the workout screens. The hiker and the flames are drawn over it. */
internal class Camp(val w: Int, wide: Boolean) {
    /** On a PC the camp is to the right, so the timer has the left side to itself. */
    val middle = if (wide) w * 2 / 3 else w / 2
    val picture: ImageBitmap

    init {
        val art = Pixels(w, HEIGHT)
        art.rect(0, 0, w, 22, '1')
        art.rect(0, 22, w, 14, '2')
        art.rect(0, 36, w, 10, '3')
        // Stars stay clear of the title and of the menu
        for (i in 0 until 8) if (wide) art.set(w * 27 / 100 + i * w / 25, 9 + i * 7 % 12, 'w') else art.set((i * 41 + 6) % w, if (i % 2 == 0) i * 5 % 9 else 17 + i % 4, 'w')
        for (x in 0 until w) {
            val a = x - middle + 45
            art.rect(x, 38 - (6 * abs(sin(a / 13.0 + .6)) + 3 * abs(sin(a / 5.0))).roundToInt(), 1, 24, 'N')
            val grass = 48 + (1.4 * sin(a / 8.0)).roundToInt()
            art.rect(x, grass, 1, 1, 'G')
            art.rect(x, grass + 1, 1, 14, 'd')
        }
        art.sprite(middle - 44, 39, Art.tent)
        listOf(29 to 37, 36 to 40, -62 to 38, -78 to 40, 58 to 38, 74 to 41, 95 to 38, -100 to 39).forEach { (x, y) -> art.sprite(middle + x, y, Art.pine) }
        picture = art.picture()
    }

    companion object { const val HEIGHT = 62 }
}
