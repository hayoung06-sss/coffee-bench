package com.hayoung.coffeebench.core

/**
 * 작업대 위의 부품 배치. 불변 객체이며 모든 변경은 새 Layout을 돌려준다.
 * [parts]의 순서가 그리기 순서이고, 뒤쪽이 위에 그려진다.
 */
data class Layout(
    val parts: List<Part> = emptyList(),
    private val nextId: Long = 1,
) {
    fun part(id: PartId): Part? = parts.firstOrNull { it.id == id }

    fun add(name: String, size: Size3, center: Point, rotation: Angle = Angle.ZERO): Pair<Layout, PartId> {
        val id = PartId(nextId)
        return copy(parts = parts + Part(id, name, size, center, rotation), nextId = nextId + 1) to id
    }

    fun update(id: PartId, transform: (Part) -> Part): Layout =
        copy(parts = parts.map { if (it.id == id) transform(it) else it })

    fun remove(id: PartId): Layout = copy(parts = parts.filterNot { it.id == id })

    /** [id] 부품을 [offset]만큼 옮긴 복제본을 맨 위에 추가한다. */
    fun duplicate(id: PartId, offset: Point): Pair<Layout, PartId>? {
        val src = part(id) ?: return null
        return add(src.name, src.size, src.center + offset, src.rotation)
    }

    /** 위에서 봤을 때 다른 부품과 넓이를 가지고 겹치는 부품들. */
    fun overlappingIds(): Set<PartId> {
        val result = mutableSetOf<PartId>()
        for (i in parts.indices) {
            for (j in i + 1 until parts.size) {
                if (parts[i].overlaps(parts[j])) {
                    result += parts[i].id
                    result += parts[j].id
                }
            }
        }
        return result
    }

    /** [p]를 덮는 가장 위의 부품. */
    fun topmostAt(p: Vec2): Part? = parts.lastOrNull { it.contains(p) }
}
