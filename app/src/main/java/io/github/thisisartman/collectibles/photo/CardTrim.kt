package io.github.thisisartman.collectibles.photo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Trims a scanned manhole card to the top card (owner, 2026-11-09: the scanner took in the cards under it, or the
 * box's edge). Every manhole card has a deep blue frame inside a thin white border, so: mark the blue pixels, take
 * the largest blue patch, its four outer corners, push them out by the white border, and straighten that shape to
 * a card. The border sizes come from the official card picture; the card is 63 by 88 mm. A photo of a card among
 * others (a binder page, 2026-11-28) is found first by the white border of the card in the middle ([findByBorder]);
 * a card on a white desk, small, at a slant or on its side by its printed area ([findByPrint], 2026-12-18); a card on
 * its side in its box under the lid's glare by the edges of its print ([findBySlant], 2026-12-20).
 * Pure Kotlin, no library.
 */
object CardTrim {
    private const val WORK = 320
    /** White border, as a share of the blue frame's width (sides) and height (top and bottom). */
    const val SIDE = 0.063f
    const val TOP = 0.050f
    const val CARD_ASPECT = 63f / 88f

    /** Why a page was or wasn't trimmed, for the logs and tests. */
    enum class Result { OK, NO_FRAME, FRAME_CUT_OFF, ODD_SHAPE }

    /**
     * A card frame's blue, not the pale blue of a card box or white: Niigata frames are about (20,70,170), Tokyo's
     * (63,99,125) with a steel blue top band (100,140,170), the owner's box (130,200,230). The red channel is what
     * sets the box apart (owner's 27 photos: red under 100 missed Tokyo's top band on 13 cards).
     */
    fun isFrameBlue(argb: Int): Boolean {
        val r = (argb shr 16) and 0xFF; val g = (argb shr 8) and 0xFF; val b = argb and 0xFF
        return r < 120 && b - r > 40 && b > 100 && b >= g
    }

    /** Share of points just inside each edge of [q] that are frame: a real frame is blue on all four sides. */
    private fun edgesBlue(inFrame: (Int, Int) -> Boolean, q: FloatArray): FloatArray {
        val out = FloatArray(4)
        for (e in 0 until 4) {
            val a = e; val b = (e + 1) % 4; val opp = (e + 3) % 4
            val ax = q[2 * a]; val ay = q[2 * a + 1]; val bx = q[2 * b]; val by = q[2 * b + 1]
            val ix = (q[2 * opp] - ax) * 0.004f; val iy = (q[2 * opp + 1] - ay) * 0.004f
            var hits = 0; val n = 40
            for (k in 0 until n) {
                val t = 0.15f + 0.7f * k / (n - 1)
                val x = (ax + (bx - ax) * t + ix).roundToInt(); val y = (ay + (by - ay) * t + iy).roundToInt()
                var hit = false
                for (dy in -2..2) for (dx in -2..2) if (inFrame(x + dx, y + dy)) hit = true
                if (hit) hits++
            }
            out[e] = hits.toFloat() / n
        }
        return out
    }

    /**
     * The card's corners (top left, top right, bottom right, bottom left; x,y pairs) in [argb]'s pixels, border
     * included, or why not. [argb] is row-major, [w] by [h]. Pure, for tests.
     *
     * First the card at the middle of the picture by its white border ([findByBorder]), which copes with the
     * neighbouring cards of a binder page; then anywhere in the picture by the outer edge of its print
     * ([findByPrint]); then, for a scanned page, the largest blue patch ([findByPatch]); last, a card seen steeply or
     * under a glare by the straight edges of its print ([findBySlant]).
     */
    fun find(argb: IntArray, w: Int, h: Int): Pair<FloatArray?, Result> {
        findByBorder(argb, w, h)?.let { return it to Result.OK }
        findByPrint(argb, w, h)?.let { return it to Result.OK }
        val patch = findByPatch(argb, w, h)
        if (patch.first != null) return patch
        return findBySlant(argb, w, h)?.let { it to Result.OK } ?: patch
    }

    /**
     * Every pixel where a short white run starts just past a cool pixel, by which way the run goes out from the frame:
     * right, left, down and up, each as x,y pairs.
     */
    private fun borderPoints(white: BooleanArray, cool: BooleanArray, w: Int, h: Int): Array<FloatArray> {
        val maxRun = 0.09f * max(w, h)
        val dirs = arrayOf(intArrayOf(1, 0), intArrayOf(-1, 0), intArrayOf(0, 1), intArrayOf(0, -1))
        fun at(m: BooleanArray, x: Int, y: Int) = x in 0 until w && y in 0 until h && m[y * w + x]
        val run = IntArray(w * h)
        return Array(4) { s ->
            val dx = dirs[s][0]; val dy = dirs[s][1]
            // White run length from each pixel going outward
            if (dx != 0) for (y in 0 until h) {
                var acc = 0
                val xs = if (dx > 0) (w - 1 downTo 0) else (0 until w)
                for (x in xs) { val i = y * w + x; acc = if (white[i]) acc + 1 else 0; run[i] = acc }
            } else for (x in 0 until w) {
                var acc = 0
                val ys = if (dy > 0) (h - 1 downTo 0) else (0 until h)
                for (y in ys) { val i = y * w + x; acc = if (white[i]) acc + 1 else 0; run[i] = acc }
            }
            val pts = ArrayList<Float>()
            for (y in 0 until h) for (x in 0 until w) {
                val i = y * w + x
                if (!white[i] || run[i] < 2 || run[i] > maxRun) continue
                if (!at(cool, x - dx, y - dy)) continue
                if (!at(cool, x - 2 * dx, y - 2 * dy) && !at(cool, x - 3 * dx, y - 3 * dy)) continue
                pts.add(x.toFloat()); pts.add(y.toFloat())
            }
            pts.toFloatArray()
        }
    }

    /** A card frame's outer size, wide for high: 63 by 88 mm less the white border. */
    private val FRAME_ASPECT = (63f / (1 + 2 * SIDE)) / (88f / (1 + 2 * TOP))

    /**
     * The card nearest the middle of the picture, found by where its narrow white border starts outside the frame
     * (owner, 2026-11-28: cards photographed in a binder page, with the neighbours' edges and a plastic sleeve, were
     * never trimmed, as the largest blue patch ran into the other cards or broke up in the sleeve's glare).
     *
     * Every pixel where a short white run starts just past a cool (blue, teal or grey) pixel is an edge point, kept
     * by which way it faces. For each side, the straight lines through many of those points on that side of the
     * middle are candidates; of every set of four, the one shaped like a card frame (about 0.70 wide for its height),
     * covering a fair share of the picture and best backed by edge points all round wins, and only if its border is
     * brighter than its frame on all four sides. The corners returned include the border. Null when unsure: no crop
     * beats a wrong one.
     */
    fun findByBorder(argb: IntArray, w: Int, h: Int): FloatArray? {
        val n = w * h
        if (w < 40 || h < 40) return null
        val white = BooleanArray(n); val cool = BooleanArray(n); val lum = IntArray(n)
        for (i in 0 until n) {
            val p = argb[i]; val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
            val mn = min(r, min(g, b)); val mx = max(r, max(g, b))
            white[i] = mn > 135 && mx - mn < 50
            cool[i] = !white[i] && (b >= r - 8 || warmFrame(r, g, b)) && mx > 60
            lum[i] = (r + g + b) / 3
        }
        val cx = w / 2f; val cy = h / 2f
        val cands = arrayOfNulls<List<FloatArray>>(4)
        val points = borderPoints(white, cool, w, h)
        for (s in 0 until 4) {
            val pts = points[s]
            val vertical = s < 2
            val mid = if (vertical) cx else cy
            val us = ArrayList<Float>(); val vs = ArrayList<Float>()
            for (k in 0 until pts.size / 2) {
                val x = pts[2 * k]; val y = pts[2 * k + 1]
                val u = if (vertical) x else y
                // Only this side of the middle: the card nearest the middle, not a neighbour's same side
                if ((s == 0 || s == 2) && u <= mid) continue
                if ((s == 1 || s == 3) && u >= mid) continue
                us.add(u); vs.add(if (vertical) y - cy else x - cx)
            }
            val c = lines(us, vs, 0.12f * (if (vertical) h else w), max(w, h))
            if (c.isEmpty()) return null
            cands[s] = c
        }
        val rC = cands[0]!!; val lC = cands[1]!!; val bC = cands[2]!!; val tC = cands[3]!!
        val combos = ArrayList<Pair<FloatArray, Float>>()
        for (l in lC) for (r in rC) for (t in tC) for (b in bC) {
            val q = FloatArray(8)
            if (!meet(l, t, cx, cy, q, 0) || !meet(r, t, cx, cy, q, 2) || !meet(r, b, cx, cy, q, 4) || !meet(l, b, cx, cy, q, 6)) continue
            val top = hypot(q[2] - q[0], q[3] - q[1]); val bottom = hypot(q[4] - q[6], q[5] - q[7])
            val left = hypot(q[6] - q[0], q[7] - q[1]); val right = hypot(q[4] - q[2], q[5] - q[3])
            if (min(top, bottom) <= 0f || min(left, right) <= 0f) continue
            // Opposite sides about as long as each other: a mild slant at most
            if (min(top, bottom) / max(top, bottom) < 0.8f || min(left, right) / max(left, right) < 0.8f) continue
            val fw = (top + bottom) / 2; val fh = (left + right) / 2
            val off = abs(fw / fh / FRAME_ASPECT - 1)
            if (off > 0.12f) continue
            val area = fw * fh / (w * h)
            if (area < 0.2f) continue
            // Edge points along each side: top, right, bottom, left
            val cov = floatArrayOf(
                coverage(points[3], q, 0, 1), coverage(points[0], q, 1, 2),
                coverage(points[2], q, 2, 3), coverage(points[1], q, 3, 0),
            )
            val least = cov.min()
            if (least < 0.2f) continue
            combos.add(q to least + cov.average().toFloat() + area - 2 * off)
        }
        if (combos.isEmpty()) return null
        combos.sortByDescending { it.second }
        val best = combos[0].second
        val slackX = 0.06f * w; val slackY = 0.06f * h
        for ((q, score) in combos) {
            // Only a near rival of the best: a much weaker set of lines is a guess
            if (score < best - 0.1f) break
            if (!borderBrighter(lum, w, h, q)) continue
            val e = expand(q)
            val inside = (0 until 4).all { k ->
                e[2 * k] in -slackX..w + slackX && e[2 * k + 1] in -slackY..h + slackY
            }
            if (inside) return e
        }
        return null
    }

    /**
     * The card wherever it lies in the picture, found by its printed area, its white border added by the card's own
     * proportions. Owner, 2026-12-18: a card on a white desk was never cut. [findByBorder] needs the border's far edge
     * (white on white has none) and a card that fills a fifth of the picture; [findByPatch] takes the largest blue
     * patch, a blue cloth beside the card. 10 of the owner's 27 card photos were not cut either: cards in their box,
     * small, seen at a slant.
     *
     * The print (frame, picture and all) is a patch that isn't white, ringed by the white border, whatever lies past
     * it. Patches are looked at as not white (two shades of white, a dim border and a bright one), and as darker than a
     * pale card box, each also pulled apart where a thin bridge joins it to its surroundings. Each patch's four sides
     * are straight lines through its outline, the set of four that covers it best. It counts as a card frame when it
     * covers the patch closely, has a card's shape seen at a slant ([cardAspect]), is a cool colour just inside most of
     * its sides and has a brighter border just outside them (a glare may hide one). The biggest, closest fitting one
     * nearest the middle wins. A card lying on its side comes back with a short side as its top, so it is cut upright or
     * upside down, which [CardUpright] turns. Null when none: no crop beats a wrong one.
     */
    fun findByPrint(argb: IntArray, w: Int, h: Int): FloatArray? {
        val n = w * h
        if (w < 40 || h < 40) return null
        val mn = IntArray(n); val spread = IntArray(n); val lum = IntArray(n); val cool = BooleanArray(n)
        for (i in 0 until n) {
            val p = argb[i]; val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
            val lo = min(r, min(g, b)); val hi = max(r, max(g, b))
            mn[i] = lo; spread[i] = hi - lo; lum[i] = (r + g + b) / 3
            cool[i] = !(lo > 135 && hi - lo < 50) && (b >= r - 8 || warmFrame(r, g, b)) && hi > 60
        }
        val looks = listOf(
            BooleanArray(n) { !(mn[it] > 135 && spread[it] < 50) },
            BooleanArray(n) { !(mn[it] > 175 && spread[it] < 50) },
            BooleanArray(n) { lum[it] < 150 },
        )
        val diag = hypot(w.toFloat(), h.toFloat())
        var best: FloatArray? = null; var bestScore = Float.NEGATIVE_INFINITY
        for (look in looks) {
            val filled = StampFind.fillHoles(look, w, h)
            for (thin in 0..2) {
                val m = if (thin == 0) look else grow(look, w, h, thin, shrink = true)
                for (patch in patchesOf(m, w, h, (0.008f * n).toInt())) {
                    var s = StampFind.fillHoles(patch, w, h)
                    if (thin > 0) { val g = grow(s, w, h, thin, shrink = false); s = BooleanArray(n) { g[it] && filled[it] } }
                    val (iou, q) = fit(s, w, h) ?: continue
                    if (iou < 0.85f) continue
                    val top = hypot(q[2] - q[0], q[3] - q[1]); val bottom = hypot(q[4] - q[6], q[5] - q[7])
                    val left = hypot(q[6] - q[0], q[7] - q[1]); val right = hypot(q[4] - q[2], q[5] - q[3])
                    if (min(top, bottom) < 8f || min(left, right) < 8f) continue
                    if (min(min(top, bottom) / max(top, bottom), min(left, right) / max(left, right)) < 0.6f) continue
                    val (off, sideways) = stance(argb, w, h, q) ?: continue
                    val area = polyArea(q) / n
                    if (area < 0.015f) continue
                    // A ring of ink round bare paper is a stamp (owner's ferry stamp was cut as a card)
                    if (solid(look, w, h, q) < 0.5f) continue
                    val cs = coolInside(cool, w, h, q).sorted()
                    if (cs[1] < 0.6f || cs[0] < 0.25f) continue
                    // On its side: the right side is the card's top or bottom
                    val f = if (sideways) floatArrayOf(q[2], q[3], q[4], q[5], q[6], q[7], q[0], q[1]) else q
                    if (!brighterOutside(lum, w, h, f)) continue
                    val e = expandAtSlant(f) ?: continue
                    val inside = (0 until 4).all { k -> e[2 * k] in -0.1f * w..1.1f * w && e[2 * k + 1] in -0.1f * h..1.1f * h }
                    if (!inside) continue
                    val mx = (q[0] + q[2] + q[4] + q[6]) / 4; val my = (q[1] + q[3] + q[5] + q[7]) / 4
                    val score = kotlin.math.sqrt(area) + iou - 2 * off - 0.5f * hypot(mx - w / 2f, my - h / 2f) / diag
                    if (score > bestScore) { bestScore = score; best = e }
                }
            }
        }
        return best
    }

    /**
     * A card seen steeply, on its side or under a glare, found by where its white border starts outside the print, as
     * [findByBorder] does, but with the print's own shape at a slant. Owner, 2026-12-20: cards lying on their side in
     * the translucent box, under the lid's glare, were never cut. [findByBorder] wants an upright card seen nearly
     * square on and its border bright all round; [findByPrint] a print with an outline of its own, but the glare whites
     * out part of the picture and the print runs into the box through the gaps in the border.
     *
     * Each side's straight lines are fitted through its edge points (steep ones too); a glare hides part of a side and
     * the line still follows the rest. A set of four counts when it has a card's shape seen at a slant ([stance]),
     * edge points along every side, more of them along most, a cool colour just inside, a brighter border just outside
     * (a glare may hide one side) and a print that isn't mostly bare paper (a stamp's ring). The best backed one wins,
     * and only when no other, quite different, set comes close: no crop beats a wrong one.
     */
    fun findBySlant(argb: IntArray, w: Int, h: Int): FloatArray? {
        val n = w * h
        if (w < 40 || h < 40) return null
        val white = BooleanArray(n); val cool = BooleanArray(n); val lum = IntArray(n)
        for (i in 0 until n) {
            val p = argb[i]; val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
            val mn = min(r, min(g, b)); val mx = max(r, max(g, b))
            white[i] = mn > 135 && mx - mn < 50
            cool[i] = !white[i] && (b >= r - 8 || warmFrame(r, g, b)) && mx > 60
            lum[i] = (r + g + b) / 3
        }
        val notWhite = BooleanArray(n) { !white[it] }
        val cx = w / 2f; val cy = h / 2f
        val border = borderPoints(white, cool, w, h)
        // Where the frame's blue ends against something clearly brighter: the far side's border, seen edge on, is too
        // thin to show a white run of its own (photo 005733)
        val blue = BooleanArray(n) { deepBlue(argb[it]) }
        val dirs = arrayOf(intArrayOf(1, 0), intArrayOf(-1, 0), intArrayOf(0, 1), intArrayOf(0, -1))
        val points = Array(4) { s ->
            val dx = dirs[s][0]; val dy = dirs[s][1]
            val pts = ArrayList<Float>(); border[s].forEach { pts.add(it) }
            for (y in 2 until h - 2) for (x in 2 until w - 2) {
                val i = y * w + x; val o1 = i + dy * w + dx; val o2 = i + 2 * (dy * w + dx)
                if (blue[i] && !blue[o1] && !blue[o2] && lum[o2] - lum[i] > 40) { pts.add(x + dx.toFloat()); pts.add(y + dy.toFloat()) }
            }
            pts.toFloatArray()
        }
        val cands = arrayOfNulls<List<FloatArray>>(4)
        for (s in 0 until 4) {
            val pts = points[s]; val vertical = s < 2
            val us = ArrayList<Float>(); val vs = ArrayList<Float>()
            for (k in 0 until pts.size / 2) {
                val x = pts[2 * k]; val y = pts[2 * k + 1]
                val u = if (vertical) x else y
                if ((s == 0 || s == 2) && u <= (if (vertical) cx else cy)) continue
                if ((s == 1 || s == 3) && u >= (if (vertical) cx else cy)) continue
                us.add(u); vs.add(if (vertical) y - cy else x - cx)
            }
            val c = lines(us, vs, 0.1f * (if (vertical) h else w), max(w, h), keep = 6, tilts = 50)
            if (c.isEmpty()) return null
            cands[s] = c
        }
        val found = ArrayList<Pair<FloatArray, Float>>()
        val q = FloatArray(8)
        for (l in cands[1]!!) for (r in cands[0]!!) for (t in cands[3]!!) for (b in cands[2]!!) {
            if (!meet(l, t, cx, cy, q, 0) || !meet(r, t, cx, cy, q, 2) || !meet(r, b, cx, cy, q, 4) || !meet(l, b, cx, cy, q, 6)) continue
            if ((0 until 4).any { k -> q[2 * k] !in -0.05f * w..1.05f * w || q[2 * k + 1] !in -0.05f * h..1.05f * h }) continue
            val top = hypot(q[2] - q[0], q[3] - q[1]); val bottom = hypot(q[4] - q[6], q[5] - q[7])
            val left = hypot(q[6] - q[0], q[7] - q[1]); val right = hypot(q[4] - q[2], q[5] - q[3])
            if (min(top, bottom) < 16f || min(left, right) < 16f) continue
            if (min(min(top, bottom) / max(top, bottom), min(left, right) / max(left, right)) < 0.55f) continue
            if (!inQuad(q, (q[0] + q[4]) / 2, (q[1] + q[5]) / 2)) continue
            val area = polyArea(q) / n
            if (area < 0.08f) continue
            val cov = floatArrayOf(
                coverage(points[3], q, 0, 1), coverage(points[0], q, 1, 2),
                coverage(points[2], q, 2, 3), coverage(points[1], q, 3, 0),
            ).sorted()
            if (cov[0] < 0.2f || cov[1] < 0.3f) continue
            val (off, sideways) = stance(argb, w, h, q) ?: continue
            // The banners along both short sides, though a glare may pale one (a stamp's box has none)
            val bs = bands(argb, w, h, q) ?: continue
            val b1 = if (sideways) bs[1] else bs[0]; val b2 = if (sideways) bs[3] else bs[2]
            if (min(b1, b2) < 0.2f || b1 + b2 < 0.6f) continue
            val cs = coolInside(cool, w, h, q).sorted()
            if (cs[1] < 0.6f || cs[0] < 0.25f) continue
            val f = if (sideways) floatArrayOf(q[2], q[3], q[4], q[5], q[6], q[7], q[0], q[1]) else q.copyOf()
            if (!brighterOutside(lum, w, h, f)) continue
            val sol = solid(notWhite, w, h, q)
            if (sol < 0.5f) continue
            // The banners end at the short sides: little blue just past them (a banner's line of white words is not its
            // edge; a lid's rim may cross a long side)
            val bo = blueOutside(blue, w, h, q)
            if ((if (sideways) max(bo[1], bo[3]) else max(bo[0], bo[2])) > 0.2f) continue
            found.add(f to cov[0] + cov.average().toFloat() + kotlin.math.sqrt(area) - 2 * off)
        }
        if (found.isEmpty()) return null
        found.sortByDescending { it.second }
        val (best, score) = found[0]
        val diag = hypot(w.toFloat(), h.toFloat())
        // A quite different set nearly as well backed: unsure
        for ((other, s) in found) {
            if (s < score - 0.08f) break
            val apart = (0 until 4).maxOf { k -> hypot(other[2 * k] - best[2 * k], other[2 * k + 1] - best[2 * k + 1]) }
            if (apart > 0.06f * diag) return null
        }
        val e = expandAtSlant(best) ?: return null
        return if ((0 until 4).all { k -> e[2 * k] in -0.1f * w..1.1f * w && e[2 * k + 1] in -0.1f * h..1.1f * h }) e else null
    }

    /** Focal lengths tried for [cardAspect], as a share of the picture's diagonal: wide (23 mm), 2x, 3x, and far away. */
    private val LENSES = floatArrayOf(0.53f, 0.8f, 1.2f, 1000f)

    /**
     * A card's frame or banner ink: blue, from steel blue to a navy in shade (27,33,57), not a bluish grey; or the red
     * and yellow of other regions' cards ([warmFrame]).
     */
    private fun deepBlue(p: Int): Boolean {
        val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
        return (b - r >= 25 && 2 * b >= 3 * r && b >= g - 10) || warmFrame(r, g, b)
    }

    /**
     * A red or yellow card frame (Poco check of 0.8.5: Chugoku's red frames, about (190,30,45), and Shizuoka's yellow,
     * about (235,175,25), were never found): a strong warm colour, red well over blue. Not a wooden desk, skin or a
     * beige box, whose red is only a little over their blue.
     */
    internal fun warmFrame(r: Int, g: Int, b: Int): Boolean = r >= 120 && r - b >= 110 && r >= g - 10

    /**
     * Share of deep blue points in a strip just inside each side of frame [q] (top, right, bottom, left), laid out on
     * the card itself, or null for a quad no rectangle makes. A manhole card's wide banners (city name, coordinates)
     * run along its short sides, its long sides have a thin line (owner's 24 cut cards: always so).
     */
    internal fun bands(argb: IntArray, w: Int, h: Int, q: FloatArray): FloatArray? {
        val m = homography(q) ?: return null
        val out = FloatArray(4)
        for (side in 0 until 4) {
            var hits = 0; var seen = 0
            for (i in 0 until 12) for (j in 0 until 3) {
                val t = 0.15 + 0.7 * i / 11; val d = 0.03 + 0.035 * j
                val x = when (side) { 0, 2 -> t; 1 -> 1 - d; else -> d }
                val y = when (side) { 1, 3 -> t; 0 -> d; else -> 1 - d }
                val den = m[6] * x + m[7] * y + 1
                if (abs(den) < 1e-9) continue
                val px = ((m[0] * x + m[1] * y + m[2]) / den).roundToInt(); val py = ((m[3] * x + m[4] * y + m[5]) / den).roundToInt()
                if (px !in 0 until w || py !in 0 until h) continue
                seen++; if (deepBlue(argb[py * w + px])) hits++
            }
            out[side] = if (seen == 0) 0f else hits.toFloat() / seen
        }
        return out
    }

    /**
     * How frame [q] stands, as (how far off a card's shape, on its side), or null when it isn't a card's shape. The
     * camera's lens isn't known, so the closest over a phone's usual ones; a card seen steeply can pass both upright
     * and on its side (owner, 2026-12-20: a card on its side in its box was cut upright and squashed), so the side its
     * banners run along says which, when they tell.
     */
    private fun stance(argb: IntArray, w: Int, h: Int, q: FloatArray, limit: Float = 0.16f): Pair<Float, Boolean>? {
        var up = Float.MAX_VALUE; var side = Float.MAX_VALUE
        for (lens in LENSES) {
            val a = cardAspect(q, w, h, lens) ?: continue
            up = min(up, abs(a / FRAME_ASPECT - 1)); side = min(side, abs(1 / a / FRAME_ASPECT - 1))
        }
        val b = bands(argb, w, h, q) ?: return null
        val lr = b[1] + b[3] - b[0] - b[2]
        val sideways = if (abs(lr) > 0.3f) lr > 0 else side < up
        val off = if (sideways) side else up
        return if (off <= limit) off to sideways else null
    }

    /** Share of points inside quad [q] set in mask [m]: a card's print is nearly solid, a stamp's ring is bare paper inside. */
    private fun solid(m: BooleanArray, w: Int, h: Int, q: FloatArray): Float {
        var x0 = w; var y0 = h; var x1 = 0; var y1 = 0
        for (k in 0 until 4) { x0 = min(x0, q[2 * k].toInt()); x1 = max(x1, q[2 * k].toInt()); y0 = min(y0, q[2 * k + 1].toInt()); y1 = max(y1, q[2 * k + 1].toInt()) }
        var inQ = 0; var set = 0
        for (y in max(0, y0)..min(h - 1, y1)) for (x in max(0, x0)..min(w - 1, x1)) {
            if (!inQuad(q, x + 0.5f, y + 0.5f)) continue
            inQ++; if (m[y * w + x]) set++
        }
        return if (inQ == 0) 0f else set.toFloat() / inQ
    }

    /** [m] eroded ([shrink]) or dilated by [k] steps of the four neighbours; past the picture's edge counts as unset. */
    private fun grow(m: BooleanArray, w: Int, h: Int, k: Int, shrink: Boolean): BooleanArray {
        var cur = m
        repeat(k) {
            val c = cur
            cur = BooleanArray(w * h) { i ->
                val x = i % w; val y = i / w
                val l = x > 0 && c[i - 1]; val r = x < w - 1 && c[i + 1]; val u = y > 0 && c[i - w]; val d = y < h - 1 && c[i + w]
                if (shrink) c[i] && l && r && u && d else c[i] || l || r || u || d
            }
        }
        return cur
    }

    /** Each 4-connected patch of [m] of at least [least] pixels, as a mask of its own. */
    private fun patchesOf(m: BooleanArray, w: Int, h: Int, least: Int): List<BooleanArray> {
        val label = IntArray(w * h); val queue = IntArray(w * h); var cur = 0
        val out = ArrayList<BooleanArray>()
        for (s in 0 until w * h) {
            if (!m[s] || label[s] != 0) continue
            cur++; var head = 0; var tail = 0; queue[tail++] = s; label[s] = cur
            while (head < tail) {
                val i = queue[head++]; val x = i % w; val y = i / w
                if (x > 0 && m[i - 1] && label[i - 1] == 0) { label[i - 1] = cur; queue[tail++] = i - 1 }
                if (x < w - 1 && m[i + 1] && label[i + 1] == 0) { label[i + 1] = cur; queue[tail++] = i + 1 }
                if (y > 0 && m[i - w] && label[i - w] == 0) { label[i - w] = cur; queue[tail++] = i - w }
                if (y < h - 1 && m[i + w] && label[i + w] == 0) { label[i + w] = cur; queue[tail++] = i + w }
            }
            if (tail >= least) { val p = BooleanArray(w * h); for (k in 0 until tail) p[queue[k]] = true; out.add(p) }
        }
        return out
    }

    /**
     * The four sides of patch [s]: straight lines through its outline on each side (a Hough count), and of every set
     * of four the one whose shape covers the patch best, as (overlap, corners); null when a side has no line.
     */
    private fun fit(s: BooleanArray, w: Int, h: Int): Pair<Float, FloatArray>? {
        var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
        for (i in s.indices) if (s[i]) { val x = i % w; val y = i / w; if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y }
        if (x1 < 0) return null
        x1++; y1++
        val cx = (x0 + x1) / 2f; val cy = (y0 + y1) / 2f
        val dirs = arrayOf(intArrayOf(1, 0), intArrayOf(-1, 0), intArrayOf(0, 1), intArrayOf(0, -1))
        val cands = ArrayList<List<FloatArray>>(4)
        for ((dx, dy) in dirs.map { it[0] to it[1] }) {
            val us = ArrayList<Float>(); val vs = ArrayList<Float>()
            for (y in y0 until y1) for (x in x0 until x1) {
                if (!s[y * w + x]) continue
                val nx = x + dx; val ny = y + dy
                if (nx in 0 until w && ny in 0 until h && s[ny * w + nx]) continue
                // The outline pixel's outer edge, half a pixel out
                if (dx != 0) { us.add(x + 0.5f + 0.5f * dx); vs.add(y + 0.5f - cy) } else { us.add(y + 0.5f + 0.5f * dy); vs.add(x + 0.5f - cx) }
            }
            val span = if (dx != 0) y1 - y0 else x1 - x0
            val c = lines(us, vs, 0.3f * span, max(w, h), keep = 4, tilts = 50)
            if (c.isEmpty()) return null
            cands.add(c)
        }
        // Every second pixel each way: the overlap is the same to a point or two
        var sN = 0
        for (y in y0 until y1 step 2) for (x in x0 until x1 step 2) if (s[y * w + x]) sN++
        var bestIou = -1f; var bestQ: FloatArray? = null
        val q = FloatArray(8)
        for (l in cands[1]) for (r in cands[0]) for (t in cands[3]) for (b in cands[2]) {
            if (!meet(l, t, cx, cy, q, 0) || !meet(r, t, cx, cy, q, 2) || !meet(r, b, cx, cy, q, 4) || !meet(l, b, cx, cy, q, 6)) continue
            if (polyArea(q) < 16f) continue
            var inQ = 0; var inter = 0
            for (y in y0 until y1 step 2) for (x in x0 until x1 step 2) {
                if (!inQuad(q, x + 0.5f, y + 0.5f)) continue
                inQ++; if (s[y * w + x]) inter++
            }
            // The quad's part past the patch's box counts too
            val outside = max(0f, polyArea(q) / 4f - inQ)
            val iou = inter / (inQ + outside + sN - inter)
            if (iou > bestIou) { bestIou = iou; bestQ = q.copyOf() }
        }
        return bestQ?.let { bestIou to it }
    }

    private fun inQuad(q: FloatArray, px: Float, py: Float): Boolean {
        for (e in 0 until 4) {
            val ax = q[2 * e]; val ay = q[2 * e + 1]; val bx = q[2 * ((e + 1) % 4)]; val by = q[2 * ((e + 1) % 4) + 1]
            if ((bx - ax) * (py - ay) - (by - ay) * (px - ax) < 0f) return false
        }
        return true
    }

    private fun polyArea(q: FloatArray): Float {
        var a = 0f
        for (i in 0 until 4) { val j = (i + 1) % 4; a += q[2 * i] * q[2 * j + 1] - q[2 * j] * q[2 * i + 1] }
        return abs(a) / 2
    }

    /**
     * Width over height of the rectangle that quad [q] (top left, top right, bottom right, bottom left) shows, seen at a
     * slant by a lens of focal length [lens] times the picture's diagonal, centred on the picture (Zhang and He's
     * whiteboard method). Null for a quad no rectangle makes.
     */
    internal fun cardAspect(q: FloatArray, w: Int, h: Int, lens: Float): Float? {
        val cx = w / 2.0; val cy = h / 2.0
        fun pt(k: Int) = doubleArrayOf(q[2 * k] - cx, q[2 * k + 1] - cy, 1.0)
        val m1 = pt(0); val m2 = pt(1); val m4 = pt(2); val m3 = pt(3)
        fun cross(a: DoubleArray, b: DoubleArray) = doubleArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
        fun dot(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
        val c14 = cross(m1, m4)
        val d2 = dot(cross(m2, m4), m3); val d3 = dot(cross(m3, m4), m2)
        if (abs(d2) < 1e-9 || abs(d3) < 1e-9) return null
        val k2 = dot(c14, m3) / d2; val k3 = dot(c14, m2) / d3
        val n2 = DoubleArray(3) { k2 * m2[it] - m1[it] }; val n3 = DoubleArray(3) { k3 * m3[it] - m1[it] }
        val f = lens * hypot(w.toDouble(), h.toDouble())
        val num = (n2[0] * n2[0] + n2[1] * n2[1]) / (f * f) + n2[2] * n2[2]
        val den = (n3[0] * n3[0] + n3[1] * n3[1]) / (f * f) + n3[2] * n3[2]
        if (den <= 0.0 || num <= 0.0) return null
        return kotlin.math.sqrt(num / den).toFloat()
    }

    /** Share of points four pixels outside each side of [q] (top, right, bottom, left) that are frame blue ([blue]). */
    private fun blueOutside(blue: BooleanArray, w: Int, h: Int, q: FloatArray): FloatArray {
        val mx = (q[0] + q[2] + q[4] + q[6]) / 4; val my = (q[1] + q[3] + q[5] + q[7]) / 4
        return FloatArray(4) { e ->
            val ax = q[2 * e]; val ay = q[2 * e + 1]; val bx = q[2 * ((e + 1) % 4)]; val by = q[2 * ((e + 1) % 4) + 1]
            var hits = 0; var seen = 0
            for (k in 0 until 30) {
                val f = 0.1f + 0.8f * k / 29
                val px = ax + (bx - ax) * f; val py = ay + (by - ay) * f
                val vx = px - mx; val vy = py - my; val vl = hypot(vx, vy).coerceAtLeast(1e-3f)
                val x = (px + 4 * vx / vl).roundToInt(); val y = (py + 4 * vy / vl).roundToInt()
                if (x !in 0 until w || y !in 0 until h) continue
                seen++; if (blue[y * w + x]) hits++
            }
            if (seen == 0) 0f else hits.toFloat() / seen
        }
    }

    /** Share of points two pixels inside each side of [q] (top, right, bottom, left) with a cool pixel beside them. */
    private fun coolInside(cool: BooleanArray, w: Int, h: Int, q: FloatArray): FloatArray {
        val mx = (q[0] + q[2] + q[4] + q[6]) / 4; val my = (q[1] + q[3] + q[5] + q[7]) / 4
        return FloatArray(4) { e ->
            val ax = q[2 * e]; val ay = q[2 * e + 1]; val bx = q[2 * ((e + 1) % 4)]; val by = q[2 * ((e + 1) % 4) + 1]
            var hits = 0; val count = 30
            for (k in 0 until count) {
                val f = 0.1f + 0.8f * k / (count - 1)
                val px = ax + (bx - ax) * f; val py = ay + (by - ay) * f
                val vx = mx - px; val vy = my - py; val vl = hypot(vx, vy).coerceAtLeast(1e-3f)
                val x = (px + 2 * vx / vl).roundToInt(); val y = (py + 2 * vy / vl).roundToInt()
                var hit = false
                for (oy in -1..1) for (ox in -1..1) { val xx = x + ox; val yy = y + oy; if (xx in 0 until w && yy in 0 until h && cool[yy * w + xx]) hit = true }
                if (hit) hits++
            }
            hits.toFloat() / count
        }
    }

    /** Whether just outside frame [q] is clearly brighter than just inside along most of three sides and some of the fourth (a glare may hide one). */
    private fun brighterOutside(lum: IntArray, w: Int, h: Int, q: FloatArray): Boolean {
        val mx = (q[0] + q[2] + q[4] + q[6]) / 4; val my = (q[1] + q[3] + q[5] + q[7]) / 4
        val share = FloatArray(4)
        for (e in 0 until 4) {
            val ax = q[2 * e]; val ay = q[2 * e + 1]; val bx = q[2 * ((e + 1) % 4)]; val by = q[2 * ((e + 1) % 4) + 1]
            var nx = by - ay; var ny = ax - bx
            val nl = hypot(nx, ny); if (nl <= 0f) return false
            nx /= nl; ny /= nl
            if (((ax + bx) / 2 - mx) * nx + ((ay + by) / 2 - my) * ny < 0) { nx = -nx; ny = -ny }
            var hits = 0; val count = 30
            for (k in 0 until count) {
                val f = 0.1f + 0.8f * k / (count - 1)
                val px = ax + (bx - ax) * f; val py = ay + (by - ay) * f
                val ix = (px - 2 * nx).roundToInt(); val iy = (py - 2 * ny).roundToInt()
                val ox = (px + 2 * nx).roundToInt(); val oy = (py + 2 * ny).roundToInt()
                if (ix !in 0 until w || iy !in 0 until h || ox !in 0 until w || oy !in 0 until h) continue
                val inside = lum[iy * w + ix]; val outside = lum[oy * w + ox]
                if (outside - inside > 30 && outside > 120) hits++
            }
            share[e] = hits.toFloat() / count
        }
        share.sort()
        return share[1] >= 0.5f && share[0] >= 0.2f
    }

    /**
     * The homography taking the unit square's corners (0,0), (1,0), (1,1), (0,1) to quad [q], as its first eight
     * entries (the ninth is 1); null when [q] is degenerate. Pure, for tests too.
     */
    internal fun homography(q: FloatArray): DoubleArray? {
        val src = doubleArrayOf(0.0, 0.0, 1.0, 0.0, 1.0, 1.0, 0.0, 1.0)
        val a = Array(8) { DoubleArray(9) }
        for (k in 0 until 4) {
            val x = src[2 * k]; val y = src[2 * k + 1]; val u = q[2 * k].toDouble(); val v = q[2 * k + 1].toDouble()
            a[2 * k] = doubleArrayOf(x, y, 1.0, 0.0, 0.0, 0.0, -u * x, -u * y, u)
            a[2 * k + 1] = doubleArrayOf(0.0, 0.0, 0.0, x, y, 1.0, -v * x, -v * y, v)
        }
        for (c in 0 until 8) {
            val p = (c until 8).maxByOrNull { abs(a[it][c]) }!!
            if (abs(a[p][c]) < 1e-12) return null
            val t = a[c]; a[c] = a[p]; a[p] = t
            for (r in 0 until 8) if (r != c) {
                val f = a[r][c] / a[c][c]
                for (k in c until 9) a[r][k] -= f * a[c][k]
            }
        }
        return DoubleArray(8) { a[it][8] / a[it][it] }
    }

    /** Like [expand], with the border laid out on the card itself, so a card seen at a slant gets its far border right. */
    fun expandAtSlant(q: FloatArray): FloatArray? {
        val m = homography(q) ?: return null
        val out = FloatArray(8)
        val pts = doubleArrayOf(-SIDE.toDouble(), -TOP.toDouble(), 1.0 + SIDE, -TOP.toDouble(), 1.0 + SIDE, 1.0 + TOP, -SIDE.toDouble(), 1.0 + TOP)
        for (k in 0 until 4) {
            val x = pts[2 * k]; val y = pts[2 * k + 1]
            val d = m[6] * x + m[7] * y + 1
            if (abs(d) < 1e-9) return null
            out[2 * k] = ((m[0] * x + m[1] * y + m[2]) / d).toFloat(); out[2 * k + 1] = ((m[3] * x + m[4] * y + m[5]) / d).toFloat()
        }
        return out
    }

    /**
     * Lines u = u0 + t * v through the points (u, v) backed by at least [need] of them, at most [keep], the best
     * backed first, as (u0, t, support): a small Hough count over tilts up to [tilts] steps of 0.02, three pixels wide.
     */
    private fun lines(us: List<Float>, vs: List<Float>, need: Float, size: Int, keep: Int = 6, tilts: Int = 15): List<FloatArray> {
        if (us.isEmpty()) return emptyList()
        val pad = (size * tilts * 0.02f).toInt() + 4; val bins = size + 2 * pad
        val best = HashMap<Int, FloatArray>()
        val hist = IntArray(bins)
        for (ti in -tilts..tilts) {
            val t = ti * 0.02f
            java.util.Arrays.fill(hist, 0)
            for (k in us.indices) {
                val b = (us[k] - t * vs[k]).roundToInt() + pad
                if (b in 0 until bins) hist[b]++
            }
            for (b in 1 until bins - 1) {
                val sum = hist[b - 1] + hist[b] + hist[b + 1]
                if (sum < need) continue
                val u0 = b - pad
                val old = best[u0]
                if (old == null || sum > old[2]) best[u0] = floatArrayOf(u0.toFloat(), t, sum.toFloat())
            }
        }
        val kept = ArrayList<FloatArray>()
        for (c in best.values.sortedByDescending { it[2] }) {
            if (kept.all { abs(it[0] - c[0]) > 4f }) kept.add(c)
            if (kept.size == keep) break
        }
        return kept
    }

    /** Where vertical line [v] (x = a + t (y - cy)) meets horizontal line [hz] (y = b + s (x - cx)), into [out] at [at]. */
    private fun meet(v: FloatArray, hz: FloatArray, cx: Float, cy: Float, out: FloatArray, at: Int): Boolean {
        val a = v[0]; val t = v[1]; val b = hz[0]; val s = hz[1]
        val d = 1 - t * s
        if (abs(d) < 1e-3f) return false
        val x = (a + t * (b - cy) - t * s * cx) / d
        out[at] = x; out[at + 1] = b + s * (x - cx)
        return true
    }

    /** Share of the side from corner [i] to corner [j] of [q], pixel by pixel, with an edge point within 1.5 px. */
    private fun coverage(pts: FloatArray, q: FloatArray, i: Int, j: Int): Float {
        val ax = q[2 * i]; val ay = q[2 * i + 1]; val dx = q[2 * j] - ax; val dy = q[2 * j + 1] - ay
        val len = hypot(dx, dy)
        if (len < 1f) return 0f
        val seen = BooleanArray(len.toInt() + 1)
        for (k in 0 until pts.size / 2) {
            val px = pts[2 * k] - ax; val py = pts[2 * k + 1] - ay
            val t = (px * dx + py * dy) / (len * len)
            if (t < 0f || t > 1f) continue
            if (abs(py * dx - px * dy) / len > 1.5f) continue
            seen[(t * len).toInt()] = true
        }
        return seen.count { it }.toFloat() / len
    }

    /** Whether, along at least half of every side of frame [q], just outside is clearly brighter than just inside. */
    private fun borderBrighter(lum: IntArray, w: Int, h: Int, q: FloatArray): Boolean {
        val mx = (q[0] + q[2] + q[4] + q[6]) / 4; val my = (q[1] + q[3] + q[5] + q[7]) / 4
        for (e in 0 until 4) {
            val ax = q[2 * e]; val ay = q[2 * e + 1]; val bx = q[2 * ((e + 1) % 4)]; val by = q[2 * ((e + 1) % 4) + 1]
            var nx = by - ay; var ny = ax - bx
            val nl = hypot(nx, ny); if (nl <= 0f) return false
            nx /= nl; ny /= nl
            if (((ax + bx) / 2 - mx) * nx + ((ay + by) / 2 - my) * ny < 0) { nx = -nx; ny = -ny }
            var hits = 0; val count = 30
            for (k in 0 until count) {
                val f = 0.1f + 0.8f * k / (count - 1)
                val px = ax + (bx - ax) * f; val py = ay + (by - ay) * f
                val ix = (px - 2 * nx).roundToInt(); val iy = (py - 2 * ny).roundToInt()
                val ox = (px + 2 * nx).roundToInt(); val oy = (py + 2 * ny).roundToInt()
                if (ix !in 0 until w || iy !in 0 until h || ox !in 0 until w || oy !in 0 until h) continue
                val inside = lum[iy * w + ix]; val outside = lum[oy * w + ox]
                if (outside - inside > 30 && outside > 120) hits++
            }
            if (hits < count / 2) return false
        }
        return true
    }

    /** The largest blue patch's outer corners, as a scanned page shows a card ([find]'s fallback). */
    fun findByPatch(argb: IntArray, w: Int, h: Int): Pair<FloatArray?, Result> {
        val mask = BooleanArray(w * h) { isFrameBlue(argb[it]) }
        // Largest 4-connected blue patch
        val label = IntArray(w * h); val queue = IntArray(w * h)
        var best = 0; var bestN = 0; var cur = 0
        for (start in 0 until w * h) {
            if (!mask[start] || label[start] != 0) continue
            cur++; var head = 0; var tail = 0; queue[tail++] = start; label[start] = cur
            while (head < tail) {
                val i = queue[head++]; val x = i % w; val y = i / w
                if (x > 0 && mask[i - 1] && label[i - 1] == 0) { label[i - 1] = cur; queue[tail++] = i - 1 }
                if (x < w - 1 && mask[i + 1] && label[i + 1] == 0) { label[i + 1] = cur; queue[tail++] = i + 1 }
                if (y > 0 && mask[i - w] && label[i - w] == 0) { label[i - w] = cur; queue[tail++] = i - w }
                if (y < h - 1 && mask[i + w] && label[i + w] == 0) { label[i + w] = cur; queue[tail++] = i + w }
            }
            if (tail > bestN) { bestN = tail; best = cur }
        }
        if (bestN < 0.05f * w * h) return null to Result.NO_FRAME
        // Outer corners: the extremes of x+y and x-y
        var tl = 0; var tr = 0; var br = 0; var bl = 0
        var sMin = Int.MAX_VALUE; var sMax = Int.MIN_VALUE; var dMin = Int.MAX_VALUE; var dMax = Int.MIN_VALUE
        for (i in 0 until w * h) {
            if (label[i] != best) continue
            val x = i % w; val y = i / w; val s = x + y; val d = x - y
            if (s < sMin) { sMin = s; tl = i }; if (s > sMax) { sMax = s; br = i }
            if (d > dMax) { dMax = d; tr = i }; if (d < dMin) { dMin = d; bl = i }
        }
        val q = floatArrayOf(
            (tl % w).toFloat(), (tl / w).toFloat(), (tr % w).toFloat(), (tr / w).toFloat(),
            (br % w).toFloat(), (br / w).toFloat(), (bl % w).toFloat(), (bl / w).toFloat(),
        )
        // The frame should look like a card: about 0.71 wide for its height
        val fw = (hypot(q[2] - q[0], q[3] - q[1]) + hypot(q[4] - q[6], q[5] - q[7])) / 2
        val fh = (hypot(q[6] - q[0], q[7] - q[1]) + hypot(q[4] - q[2], q[5] - q[3])) / 2
        if (fh <= 0f || fw / fh !in 0.55f..0.9f) return null to Result.ODD_SHAPE
        // Blue along all four sides, or it isn't a whole frame (a band and a side of another card, say)
        val sides = edgesBlue({ x, y -> x in 0 until w && y in 0 until h && label[y * w + x] == best }, q)
        if (sides.any { it < 0.6f }) return null to Result.ODD_SHAPE
        // Mostly bare paper inside: a stamp's ring, not a card's frame round its picture
        val paper = BooleanArray(w * h) {
            val p = argb[it]; val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
            min(r, min(g, b)) > 135 && max(r, max(g, b)) - min(r, min(g, b)) < 50
        }
        if (solid(paper, w, h, q) > 0.5f) return null to Result.ODD_SHAPE
        val e = expand(q)
        // A border a little past the scanner's page is filled white, like the card's own border
        val slackX = 0.06f * w; val slackY = 0.06f * h
        for (k in 0 until 4) {
            val x = e[2 * k]; val y = e[2 * k + 1]
            if (x < -slackX || x > w + slackX || y < -slackY || y > h + slackY) return null to Result.FRAME_CUT_OFF
        }
        return e to Result.OK
    }

    /** Pushes the frame's corners out by the white border, along the frame's own edges (so it follows any tilt). */
    fun expand(q: FloatArray): FloatArray {
        val rx = ((q[2] - q[0]) + (q[4] - q[6])) / 2; val ry = ((q[3] - q[1]) + (q[5] - q[7])) / 2
        val dx = ((q[6] - q[0]) + (q[4] - q[2])) / 2; val dy = ((q[7] - q[1]) + (q[5] - q[3])) / 2
        val sx = rx * SIDE; val sy = ry * SIDE; val tx = dx * TOP; val ty = dy * TOP
        return floatArrayOf(
            q[0] - sx - tx, q[1] - sy - ty,
            q[2] + sx - tx, q[3] + sy - ty,
            q[4] + sx + tx, q[5] + sy + ty,
            q[6] - sx + tx, q[7] - sy + ty,
        )
    }

    /**
     * [page] shrunk to [w] by [h] in halving steps. One bilinear step from a phone page to 320 px reads only a few
     * pixels per output pixel and skipped the card's thin side bands (13 of the owner's Tokyo pages failed); each
     * halving averages every pixel, like the prototype's thumbnail (22 of 31 pages trimmed on the laptop probe).
     */
    private fun shrink(page: Bitmap, w: Int, h: Int): Bitmap {
        var cur = page
        while (cur.width / 2 >= w && cur.height / 2 >= h) {
            val next = Bitmap.createScaledBitmap(cur, cur.width / 2, cur.height / 2, true)
            if (cur !== page) cur.recycle()
            cur = next
        }
        if (cur.width == w && cur.height == h) return cur
        val out = Bitmap.createScaledBitmap(cur, w, h, true)
        if (cur !== page && cur !== out) cur.recycle()
        return out
    }

    /**
     * Whether [page] shows a manhole card at all (a large patch of frame blue), even when it can't be trimmed:
     * a card whose code wasn't read must not be taken for a manhole cover (owner's batch, 2026-11-09: 3 were).
     */
    fun looksLikeCard(page: Bitmap): Boolean = detect(page) != Result.NO_FRAME

    /** What [find] makes of [page] looked at small: OK for a whole card, NO_FRAME for no card frame at all. */
    fun detect(page: Bitmap): Result {
        val scale = min(1f, WORK.toFloat() / max(page.width, page.height))
        val sw = max(1, (page.width * scale).roundToInt()); val sh = max(1, (page.height * scale).roundToInt())
        val small = shrink(page, sw, sh)
        val px = IntArray(sw * sh).also { small.getPixels(it, 0, sw, 0, 0, sw, sh) }
        if (small !== page) small.recycle()
        return find(px, sw, sh).second
    }

    /**
     * The top card's four corners in [page]'s pixels (top left, top right, bottom right, bottom left, white border
     * included; they may reach a little past the page), or null (with why) when no whole card is found. The edit
     * screen's Corners (#294) start from these.
     */
    fun corners(page: Bitmap): Pair<FloatArray?, Result> {
        val scale = min(1f, WORK.toFloat() / max(page.width, page.height))
        val sw = max(1, (page.width * scale).roundToInt()); val sh = max(1, (page.height * scale).roundToInt())
        val small = shrink(page, sw, sh)
        val px = IntArray(sw * sh).also { small.getPixels(it, 0, sw, 0, 0, sw, sh) }
        if (small !== page) small.recycle()
        val (corners, why) = find(px, sw, sh)
        if (corners == null) return null to why
        return FloatArray(8) { corners[it] / scale } to why
    }

    /** [page] trimmed to the top card and straightened, or null (with why) to keep the scanner's own crop. */
    fun trim(page: Bitmap): Pair<Bitmap?, Result> {
        val (src, why) = corners(page)
        if (src == null) return null to why
        return trim(page, src)?.let { it to Result.OK } ?: (null to Result.ODD_SHAPE)
    }

    /**
     * [page] cut to the card at [src] (its corners as [corners] gave them) and straightened, or null when they make no
     * shape: the card is not looked for again (2026-12-18: the look took up to 400 ms and ran twice on every photo).
     */
    fun trim(page: Bitmap, src: FloatArray): Bitmap? {
        if (src.size != 8) return null
        val cardH = ((hypot(src[6] - src[0], src[7] - src[1]) + hypot(src[4] - src[2], src[5] - src[3])) / 2)
            .roundToInt().coerceIn(400, PhotoStore.LONG_SIDE)
        val cardW = (cardH * CARD_ASPECT).roundToInt()
        val dst = floatArrayOf(0f, 0f, cardW.toFloat(), 0f, cardW.toFloat(), cardH.toFloat(), 0f, cardH.toFloat())
        val m = Matrix()
        if (!m.setPolyToPoly(src, 0, dst, 0, 4)) return null
        val out = Bitmap.createBitmap(cardW, cardH, Bitmap.Config.ARGB_8888)
        Canvas(out).apply {
            drawColor(android.graphics.Color.WHITE)
            drawBitmap(page, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        }
        return out
    }
}
