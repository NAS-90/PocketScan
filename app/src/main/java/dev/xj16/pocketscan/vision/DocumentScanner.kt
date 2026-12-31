package dev.xj16.pocketscan.vision

import android.graphics.Bitmap
import android.util.Log
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfDouble
import org.opencv.core.MatOfInt
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs

/**
 * The computer-vision core: given a photo of a document, find its four corners
 * and produce a flattened, perspective-corrected, contrast-enhanced scan.
 *
 * Pipeline (all on-device, all OpenCV):
 *   1. Downscale for fast contour work.
 *   2. Mehrere Masken (Randfarbe, Helligkeit/Papier, glatte Flächen, Kanten).
 *   3. Konturen -> Vierecke, bewertet nach Rechteckigkeit, Winkeln,
 *      Kantenunterstützung und Kontrast; bestes Viereck gewinnt.
 *   4. Scale the quad back to full resolution and warp with a perspective
 *      transform to a rectangle.
 *   5. Normalize the image for OCR WITHOUT binarizing: flatten the paper
 *      colour/shadows per channel, pick the channel with the best text
 *      contrast (so blue/yellow/pink paper works), stretch the levels and
 *      sharpen mildly. Hard black/white thresholding destroyed thin letters.
 *
 * If OpenCV is unavailable, or no document-like quad is found, the caller can
 * fall back to the original bitmap — nothing throws.
 */
class DocumentScanner {

    /** Result of a scan attempt. [detected] is false when we used the whole frame. */
    data class Result(
        val bitmap: Bitmap,
        val quad: Quad?,
        val detected: Boolean,
        /** Entzerrtes Farbbild (zweite OCR-Variante); null wenn OpenCV fehlt. */
        val colorBitmap: Bitmap? = null,
    )

    /**
     * Detects the document quad in [source] without warping. Useful for drawing
     * a live overlay. Returns null if OpenCV is unavailable or nothing found.
     */
    fun detectQuad(source: Bitmap): Quad? {
        if (!OpenCvLoader.isAvailable) return null
        val src = Mat()
        return try {
            Utils.bitmapToMat(source, src)
            findDocumentQuad(src)
        } catch (t: Throwable) {
            Log.w(TAG, "detectQuad failed", t)
            null
        } finally {
            src.release()
        }
    }

    /**
     * Full scan: detect + perspective-correct + enhance. Falls back to a
     * lightly enhanced full frame when no quad is found.
     */
    fun scan(source: Bitmap): Result {
        if (!OpenCvLoader.isAvailable) {
            return Result(source, quad = null, detected = false)
        }
        val src = Mat()
        try {
            Utils.bitmapToMat(source, src)
            val quad = findDocumentQuad(src)
            val base = if (quad != null) warpPerspective(src, quad) else src.clone()
            val sized = fitSize(base)
            base.release()
            val gray = normalizeGray(sized)
            val grayBmp = matToBitmap(gray)
            gray.release()
            val colorBmp = matToBitmap(sized)
            sized.release()
            return Result(grayBmp, quad, detected = quad != null, colorBitmap = colorBmp)
        } catch (t: Throwable) {
            Log.w(TAG, "scan failed; returning original frame", t)
            return Result(source, quad = null, detected = false)
        } finally {
            src.release()
        }
    }

    /**
     * Normalisiertes Graubild des GANZEN Fotos (ohne Zuschnitt). Dient der
     * Pipeline als Sicherheitsnetz, falls der Zuschnitt Text abgeschnitten hat.
     */
    fun fullFrame(source: Bitmap): Bitmap? {
        if (!OpenCvLoader.isAvailable) return null
        val src = Mat()
        return try {
            Utils.bitmapToMat(source, src)
            val sized = fitSize(src)
            val gray = normalizeGray(sized)
            sized.release()
            matToBitmap(gray).also { gray.release() }
        } catch (t: Throwable) {
            Log.w(TAG, "fullFrame failed", t)
            null
        } finally {
            src.release()
        }
    }

    // --- internals -----------------------------------------------------------

