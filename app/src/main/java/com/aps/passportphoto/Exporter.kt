package com.aps.passportphoto

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.aps.passportphoto.core.DocSpec
import com.aps.passportphoto.core.Sheet
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** A file the user now has, and the folder it went to. */
class Saved(val uri: Uri, val mime: String, val where: String)

/** A file ready to be saved, shared or printed. */
class Output(val name: String, val mime: String, val bytes: ByteArray)

object Exporter {
    fun jpeg(b: Bitmap, quality: Int): ByteArray = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
    fun name(doc: DocSpec, kind: String, ext: String) = name("${doc.title.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-')}-$kind", ext)
    fun name(what: String, ext: String) = "$what-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())}.$ext"

    /** Draws the page with [perMm] units to a millimetre. Used for the preview, the JPG and the PDF alike, so all three match. */
    fun drawSheet(c: Canvas, s: Sheet, photo: Bitmap, doc: DocSpec, perMm: Float, cutLines: Boolean) {
        c.drawColor(Color.WHITE)
        val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG); val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.rgb(170, 174, 182); strokeWidth = .12f * perMm }
        for (q in s.cells) { val r = RectF(q.x * perMm, q.y * perMm, (q.x + doc.w) * perMm, (q.y + doc.h) * perMm); c.drawBitmap(photo, null, r, p); if (cutLines) c.drawRect(r, line) }
    }
    fun sheetBitmap(s: Sheet, photo: Bitmap, doc: DocSpec, dpi: Int, cutLines: Boolean): Bitmap {
        val k = dpi / 25.4f; val b = Bitmap.createBitmap((s.w * k).roundToInt(), (s.h * k).roundToInt(), Bitmap.Config.ARGB_8888)
        drawSheet(Canvas(b), s, photo, doc, k, cutLines); return b
    }
    fun sheetPdf(s: Sheet, photo: Bitmap, doc: DocSpec, cutLines: Boolean): ByteArray {
        val k = 72f / 25.4f; val pdf = PdfDocument()
        val page = pdf.startPage(PdfDocument.PageInfo.Builder((s.w * k).roundToInt(), (s.h * k).roundToInt(), 1).create())
        drawSheet(page.canvas, s, photo, doc, k, cutLines); pdf.finishPage(page)
        return ByteArrayOutputStream().also { pdf.writeTo(it); pdf.close() }.toByteArray()
    }

    /** Saves to Pictures or Downloads. */
    fun save(ctx: Context, o: Output): Saved {
        val pdf = o.mime == "application/pdf"; val r = ctx.contentResolver
        val table = if (pdf) MediaStore.Downloads.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val top = if (pdf) Environment.DIRECTORY_DOWNLOADS else Environment.DIRECTORY_PICTURES
        val v = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, o.name); put(MediaStore.MediaColumns.MIME_TYPE, o.mime); put(MediaStore.MediaColumns.RELATIVE_PATH, "$top/PassportPhoto"); put(MediaStore.MediaColumns.IS_PENDING, 1) }
        val u = r.insert(table, v) ?: error("no storage")
        try { r.openOutputStream(u)!!.use { it.write(o.bytes) } } catch (e: Exception) { r.delete(u, null, null); throw e }
        r.update(u, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        return Saved(u, o.mime, "$top/PassportPhoto")
    }

    private fun folder(ctx: Context) = File(ctx.cacheDir, "shared").apply { mkdirs() }
    fun uri(ctx: Context, f: File): Uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
    fun cameraFile(ctx: Context) = File(folder(ctx), "capture_${System.currentTimeMillis()}.jpg")
    /** Photos are private: copies left for the camera or another app are removed once they are no longer needed. */
    fun tidy(ctx: Context, olderThanMs: Long = 0) { val now = System.currentTimeMillis(); folder(ctx).listFiles()?.forEach { if (now - it.lastModified() >= olderThanMs) it.delete() } }

    fun share(activity: Context, o: Output) {
        val f = File(folder(activity), o.name).apply { writeBytes(o.bytes) }; val u = uri(activity, f)
        activity.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(o.mime).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = android.content.ClipData.newRawUri(null, u) }, "Share"))
    }

    /** Shows a saved file in the phone's own viewer. False when there is none for this kind of file. */
    fun open(activity: Context, s: Saved): Boolean = try {
        activity.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(s.uri, s.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)); true
    } catch (e: android.content.ActivityNotFoundException) { false }

    /** Prints the PDF itself, so photos come out in millimetres and are not stretched to the page. */
    fun print(activity: Context, o: Output, s: Sheet) {
        val mils = { mm: Float -> (mm / 25.4f * 1000).roundToInt() }
        val attrs = PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize("photo", "Photo sheet", mils(s.w), mils(s.h))).setMinMargins(PrintAttributes.Margins.NO_MARGINS).setColorMode(PrintAttributes.COLOR_MODE_COLOR).build()
        (activity.getSystemService(Context.PRINT_SERVICE) as PrintManager).print(o.name, object : PrintDocumentAdapter() {
            override fun onLayout(old: PrintAttributes?, new: PrintAttributes?, cancel: CancellationSignal?, cb: LayoutResultCallback, extras: Bundle?) {
                if (cancel?.isCanceled == true) cb.onLayoutCancelled()
                else cb.onLayoutFinished(PrintDocumentInfo.Builder(o.name).setContentType(PrintDocumentInfo.CONTENT_TYPE_PHOTO).setPageCount(1).build(), old != new)
            }
            override fun onWrite(pages: Array<out PageRange>?, dest: ParcelFileDescriptor, cancel: CancellationSignal?, cb: WriteResultCallback) {
                try { FileOutputStream(dest.fileDescriptor).use { it.write(o.bytes) }; cb.onWriteFinished(arrayOf(PageRange.ALL_PAGES)) } catch (e: Exception) { cb.onWriteFailed(e.message) }
            }
        }, attrs)
    }
}
