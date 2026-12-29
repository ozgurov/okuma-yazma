package com.okumayazma.app

import java.io.File

// Run with LessonContent.kt and Progress.kt on the classpath, from the project root.
fun main() {
    val assets = File("app/src/main/assets")
    val parts = File(assets, "syllables.txt").readLines()
    val lessons = File(assets, "lessons.tsv").readLines().mapIndexed { i, row ->
        val f = row.split('\t')
        Lesson(i, f[0], f[1], f[2], f[3], f.subList(4, 7), f.getOrElse(7) { "" }, parts[i].split(' '))
    }
    check(lessons.size == 32)
    check(lessons.take(29).map { it.letter }.toSet() == "abcçdefgğhıijklmnoöprsştuüvyz".map { it.toString() }.toSet())
    val file = File.createTempFile("lesson-progress", ".txt")
    fun reload(p: Progress): Progress {
        file.writeText(p.fields().entries.joinToString("\n") { "${it.key}=${it.value}" })
        val prefs = file.readLines().associate { it.substringBefore('=') to it.substringAfter('=').toInt() }
        return Progress.restore(lessons) { prefs[it] ?: 0 }.also { check(it == p) }
    }
    var p = Progress.restore(lessons) { 0 }
    var steps = 0
    var drawings = 0
    lessons.forEach { lesson ->
        val i = lesson.index
        val plan = lesson.plan()
        if (i < 29) {
            check(lesson.upper == lesson.letter.uppercase(java.util.Locale.forLanguageTag("tr")))
            check(plan.take(11) == Step.entries.take(11))
        } else check(plan.none { it in Step.entries.take(11) })
        for (n in 0 until plan.lastIndex) {
            check(p == Progress(i, n))
            if (n > 0) check(p.advance(i, n - 1, plan) == p)
            if (i > 0) {
                val prior = lessons[i - 1].plan()
                check(p.advance(i - 1, prior.lastIndex - 1, prior) == p)
                check(p.trace(i - 1, n, 0, 3) == p)
            }
            if (plan[n] in listOf(Step.DrawUpper, Step.RepeatUpper, Step.DrawLower, Step.RepeatLower)) {
                p = reload(p.trace(i, n, 0, 6))
                check(p.point == 6)
                p = reload(p.trace(i, n, 1, 0))
                check(p.part == 1)
                drawings++
            }
            p = reload(p.advance(i, n, plan))
            steps++
        }
        check(p == Progress(i + 1, 0))
    }
    check(drawings == 116)
    check(Progress.restore(lessons) { if (it == "completed") 15 else 999 } == Progress(15, 0))
    file.delete()
    println("PASS: ${p.completed} lessons, $steps steps, $drawings drawings")
}