    /**
     * Findet das beste belegartige Viereck (Koordinaten des Originalbilds).
     *
     * Mehrere Masken liefern Kandidaten, die danach bewertet werden:
     *  - Farbabstand zum Randbereich des Fotos (Untergrund = Rand),
     *  - hell + wenig Sättigung (Papier) und Otsu auf Helligkeit/Grau,
     *  - glatte, helle Flächen (Papier ist glatt, Holz/Couch texturiert),
     *  - Kanten (wie bisher).
     * Bewertung: Rechteckigkeit, Winkel, Kantenunterstützung entlang des
     * Randes, Kontrast innen/außen, kein Anliegen an drei Bildrändern.
     * Ohne sicheren Kandidaten wird aus der dunklen Schrift eine Hülle
     * gebildet; geht auch das nicht, kommt null (= ganzes Bild).
     */
    private fun findDocumentQuad(srcRgba: Mat): Quad? {
        val fullW = srcRgba.cols().toDouble()
        val fullH = srcRgba.rows().toDouble()
        if (fullW < 20 || fullH < 20) return null

        val mats = ArrayList<Mat>()
        fun mat(): Mat = Mat().also { mats.add(it) }
        try {
            val scale = (PROCESS_MAX / maxOf(fullW, fullH)).coerceAtMost(1.0)
            val small = mat()
            Imgproc.resize(srcRgba, small, Size(fullW * scale, fullH * scale), 0.0, 0.0, Imgproc.INTER_AREA)
            val rgb = mat()
            Imgproc.cvtColor(small, rgb, Imgproc.COLOR_RGBA2RGB)
            val gray = mat()
            Imgproc.cvtColor(rgb, gray, Imgproc.COLOR_RGB2GRAY)
            val sh = gray.rows()
            val sw = gray.cols()
            val longest = maxOf(sh, sw)

            // Kantenkarte (adaptive Schwellen) für die Kantenunterstützung.
            val gray15 = mat()
            Imgproc.GaussianBlur(gray, gray15, Size(0.0, 0.0), 1.5)
            val edges = mat()
            val hi = gradientPercentile(gray15, 0.93).coerceAtLeast(30.0)
            Imgproc.Canny(gray15, edges, hi * 0.12, hi * 0.3)
            Imgproc.dilate(edges, edges, Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 5.0)))
            val edgeBytes = ByteArray(sw * sh)
            edges.get(0, 0, edgeBytes)

            val blurRgb = mat()
            Imgproc.GaussianBlur(rgb, blurRgb, Size(0.0, 0.0), 2.0)
            val hsv = mat()
            Imgproc.cvtColor(blurRgb, hsv, Imgproc.COLOR_RGB2HSV)
            val hsvCh = ArrayList<Mat>()
            Core.split(hsv, hsvCh)
            mats.addAll(hsvCh)
            val sat = hsvCh[1]
            val value = hsvCh[2]
            val gray2 = mat()
            Imgproc.GaussianBlur(gray, gray2, Size(0.0, 0.0), 2.0)

            val masks = ArrayList<Mat>()

            // 1) Farbabstand zur Randfarbe
            masks.add(borderDistanceMask(blurRgb, sw, sh, mats))

            // 2) Helligkeit (Otsu) und "Papierigkeit" = V - 1.2*S
            val mV = mat()
            val tv = Imgproc.threshold(value, mV, 0.0, 255.0, Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU)
            masks.add(mV)
            val paperness = mat()
            Core.addWeighted(value, 1.0, sat, -1.2, 0.0, paperness)
            val mP = mat()
            Imgproc.threshold(paperness, mP, 0.0, 255.0, Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU)
            masks.add(mP)

            // 3) Otsu auf Grau
            val mG = mat()
            Imgproc.threshold(gray2, mG, 0.0, 255.0, Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU)
            masks.add(mG)

