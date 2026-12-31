package io.github.ardakazanci.powershatter.capture

import io.github.ardakazanci.powershatter.engine.ShatterKind
import io.github.ardakazanci.powershatter.engine.Vec
import java.awt.Rectangle

/**
 * Text that was removed from an editor. The crack starts at [origin], and [area] is what the editor
 * showed at the time.
 */
class Deletion(val kind: ShatterKind, val glyphs: List<CapturedGlyph>, val origin: Vec, val area: Rectangle)
