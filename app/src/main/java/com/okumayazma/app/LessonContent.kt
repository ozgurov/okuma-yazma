package com.okumayazma.app

import android.content.Context

data class Lesson(
    val index: Int,
    val letter: String,
    val upper: String,
    val name: String,
    val word: String,
    val pictures: List<String>,
    val sentence: String,
    val syllables: List<String>,
) {
    fun recording(part: String) = "${index}_$part"
    val soundInWord: Boolean
        get() = letter in setOf("b", "c", "d", "g", "ğ")
}

class LessonContent(private val context: Context) {
    private fun lines(asset: String): List<String> =
        context.assets.open(asset).bufferedReader().use { it.readLines() }
            .filter { it.isNotBlank() }

    val prompts = lines("prompts.tsv").associate { line ->
        val (key, text) = line.split('\t', limit = 2)
        key to text
    }

    val lessons = lines("syllables.txt").let { syllables ->
        lines("lessons.tsv").mapIndexed { index, line ->
            val fields = line.split('\t')
            Lesson(
                index, fields[0], fields[1], fields[2], fields[3],
                fields.subList(4, 7), fields.getOrElse(7) { "" },
                syllables[index].split(' '),
            )
        }
    }
}
