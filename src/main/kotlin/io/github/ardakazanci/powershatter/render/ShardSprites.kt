package io.github.ardakazanci.powershatter.render

import io.github.ardakazanci.powershatter.capture.CapturedGlyph
import io.github.ardakazanci.powershatter.engine.Piece
import io.github.ardakazanci.powershatter.engine.cutGlass
import java.awt.AlphaComposite
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.random.Random

/** An image of one piece. It's drawn at device resolution, so it stays sharp on HiDPI displays. */
class ShardSprite(val image: BufferedImage, val scale: Double, val centerX: Double, val centerY: Double) {
    /** Distance from the center to the furthest corner, in user space. */
    val radius: Double = hypot(
        max(centerX, image.width / scale - centerX),
        max(centerY, image.height / scale - centerY),
    )
}

/** Cuts characters into sprites and keeps the most recently used ones. Use only on the EDT. */
class ShardSprites(private val random: Random = Random.Default) {
    private data class Key(
        val text: String,
        val font: Font,
        val color: Int,
        val scale: Double,
        val width: Double,
        val lineHeight: Int,
        val maxPieces: Int,
        val variant: Int,
    )

    private val cache = object : LinkedHashMap<Key, List<Pair<Piece, ShardSprite>>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<Key, List<Pair<Piece, ShardSprite>>>) = size > MAX_CACHED
    }

    val cachedCount: Int get() = cache.size

    /** Uses at most [maxPieces] pieces, and at least three when that allows it. */
    fun get(glyph: CapturedGlyph, scale: Double, maxPieces: Int = MAX_PIECES): List<Pair<Piece, ShardSprite>> {
        // A few variants for each character, so repeated ones don't all break the same way.
        val variant = random.nextInt(VARIANTS)
        val key = Key(glyph.text, glyph.font, glyph.color.rgb, scale, glyph.width, glyph.lineHeight, maxPieces, variant)
        return cache.getOrPut(key) {
            val count = random.nextInt(minOf(MIN_PIECES, maxPieces), maxPieces + 1)
            val pieces = cutGlass(glyph.width, glyph.lineHeight.toDouble(), count, random)
            pieces.map { it to draw(glyph, it, scale) }
        }
    }

    /** The character in one piece and without glass, for fading. */
    fun whole(glyph: CapturedGlyph, scale: Double): List<Pair<Piece, ShardSprite>> {
        val key = Key(glyph.text, glyph.font, glyph.color.rgb, scale, glyph.width, glyph.lineHeight, maxPieces = 0, variant = 0)
        return cache.getOrPut(key) {
            cutGlass(glyph.width, glyph.lineHeight.toDouble(), 1, random).map { it to draw(glyph, it, scale, isGlass = false) }
        }
    }

    /**
     * The resolution to draw sprites at. On a HiDPI display, a deletion that covers many lines gets half,
     * because drawing time grows with the number of pixels.
     */
    fun scaleFor(glyphs: List<CapturedGlyph>, displayScale: Double): Double {
        val pixels = glyphs.sumOf { it.width * it.lineHeight } * displayScale * displayScale
        return if (pixels > MAX_SHARP_PIXELS && displayScale >= 2) displayScale / 2 else displayScale
    }

    fun clear() = cache.clear()

    private fun draw(glyph: CapturedGlyph, piece: Piece, scale: Double, isGlass: Boolean = true): ShardSprite {
        // Start on a whole device pixel, with a margin for smooth edges.
        val left = floor(piece.outline.minOf { it.x } * scale - MARGIN) / scale
        val top = floor(piece.outline.minOf { it.y } * scale - MARGIN) / scale
        val width = ceil((piece.outline.maxOf { it.x } - left) * scale + MARGIN).toInt()
        val height = ceil((piece.outline.maxOf { it.y } - top) * scale + MARGIN).toInt()

        val outline = Path2D.Double().apply {
            piece.outline.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
            closePath()
        }
        fun layer(paint: Graphics2D.() -> Unit): BufferedImage {
            val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE)
            val g = image.createGraphics()
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
                g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON)
                g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
                g.scale(scale, scale)
                g.translate(-left, -top)
                g.paint()
            } finally {
                g.dispose()
            }
            return image
        }

        val letter = layer {
            color = glyph.color
            font = glyph.font
            drawString(glyph.text, 0, glyph.ascent)
            // Clipping isn't smooth in Java2D, so cut the letter with a compositing rule instead.
            composite = AlphaComposite.DstIn
            drawImage(layer { color = Color.BLACK; fill(outline) }, left, top, scale)
        }
        val image = if (!isGlass) letter else layer {
            color = glyph.color.withAlpha(GLASS_ALPHA)
            fill(outline)
            drawImage(letter, left, top, scale)
            color = glyph.color.withAlpha(EDGE_ALPHA)
            stroke = BasicStroke((1 / scale).toFloat())
            draw(outline)
        }
        return ShardSprite(image, scale, piece.center.x - left, piece.center.y - top)
    }

    private fun Graphics2D.drawImage(image: BufferedImage, x: Double, y: Double, scale: Double) {
        val saved = transform
        translate(x, y)
        scale(1 / scale, 1 / scale)
        drawImage(image, 0, 0, null)
        transform = saved
    }

    private fun Color.withAlpha(alpha: Int) = Color(red, green, blue, alpha)

    companion object {
        const val MIN_PIECES = 3
        const val MAX_PIECES = 6
        const val MAX_CACHED = 256
        const val MAX_SHARP_PIXELS = 300_000
        private const val VARIANTS = 4
        private const val MARGIN = 1
        private const val GLASS_ALPHA = 28
        private const val EDGE_ALPHA = 90
    }
}
