package com.aps.passportphoto.core


/** Small move and resize of one makeup item, in face widths. */
data class Nudge(val x: Float = 0f, val y: Float = 0f, val w: Float = 1f, val h: Float = 1f) : java.io.Serializable
data class CaptionLine(val on: Boolean, val text: String) : java.io.Serializable

/**
 * Everything the user has changed about the photo. Immutable, so drawing on a background thread
 * never sees a half-made change, and undo is simply the previous value.
 */
data class Edit(
    // position: 1 = just covers the frame; offsets are fractions of the frame
    val scale: Float = 1f, val offX: Float = 0f, val offY: Float = 0f, val rot: Float = 0f,
    // background
    val cut: Boolean = false, val background: Int = WHITE, val edge: Float = .9f,
    // light
    val brightness: Float = 0f, val contrast: Float = 0f, val warmth: Float = 0f, val saturation: Float = 0f,
    val whiteBalance: Float = 0f, val sharpen: Float = 0f,
    // retouch, 0..100
    val smooth: Float = 0f, val blemish: Float = 0f, val brighten: Float = 0f,
    val foundation: Float = 0f, val powder: Float = 0f,
    val lips: Float = 0f, val lipColor: Int = rgb(176, 42, 66), val lipsAt: Nudge = Nudge(),
    val liner: Float = 0f, val linerTop: Boolean = true, val linerBottom: Boolean = false, val lashes: Float = 0f, val eyesAt: Nudge = Nudge(),
    val brows: Float = 0f, val browsAt: Nudge = Nudge(),
    val blush: Float = 0f, val blushColor: Int = rgb(226, 122, 122), val blushAt: Nudge = Nudge(),
    // clothes
    val attire: Int = 0, val attireX: Float = 0f, val attireY: Float = 0f, val attireSize: Float = 1f,
    // caption
    val caption: Boolean = false, val captionMm: Float = 8f, val captionFull: Boolean = true,
    val captionBack: Int = WHITE, val captionInk: Int = BLACK, val captionFont: Int = 0,
    val captionBold: Boolean = false, val captionSize: Float = 1f, val captionBorder: Boolean = false,
    val lines: List<CaptionLine> = emptyList(),
) : java.io.Serializable {
    val retouched get() = smooth > 0 || blemish > 0 || brighten > 0 || foundation > 0 || powder > 0 || lips > 0 ||
        liner > 0 || lashes > 0 || brows > 0 || blush > 0
    val makeup get() = foundation > 0 || powder > 0 || lips > 0 || liner > 0 || lashes > 0 || brows > 0 || blush > 0
    val lit get() = brightness != 0f || contrast != 0f || warmth != 0f || saturation != 0f || whiteBalance != 0f || sharpen != 0f
}

/** Undo and redo. A run of changes to the same thing (one slider drag) counts as one step. */
class History(private val limit: Int = 60) {
    private val back = ArrayDeque<Edit>(); private val ahead = ArrayDeque<Edit>()
    private var lastKey: String? = null
    val canUndo get() = back.isNotEmpty()
    val canRedo get() = ahead.isNotEmpty()
    fun record(before: Edit, key: String?) {
        if (key == null || key != lastKey) { back.addLast(before); if (back.size > limit) back.removeFirst() }
        ahead.clear(); lastKey = key
    }
    fun endRun() { lastKey = null }
    fun undo(now: Edit): Edit { endRun(); val e = back.removeLastOrNull() ?: return now; ahead.addLast(now); return e }
    fun redo(now: Edit): Edit { endRun(); val e = ahead.removeLastOrNull() ?: return now; back.addLast(now); return e }
    fun clear() { back.clear(); ahead.clear(); endRun() }
}
