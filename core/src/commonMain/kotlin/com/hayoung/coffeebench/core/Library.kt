package com.hayoung.coffeebench.core

/**
 * 라이브러리 항목.
 * @param builtIn 앱에 내장된 기본 부품(읽기 전용). 아니면 개인 라이브러리 항목.
 * @param parametric 놓을 때 규격을 물어 [spec]을 만드는 부품. 그때 [spec]은 기본값 역할만 한다.
 * @param lastUsed 작업대에 마지막으로 놓은 시각(epoch ms). 최근 사용 정렬에 쓴다.
 */
data class LibraryItem(
    val id: String,
    val spec: PartSpec,
    val builtIn: Boolean,
    val parametric: Parametric? = null,
    val lastUsed: Long? = null,
) {
    /** 규격값으로 실제 부품 정의를 만든다. 템플릿 id와 규격값을 속성에 남겨 인스펙터에서 다시 고칠 수 있게 한다. */
    fun instantiate(values: ParamValues): PartSpec {
        val p = parametric ?: return spec
        val built = p.build(spec, values)
        return built.copy(props = built.props + (Props.TEMPLATE to id) + values.raw.mapKeys { Props.PARAM_PREFIX + it.key })
    }
}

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
