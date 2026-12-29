package com.okumayazma.app

internal enum class Step(val prompt: String, val title: String) {
    Upper("listen", "Büyük harf"),
    FindUpper("choose_letter", "Aynısını bul"),
    DrawUpper("trace", "Büyük harfi yaz"),
    RepeatUpper("trace", "Bir kez daha yaz"),
    Lower("listen", "Küçük harf"),
    FindLower("choose_letter", "Aynısını bul"),
    DrawLower("trace", "Küçük harfi yaz"),
    RepeatLower("trace", "Bir kez daha yaz"),
    Together("listen", "İkisini de dinle"),
    Pair("choose_letter", "Küçüğünü bul"),
    Reverse("choose_letter", "Büyüğünü bul"),
    Picture("choose", "Resmi seç"),
    Join("join", "Heceleri birleştir"),
    Speak("speak", "Söyle"),
    Sentence("sentence", "Cümleyi kur"),
    Done("complete", "Ders tamamlandı"),
}

internal fun Lesson.plan(): List<Step> = buildList {
    val hasLetter = letter.isNotEmpty()
    if (hasLetter) addAll(listOf(
        Step.Upper, Step.FindUpper, Step.DrawUpper, Step.RepeatUpper,
        Step.Lower, Step.FindLower, Step.DrawLower, Step.RepeatLower,
        Step.Together, Step.Pair, Step.Reverse,
    ))
    if (index != 0) add(Step.Picture)
    if (syllables.size > 1) add(Step.Join)
    if (letter != "ğ") add(Step.Speak)
    if (sentence.isNotBlank()) add(Step.Sentence)
    add(Step.Done)
}
internal data class Progress(val completed: Int, val step: Int, val part: Int = 0, val point: Int = 0) {
    fun advance(index: Int, from: Int, plan: List<Step>): Progress {
        if (index != completed || from != step || from !in 0 until plan.lastIndex) return this
        return if (plan[from + 1] == Step.Done) Progress(completed + 1, 0)
        else Progress(completed, from + 1)
    }

    fun trace(index: Int, at: Int, stroke: Int, sample: Int): Progress =
        if (index == completed && at == step) copy(part = stroke, point = sample) else this

    fun fields() = mapOf("completed" to completed, "writingStep" to step,
        "stroke" to part, "sample" to point)

    companion object {
        fun restore(lessons: List<Lesson>, read: (String) -> Int): Progress {
            val count = read("completed").coerceIn(0, lessons.size)
            val plan = lessons.getOrNull(count)?.plan() ?: return Progress(count, 0)
            val step = read("writingStep")
            if (step !in 0 until plan.lastIndex) return Progress(count, 0)
            return Progress(count, step, read("stroke"), read("sample"))
        }
    }
}
