package com.example.printshop

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

const val IMAGE_DIR = "images"
const val MODEL_DIR = "models"

/**
 * Copies a picked file into the app's private storage. Access to a file from the system picker
 * ends when the app closes, so keeping only its address would lose photos and models.
 */
fun importFile(context: Context, source: Uri, dir: String, extension: String): String {
    val folder = File(context.filesDir, dir).apply { mkdirs() }
    val target = File(folder, "${UUID.randomUUID()}.$extension")
    try {
        val input = requireNotNull(context.contentResolver.openInputStream(source)) { "Cannot open file" }
        input.use { from -> target.outputStream().use { from.copyTo(it) } }
        require(target.length() > 0) { "Empty file" }
    } catch (e: Throwable) {
        target.delete()
        throw e
    }
    return Uri.fromFile(target).toString()
}

/** An address other apps (such as email) may read, for a file saved by [importFile]. */
fun shareableUri(context: Context, saved: String): Uri {
    val uri = Uri.parse(saved)
    if (uri.scheme != "file") return uri
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(uri.path!!))
}

/** Removes saved photos and models that no product mentions. Call only on a fresh start. */
fun deleteUnusedFiles(context: Context, productsJson: String) {
    listOf(IMAGE_DIR, MODEL_DIR).forEach { dir ->
        File(context.filesDir, dir).listFiles()?.forEach { if (it.name !in productsJson) it.delete() }
    }
    File(context.cacheDir, "camera").listFiles()?.forEach { it.delete() }
}

data class ParsedPrice(
    val value: BigDecimal,
    val prefix: String,
    val suffix: String,
    val decimalComma: Boolean
)

/** Reads the first number in a price such as "$12.00", "12,50 €" or "$1,200". */
fun parsePrice(text: String): ParsedPrice? {
    val match = Regex("[.,]?\\d(?:[\\d.,]*\\d)?").find(text) ?: return null
    val raw = match.value
    val dot = raw.lastIndexOf('.')
    val comma = raw.lastIndexOf(',')
    val decimalAt = when {
        dot >= 0 && comma >= 0 -> maxOf(dot, comma)
        dot >= 0 -> if (raw.count { it == '.' } == 1) dot else -1
        comma >= 0 -> if (raw.count { it == ',' } == 1 && raw.length - comma - 1 != 3) comma else -1
        else -> -1
    }
    val normalized = raw.mapIndexedNotNull { i, c ->
        if (c.isDigit()) c else if (i == decimalAt) '.' else null
    }.joinToString("")
    val value = normalized.toBigDecimalOrNull() ?: return null
    val after = text.substring(match.range.last + 1)
    return ParsedPrice(
        value = value,
        prefix = text.substring(0, match.range.first),
        suffix = if (after.any { it.isDigit() }) "" else after,
        decimalComma = decimalAt >= 0 && raw[decimalAt] == ','
    )
}

fun orderTotal(price: String, quantity: Int): String {
    val p = parsePrice(price) ?: return price
    val amount = p.value.multiply(BigDecimal(quantity)).setScale(2, RoundingMode.HALF_UP).toPlainString()
    return p.prefix + (if (p.decimalComma) amount.replace('.', ',') else amount) + p.suffix
}
