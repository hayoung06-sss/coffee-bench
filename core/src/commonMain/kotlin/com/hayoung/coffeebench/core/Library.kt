package com.hayoung.coffeebench.core

/**
 * 놓을 때 값을 물어서 치수를 정하는 부품. 예: LED 개수로 길이가 정해지는 WS2812B 스트립.
 */
sealed interface Parametric {
    /** 사용자에게 보여줄 질문. */
    val prompt: String
    val defaultValue: Int
    val range: IntRange
    fun specFor(base: PartSpec, value: Int): PartSpec

    /** LED [pitch] 간격의 스트립. 길이 = 개수 × 간격. */
    data class LedStrip(val pitch: Length) : Parametric {
        override val prompt = "LED 개수"
        override val defaultValue = 10
        override val range = 1..1000
        override fun specFor(base: PartSpec, value: Int) = base.copy(
            name = "${base.name} ${value}개",
            size = base.size.copy(w = pitch * value),
            weight = base.weight?.let { Weight(it.centiGram * value) },
        )
    }
}

/**
 * 라이브러리 항목.
 * @param builtIn 앱에 내장된 기본 부품(읽기 전용). 아니면 개인 라이브러리 항목.
 * @param weight 등 [spec]의 값은 [Parametric]이면 단위(LED 1개) 기준.
 * @param lastUsed 작업대에 마지막으로 놓은 시각(epoch ms). 최근 사용 정렬에 쓴다.
 */
data class LibraryItem(
    val id: String,
    val spec: PartSpec,
    val builtIn: Boolean,
    val parametric: Parametric? = null,
    val lastUsed: Long? = null,
)

enum class LibrarySort(val label: String) {
    Name("이름"), Area("크기"), Recent("최근 사용"), Weight("무게"),
}

data class Library(val items: List<LibraryItem>) {
    val allTags: List<String> get() = items.flatMap { it.spec.tags }.distinct().sorted()

    /**
     * [query]는 이름·태그·제조사·메모에서 대소문자 없이 찾는다. [tags]는 모두 가진 항목만 남긴다.
     */
    fun search(query: String, tags: Set<String>, sort: LibrarySort): List<LibraryItem> {
        val q = query.trim().lowercase()
        val found = items.filter { item ->
            val s = item.spec
            (q.isEmpty() || listOf(s.name, s.manufacturer, s.notes).plus(s.tags).any { q in it.lowercase() }) &&
                s.tags.containsAll(tags)
        }
        return when (sort) {
            LibrarySort.Name -> found.sortedBy { it.spec.name.lowercase() }
            LibrarySort.Area -> found.sortedBy { it.spec.size.w.centiMm * it.spec.size.h.centiMm }
            LibrarySort.Recent -> found.sortedWith(compareByDescending<LibraryItem> { it.lastUsed ?: Long.MIN_VALUE }.thenBy { it.spec.name.lowercase() })
            LibrarySort.Weight -> found.sortedWith(compareBy<LibraryItem> { it.spec.weight == null }.thenBy { it.spec.weight?.centiGram ?: 0 })
        }
    }

    fun upsert(item: LibraryItem) =
        copy(items = if (items.any { it.id == item.id }) items.map { if (it.id == item.id) item else it } else items + item)

    fun remove(id: String) = copy(items = items.filterNot { it.id == id && !it.builtIn })

    fun markUsed(id: String, now: Long) = copy(items = items.map { if (it.id == id) it.copy(lastUsed = now) else it })

    val userItems: List<LibraryItem> get() = items.filterNot { it.builtIn }
}
