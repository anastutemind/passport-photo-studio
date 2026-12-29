package com.aps.passportphoto.core


/** What an online form accepts. Zero means "no limit known". */
data class OnlineSpec(val w: Int, val h: Int, val minKb: Int = 0, val maxKb: Int = 0) {
    val valid get() = w in 50..4000 && h in 50..4000 && (maxKb == 0 || minKb < maxKb)
    companion object {
        /** What exam and bank forms in India usually ask of a signature. */
        val signature = OnlineSpec(140, 60, 10, 20)
        /** From the four boxes on screen: width, height, least and most KB. Empty means no limit. */
        fun typed(t: List<String>) = t.map { it.toIntOrNull() ?: 0 }.let { OnlineSpec(it[0], it[1], it[2], it[3]) }
    }
    fun typed() = listOf(w, h, minKb, maxKb).map { if (it == 0) "" else "$it" }
}

/**
 * One document photo. Head sizes are chin to crown in millimetres, as the issuing office states them;
 * [crown] is where the crown should sit, as a fraction of the photo height from the top.
 * [strict] marks documents whose office asks for a photo that software has not altered.
 */
data class DocSpec(
    val id: String, val country: String, val name: String,
    val w: Float, val h: Float, val headMin: Float, val headMax: Float, val crown: Float,
    val background: Int = WHITE, val backgroundName: String = "White",
    val strict: Boolean = true, val online: OnlineSpec? = null, val note: String? = null,
    val inches: Boolean = false,
) {
    val headIdeal get() = (headMin + headMax) / 2f
    val aspect get() = w / h
    val size get() = if (inches) "2 × 2 in" else "${mm(w)} × ${mm(h)} mm"
    val title get() = if (country.isEmpty()) name else "$country $name"
}

/** The same document in the shape of an online form: the height stays, the sides move. */
fun DocSpec.shaped(o: OnlineSpec) = copy(w = h * o.w / o.h)

/** To a tenth of a millimetre, so a head just over the limit never reads as if it were inside. */
fun tenth(v: Float): String = mm(kotlin.math.round(v * 10) / 10f)
fun mm(v: Float): String = if (v % 1f == 0f) v.toInt().toString() else v.toString()

object Docs {
    private val LIGHT_GREY = rgb(232, 233, 235)
    private const val NO_EDITS = "The office asks for a photo that software has not altered."

    val all = listOf(
        DocSpec("in-passport", "India", "passport", 35f, 45f, 36f, 38f, .07f, online = OnlineSpec(630, 810, 10, 250),
            note = "The face should fill 80 to 85% of the photo. No glasses. $NO_EDITS"),
        DocSpec("in-visa", "India", "visa and OCI", 50.8f, 50.8f, 25f, 35f, .14f, online = OnlineSpec(600, 600, 10, 300), inches = true,
            note = "Square photo, plain light background, no border."),
        DocSpec("in-pan", "India", "PAN card", 25f, 35f, 22f, 27f, .10f, online = OnlineSpec(213, 213, 0, 30),
            note = "Portals differ on file size, so check the one you use."),
        DocSpec("in-form", "India", "exam or job form", 35f, 45f, 30f, 36f, .09f, strict = false, online = OnlineSpec(200, 230, 20, 50),
            note = "Each notice sets its own size. You can change the pixels and KB when you save."),
        DocSpec("us", "USA", "passport and visa", 50.8f, 50.8f, 25f, 35f, .14f, online = OnlineSpec(600, 600, 0, 240), inches = true,
            note = "No glasses. $NO_EDITS"),
        DocSpec("uk", "UK", "passport", 35f, 45f, 29f, 34f, .10f, background = LIGHT_GREY, backgroundName = "Light grey", online = OnlineSpec(900, 1157, 50, 10000),
            note = "Use a plain light background. $NO_EDITS"),
        DocSpec("schengen", "Schengen", "visa", 35f, 45f, 32f, 36f, .09f, background = LIGHT_GREY, backgroundName = "Light grey"),
        DocSpec("de", "Germany", "passport and ID", 35f, 45f, 32f, 36f, .09f, background = LIGHT_GREY, backgroundName = "Light grey",
            note = "Since 2025, German offices take only digital photos sent by a certified photographer. Use this size for other needs."),
        DocSpec("fr", "France", "passport and ID", 35f, 45f, 32f, 36f, .09f, background = LIGHT_GREY, backgroundName = "Light grey"),
        DocSpec("ca", "Canada", "passport", 50f, 70f, 31f, 36f, .19f, note = "The photographer's stamp is needed on the back. $NO_EDITS"),
        DocSpec("au", "Australia", "passport", 35f, 45f, 32f, 36f, .09f, background = LIGHT_GREY, backgroundName = "Light grey", note = "The passport office does not recommend photo apps."),
        DocSpec("cn", "China", "visa", 33f, 48f, 28f, 33f, .09f, online = OnlineSpec(354, 472, 40, 120)),
        DocSpec("jp", "Japan", "passport and visa", 35f, 45f, 32f, 36f, .09f),
        DocSpec("ae", "UAE", "visa", 43f, 55f, 32f, 40f, .10f, online = OnlineSpec(300, 369)),
        DocSpec("sa", "Saudi Arabia", "e-visa", 50.8f, 50.8f, 25f, 35f, .14f, online = OnlineSpec(200, 200, 5, 100), inches = true),
        DocSpec("pk", "Pakistan", "passport and NICOP", 35f, 45f, 30f, 36f, .09f),
        DocSpec("my", "Malaysia", "visa", 35f, 50f, 30f, 35f, .11f),
        DocSpec("g-3545", "", "35 × 45 mm photo", 35f, 45f, 30f, 36f, .09f, strict = false),
        DocSpec("g-22", "", "2 × 2 in photo", 50.8f, 50.8f, 25f, 35f, .14f, strict = false, inches = true),
        DocSpec("g-stamp", "", "stamp size photo", 25f, 35f, 22f, 27f, .10f, strict = false),
    )
    val popular = listOf("in-passport", "in-visa", "in-pan", "in-form", "us", "uk").map(::byId)
    fun byId(id: String?) = all.firstOrNull { it.id == id } ?: all[0]

    /** Every word typed has to match somewhere, so "india pan" and "2x2" both work. */
    fun search(q: String): List<DocSpec> {
        val words = q.lowercase().replace('x', '×').split(' ').filter { it.isNotBlank() }
        return all.filter { d ->
            val hay = "${d.title} ${d.size} ${mm(d.w)}×${mm(d.h)} ${d.size.replace(" ", "")}".lowercase().replace('x', '×')
            words.all { it in hay }
        }
    }
}

const val WHITE = -1
const val BLACK = -0x1000000
fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
