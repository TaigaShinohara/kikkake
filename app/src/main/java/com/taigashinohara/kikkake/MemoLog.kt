package com.taigashinohara.kikkake

import android.content.Context
import android.os.Environment
import java.io.File
import java.io.RandomAccessFile
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 既存の追記ファイルを移動せず、外部ストレージが使えなかった期間のメモも読む。 */
internal object MemoLog {
    private const val FILE = "kikkake-memo.txt"
    private const val MAX_BYTES = 128 * 1024
    private val format = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm", Locale.JAPAN)
    private val start = Regex("(?m)^(?=\\d{4}/\\d{2}/\\d{2} \\d{2}:\\d{2} )")

    @Synchronized
    fun append(context: Context, text: String) {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
        File(dir, FILE).appendText("${LocalDateTime.now().format(format)} $text\n")
    }

    @Synchronized
    fun recent(context: Context): List<String> {
        val dirs = listOfNotNull(context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), context.filesDir)
        return dirs.distinct().flatMap { dir ->
            val file = File(dir, FILE)
            if (!file.isFile) return@flatMap emptyList()
            RandomAccessFile(file, "r").use { input ->
                val size = input.length().coerceAtMost(MAX_BYTES.toLong()).toInt()
                val offset = input.length() - size
                input.seek(offset)
                val raw = ByteArray(size).also(input::readFully).toString(Charsets.UTF_8)
                val text = if (offset == 0L) raw else raw.substringAfter('\n', "")
                text.split(start).map { it.trimEnd() }.filter { it.isNotEmpty() }.asReversed().take(100)
            }
        }.sortedByDescending { it.take(16) }.take(100)
    }
}