            // 4) glatt (geringe lokale Streuung) und hell
            val f = mat()
            gray.convertTo(f, CvType.CV_32F)
            val mu = mat()
            Imgproc.GaussianBlur(f, mu, Size(0.0, 0.0), 4.0)
            val f2 = mat()
            Core.multiply(f, f, f2)
            val mu2 = mat()
            Imgproc.GaussianBlur(f2, mu2, Size(0.0, 0.0), 4.0)
            val muSq = mat()
            Core.multiply(mu, mu, muSq)
            val varM = mat()
            Core.subtract(mu2, muSq, varM)
            Core.max(varM, Scalar(0.0), varM)
            val sd = mat()
            Core.sqrt(varM, sd)
            val sd8 = mat()
            sd.convertTo(sd8, CvType.CV_8U, 8.0)
            val mSmooth = mat()
            Imgproc.threshold(sd8, mSmooth, 0.0, 255.0, Imgproc.THRESH_BINARY_INV or Imgproc.THRESH_OTSU)
            val mBright = mat()
            Imgproc.threshold(value, mBright, tv * 0.8, 255.0, Imgproc.THRESH_BINARY)
            val mS = mat()
            Core.bitwise_and(mSmooth, mBright, mS)
            masks.add(mS)

            // 5) Kanten, geschlossen
            val mC = mat()
            Imgproc.Canny(gray2, mC, 40.0, 120.0)
            Imgproc.dilate(mC, mC, Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0)), Point(-1.0, -1.0), 2)
            Imgproc.morphologyEx(mC, mC, Imgproc.MORPH_CLOSE, Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(9.0, 9.0)))
            masks.add(mC)

            var best: Array<Point>? = null
            var bestScore = MIN_CANDIDATE_SCORE
            var k = maxOf(3, (0.012 * longest).toInt())
            if (k % 2 == 0) k += 1
            val openK = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(k.toDouble(), k.toDouble()))
            val closeK = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size((2 * k + 1).toDouble(), (2 * k + 1).toDouble()))
            mats.add(openK); mats.add(closeK)

            for (raw in masks) {
                val m = mat()
                Imgproc.morphologyEx(raw, m, Imgproc.MORPH_OPEN, openK)
                Imgproc.morphologyEx(m, m, Imgproc.MORPH_CLOSE, closeK)
                val contours = ArrayList<MatOfPoint>()
                val hier = mat()
                Imgproc.findContours(m, contours, hier, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
                contours.sortByDescending { Imgproc.contourArea(it) }
                for (c in contours.take(4)) {
                    if (Imgproc.contourArea(c) < 0.06 * sw * sh) continue
                    val (quad, hullArea) = quadFromContour(c) ?: continue
                    val score = scoreQuad(quad, hullArea, gray, edgeBytes, sw, sh, mats)
                    if (score > bestScore) {
                        bestScore = score
                        best = quad
                    }
                }
                contours.forEach { it.release() }
            }

            if (best == null) best = textHullQuad(gray, sw, sh, mats)
            val chosen = best ?: return null

            // Leicht nach außen weiten (2 %), damit am Rand nichts abgeschnitten wird.
            val cx = chosen.sumOf { it.x } / 4.0
            val cy = chosen.sumOf { it.y } / 4.0
            val grown = chosen.map {
                Point(
                    (cx + (it.x - cx) * PAD_FACTOR).coerceIn(0.0, sw - 1.0),
                    (cy + (it.y - cy) * PAD_FACTOR).coerceIn(0.0, sh - 1.0),
                )
            }
            return Quad.ordered(grown.map { PointF2(it.x / scale, it.y / scale) })
        } finally {
            mats.forEach { it.release() }
        }
    }

    /** p-Quantil (0..1) der Gradientenstärke eines 8-bit-Graubilds. */
    private fun gradientPercentile(gray: Mat, p: Double): Double {
        val gx = Mat()
        val gy = Mat()
        Imgproc.Sobel(gray, gx, CvType.CV_32F, 1, 0)
        Imgproc.Sobel(gray, gy, CvType.CV_32F, 0, 1)
        val mag = Mat()
        Core.magnitude(gx, gy, mag)
        val mag8 = Mat()
        mag.convertTo(mag8, CvType.CV_8U)
        val bytes = ByteArray(mag8.rows() * mag8.cols())
        mag8.get(0, 0, bytes)
        val hist = IntArray(256)
        for (b in bytes) hist[b.toInt() and 0xFF]++
        gx.release(); gy.release(); mag.release(); mag8.release()
        val target = (bytes.size * p).toInt()
        var acc = 0
        for (i in 0..255) {
            acc += hist[i]
            if (acc >= target) return i.toDouble()
        }
        return 255.0
    }

    /**
     * Maske der Pixel, deren Farbe (Lab) deutlich von der Randfarbe des Fotos
     * abweicht. Der Untergrund (Couch, Holz, Tisch) liegt fast immer am Rand.
     */
    private fun borderDistanceMask(blurRgb: Mat, w: Int, h: Int, mats: ArrayList<Mat>): Mat {
        val lab = Mat().also { mats.add(it) }
        Imgproc.cvtColor(blurRgb, lab, Imgproc.COLOR_RGB2Lab)
        val data = ByteArray(w * h * 3)
        lab.get(0, 0, data)
        val b = (0.06 * minOf(w, h)).toInt().coerceAtLeast(2)
        fun onRing(x: Int, y: Int) = x < b || y < b || x >= w - b || y >= h - b

        val ringL = ArrayList<Int>(); val ringA = ArrayList<Int>(); val ringB = ArrayList<Int>()
        for (y in 0 until h) for (x in 0 until w) {
            if (!onRing(x, y)) continue
            val i = (y * w + x) * 3
            ringL.add(data[i].toInt() and 0xFF); ringA.add(data[i + 1].toInt() and 0xFF); ringB.add(data[i + 2].toInt() and 0xFF)
        }
        fun median(l: ArrayList<Int>): Double { l.sort(); return l[l.size / 2].toDouble() }
        val mL = median(ringL); val mA = median(ringA); val mB = median(ringB)

        val spread = DoubleArray(ringL.size) { i ->
            val dl = ringL[i] - mL; val da = ringA[i] - mA; val db = ringB[i] - mB
            Math.sqrt(dl * dl + da * da + db * db)
        }
        spread.sort()
        val thr0 = spread[(spread.size * 0.95).toInt().coerceAtMost(spread.size - 1)] + 4.0

        val d8 = ByteArray(w * h)
        for (i in 0 until w * h) {
            val dl = (data[i * 3].toInt() and 0xFF) - mL
            val da = (data[i * 3 + 1].toInt() and 0xFF) - mA
            val db = (data[i * 3 + 2].toInt() and 0xFF) - mB
            val d = Math.sqrt(dl * dl + da * da + db * db) * 4.0
            d8[i] = d.coerceAtMost(255.0).toInt().toByte()
        }
        val dMat = Mat(h, w, CvType.CV_8UC1).also { mats.add(it) }
        dMat.put(0, 0, d8)
        val tmp = Mat().also { mats.add(it) }
        val otsu = Imgproc.threshold(dMat, tmp, 0.0, 255.0, Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU)
        val mask = Mat().also { mats.add(it) }
        Imgproc.threshold(dMat, mask, maxOf(otsu, thr0 * 4.0), 255.0, Imgproc.THRESH_BINARY)
        return mask
    }

    /** Konvexe Hülle der Kontur als Viereck (4 Punkte) plus Hüllenfläche; null bei Entartung. */
    private fun quadFromContour(c: MatOfPoint): Pair<Array<Point>, Double>? {
        val hullIdx = MatOfInt()
        Imgproc.convexHull(c, hullIdx)
        val pts = c.toArray()
        val hullPts = hullIdx.toArray().map { pts[it] }.toTypedArray()
        hullIdx.release()
        if (hullPts.size < 3) return null
        val hull = MatOfPoint2f(*hullPts)
        val hullArea = abs(Imgproc.contourArea(hull))
        val peri = Imgproc.arcLength(hull, true)
        var quad: Array<Point>? = null
        for (eps in doubleArrayOf(0.015, 0.025, 0.04, 0.06)) {
            val approx = MatOfPoint2f()
            Imgproc.approxPolyDP(hull, approx, eps * peri, true)
            val a = approx.toArray()
            approx.release()
            if (a.size == 4) { quad = a; break }
        }
        if (quad == null) {
            val r = Imgproc.minAreaRect(hull)
            val box = Array(4) { Point() }
            r.points(box)
            quad = box
        }
        hull.release()
        return quad to hullArea
    }

    /** Bewertung eines Kandidaten (0..1); -1 = unbrauchbar. */
    private fun scoreQuad(
        q: Array<Point>, hullArea: Double, gray: Mat, edgeBytes: ByteArray,
        w: Int, h: Int, mats: ArrayList<Mat>,
    ): Double {
        val qMat = MatOfPoint(*q.map { Point(it.x.toInt().toDouble(), it.y.toInt().toDouble()) }.toTypedArray())
        try {
            if (!Imgproc.isContourConvex(qMat)) return -1.0
            val qa = abs(Imgproc.contourArea(qMat))
            val frac = qa / (w.toDouble() * h)
            if (frac < 0.08 || frac > 0.97) return -1.0

            // Winkel nahe 90°
            for (i in 0 until 4) {
                val p = q[i]; val a = q[(i + 3) % 4]; val b = q[(i + 1) % 4]
                val v1x = a.x - p.x; val v1y = a.y - p.y
                val v2x = b.x - p.x; val v2y = b.y - p.y
                val cos = (v1x * v2x + v1y * v2y) / (Math.hypot(v1x, v1y) * Math.hypot(v2x, v2y) + 1e-9)
                val ang = Math.toDegrees(Math.acos(cos.coerceIn(-1.0, 1.0)))
                if (abs(ang - 90.0) > 38.0) return -1.0
            }
            val fill = minOf(hullArea, qa) / maxOf(hullArea, qa)

            val m = (0.015 * maxOf(w, h)).toInt()
            val touching = q.count { it.x < m || it.y < m || it.x > w - m || it.y > h - m }
            if (touching >= 3) return -1.0

            // Kontrast innen/außen
            val mi = Mat.zeros(h, w, CvType.CV_8UC1)
            Imgproc.fillConvexPoly(mi, qMat, Scalar(255.0))
            val k = (0.03 * maxOf(w, h)).toInt().coerceAtLeast(2)
            val dil = Mat()
            Imgproc.dilate(mi, dil, Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size((2 * k + 1).toDouble(), (2 * k + 1).toDouble())))
            val ring = Mat()
            Core.subtract(dil, mi, ring)
            val er = Mat()
            Imgproc.erode(mi, er, Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size((k + 1).toDouble(), (k + 1).toDouble())))
            val ok = Core.countNonZero(ring) > 0 && Core.countNonZero(er) > 0
            val contrast = if (ok) {
                minOf(abs(Core.mean(gray, er).`val`[0] - Core.mean(gray, ring).`val`[0]) / 60.0, 1.0)
            } else {
                mi.release(); dil.release(); ring.release(); er.release()
                return -1.0
            }
            mi.release(); dil.release(); ring.release(); er.release()

            val es = edgeSupport(q, edgeBytes, w, h)
            return fill * (0.3 + 0.7 * es) * (0.5 + 0.5 * contrast) * (0.6 + 0.4 * minOf(frac / 0.5, 1.0))
        } finally {
            qMat.release()
        }
    }

    /** Anteil des Viereck-Randes, der auf (erweiterten) Kanten liegt. */
    private fun edgeSupport(q: Array<Point>, edges: ByteArray, w: Int, h: Int): Double {
        var total = 0
        var hit = 0
        for (i in 0 until 4) {
            val a = q[i]; val b = q[(i + 1) % 4]
            val n = maxOf((Math.hypot(b.x - a.x, b.y - a.y) / 3.0).toInt(), 2)
            for (s in 0..n) {
                val t = s.toDouble() / n
                val x = Math.round(a.x + (b.x - a.x) * t).toInt()
                val y = Math.round(a.y + (b.y - a.y) * t).toInt()
                if (x < 0 || y < 0 || x >= w || y >= h) continue
                total++
                if (edges[y * w + x].toInt() != 0) hit++
            }
        }
        return if (total == 0) 0.0 else hit.toDouble() / total
    }

    /**
     * Notlösung für Papier, das sich kaum vom Untergrund abhebt: Hülle um die
     * dunkle Schrift, rundum etwas erweitert.
     */
    private fun textHullQuad(gray: Mat, w: Int, h: Int, mats: ArrayList<Mat>): Array<Point>? {
        val loc = Mat().also { mats.add(it) }
        Imgproc.GaussianBlur(gray, loc, Size(0.0, 0.0), 12.0)
        val fine = Mat().also { mats.add(it) }
        Imgproc.GaussianBlur(gray, fine, Size(0.0, 0.0), 1.0)
        val diff = Mat().also { mats.add(it) }
        Core.subtract(loc, fine, diff) // positiver Anteil: Pixel dunkler als die Umgebung
        val tm = Mat().also { mats.add(it) }
        Imgproc.threshold(diff, tm, 28.0, 255.0, Imgproc.THRESH_BINARY)
        var kk = (0.04 * maxOf(w, h)).toInt().coerceAtLeast(3)
        if (kk % 2 == 0) kk += 1
        val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(kk.toDouble(), kk.toDouble()))
        Imgproc.morphologyEx(tm, tm, Imgproc.MORPH_CLOSE, kernel)
        kernel.release()
        val contours = ArrayList<MatOfPoint>()
        val hier = Mat().also { mats.add(it) }
        Imgproc.findContours(tm, contours, hier, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
        val biggest = contours.maxByOrNull { Imgproc.contourArea(it) }
        var result: Array<Point>? = null
        if (biggest != null && Imgproc.contourArea(biggest) > 0.03 * w * h) {
            val r = Imgproc.minAreaRect(MatOfPoint2f(*biggest.toArray()))
            val pad = 0.07 * maxOf(r.size.width, r.size.height)
            val grown = org.opencv.core.RotatedRect(r.center, Size(r.size.width + 2 * pad, r.size.height + 2 * pad), r.angle)
            val box = Array(4) { Point() }
            grown.points(box)
            val area = abs(Imgproc.contourArea(MatOfPoint2f(*box)))
            if (area / (w.toDouble() * h) in 0.06..0.9) result = box
        }
        contours.forEach { it.release() }
        return result
    }

    /** Warps [srcRgba] so [quad] becomes an axis-aligned rectangle. */
    private fun warpPerspective(srcRgba: Mat, quad: Quad): Mat {
        val w = quad.targetWidth().coerceAtLeast(1.0)
        val h = quad.targetHeight().coerceAtLeast(1.0)

        val srcPts = MatOfPoint2f(
            Point(quad.topLeft.x, quad.topLeft.y),
            Point(quad.topRight.x, quad.topRight.y),
            Point(quad.bottomRight.x, quad.bottomRight.y),
            Point(quad.bottomLeft.x, quad.bottomLeft.y),
        )
        val dstPts = MatOfPoint2f(
            Point(0.0, 0.0),
            Point(w - 1, 0.0),
            Point(w - 1, h - 1),
            Point(0.0, h - 1),
        )
        val transform = Imgproc.getPerspectiveTransform(srcPts, dstPts)
        val out = Mat()
        Imgproc.warpPerspective(srcRgba, out, transform, Size(w, h))
        srcPts.release()
        dstPts.release()
        transform.release()
        return out
    }

    /** Skaliert so, dass die Schrift für die OCR groß genug (>= MIN_WIDTH) und nicht riesig (<= MAX_SIDE) ist. */
    private fun fitSize(rgba: Mat): Mat {
        val w = rgba.cols().toDouble()
        val h = rgba.rows().toDouble()
        val out = Mat()
        when {
            maxOf(w, h) > MAX_SIDE -> {
                val f = MAX_SIDE / maxOf(w, h)
                Imgproc.resize(rgba, out, Size(w * f, h * f), 0.0, 0.0, Imgproc.INTER_AREA)
            }
            w < MIN_WIDTH -> {
                val f = MIN_WIDTH / w
                Imgproc.resize(rgba, out, Size(w * f, h * f), 0.0, 0.0, Imgproc.INTER_CUBIC)
            }
            else -> rgba.copyTo(out)
        }
        return out
    }

    /**
     * Gleicht Papierfarbe und Schatten aus (Hintergrund = Weiß), wählt den
     * Farbkanal mit dem besten Schrift-Kontrast und dehnt die Helligkeitswerte.
     * Ergebnis: 8-bit Graustufen, KEINE Binarisierung.
     */
    private fun normalizeGray(rgba: Mat): Mat {
        val rgb = Mat()
        Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)
        val channels = ArrayList<Mat>()
        Core.split(rgb, channels)
        val gray = Mat()
        Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)

        // Graustufen sind der Standard; ein Farbkanal gewinnt nur bei klar besserem Kontrast.
        var best = flattenBackground(gray)
        var bestStd = stdDev(best)
        for (ch in channels) {
            val flat = flattenBackground(ch)
            val s = stdDev(flat)
            if (s > bestStd * CHANNEL_MARGIN) {
                best.release()
                best = flat
                bestStd = s
            } else {
                flat.release()
            }
        }

        // Level-Stretch: dunkelster Wert -> 0, Papier -> 255.
        val mm = Core.minMaxLoc(best)
        val low = (mm.minVal + 15.0).coerceIn(10.0, 140.0)
        val high = 235.0
        val alpha = 255.0 / (high - low)
        val stretched = Mat()
        best.convertTo(stretched, -1, alpha, -low * alpha)

        // Leichtes Nachschärfen (Unsharp Mask).
        val blur = Mat()
        Imgproc.GaussianBlur(stretched, blur, Size(0.0, 0.0), 1.5)
        val sharp = Mat()
        Core.addWeighted(stretched, 1.5, blur, -0.5, 0.0, sharp)

        rgb.release()
        channels.forEach { it.release() }
        gray.release()
        best.release()
        stretched.release()
        blur.release()
        return sharp
    }

    /** Teilt den Kanal durch seinen (geschätzten) Papier-Hintergrund. */
    private fun flattenBackground(channel: Mat): Mat {
        val small = Mat()
        Imgproc.resize(channel, small, Size(), 0.25, 0.25, Imgproc.INTER_AREA)
        val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(5.0, 5.0))
        val dilated = Mat()
        Imgproc.dilate(small, dilated, kernel)
        val smooth = Mat()
        Imgproc.medianBlur(dilated, smooth, 21)
        val bg = Mat()
        Imgproc.resize(smooth, bg, channel.size(), 0.0, 0.0, Imgproc.INTER_LINEAR)
        val out = Mat()
        Core.divide(channel, bg, out, 255.0)
        small.release()
        kernel.release()
        dilated.release()
        smooth.release()
        bg.release()
        return out
    }

    private fun stdDev(m: Mat): Double {
        val mean = MatOfDouble()
        val std = MatOfDouble()
        Core.meanStdDev(m, mean, std)
        val v = std.toArray()[0]
        mean.release()
        std.release()
        return v
    }

    private fun matToBitmap(mat: Mat): Bitmap {
        // Ensure 4-channel RGBA for a valid ARGB_8888 bitmap.
        val rgba = if (mat.type() == CvType.CV_8UC4) {
            mat
        } else {
            Mat().also { Imgproc.cvtColor(mat, it, Imgproc.COLOR_GRAY2RGBA) }
        }
        val bmp = Bitmap.createBitmap(rgba.cols(), rgba.rows(), Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(rgba, bmp)
        if (rgba !== mat) rgba.release()
        return bmp
    }

    companion object {
        private const val TAG = "DocumentScanner"

        /** Longest side (px) used during contour detection. */
        private const val PROCESS_MAX = 900.0

        /** Mindestwert, den ein Kandidat in der Bewertung erreichen muss. */
        private const val MIN_CANDIDATE_SCORE = 0.30

        /** Das erkannte Viereck wird um diesen Faktor nach außen geweitet. */
        private const val PAD_FACTOR = 1.02

        /** Mindestbreite (px) für die OCR; kleinere Scans werden hochskaliert. */
        private const val MIN_WIDTH = 1200.0

        /** Größte erlaubte Seitenlänge (px); größere Bilder werden verkleinert. */
        private const val MAX_SIDE = 4000.0

        /** Ein Farbkanal muss den Graukanal um 10 % im Kontrast übertreffen. */
        private const val CHANNEL_MARGIN = 1.10

        @Suppress("unused")
        private val WHITE = Scalar(255.0, 255.0, 255.0, 255.0)
    }
}
