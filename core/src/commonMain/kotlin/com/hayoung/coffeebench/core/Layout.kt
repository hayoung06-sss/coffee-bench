package com.hayoung.coffeebench.core

@JvmInline
value class GroupId(val value: Long)

@JvmInline
value class SetId(val value: Long)

/** 묶음: 하나처럼 선택·이동되는 계층 그룹. [parent]로 중첩된다. */
data class Group(val id: GroupId, val name: String, val parent: GroupId? = null)

/** 세트: 여러 소속이 가능한 이름표. 세트 단위로 보이기/숨기기와 선택을 한다. */
data class PartSet(val id: SetId, val name: String, val hidden: Boolean = false)

/**
 * 작업대 위의 부품 배치. 불변 객체이며 모든 변경은 새 Layout을 돌려준다.
 * [parts]의 순서가 그리기 순서이고, 뒤쪽이 위에 그려진다.
 */
data class Layout(
    val parts: List<Part> = emptyList(),
    val groups: List<Group> = emptyList(),
    val sets: List<PartSet> = emptyList(),
    val nextId: Long = 1,
    /** 핀끼리의 연결(전선·점퍼·납땜). */
    val connections: List<Connection> = emptyList(),
    /**
     * 사용자가 붙인 넷 이름. 넷을 대표하는 핀(넷 안에서 정렬상 첫 핀)을 키로 쓴다.
     * 연결이 바뀌어 대표 핀이 달라지면 이름은 자동 이름으로 돌아간다.
     */
    val netNames: Map<PinRef, String> = emptyMap(),
) {
    fun part(id: PartId): Part? = parts.firstOrNull { it.id == id }
    fun group(id: GroupId): Group? = groups.firstOrNull { it.id == id }
    fun set(id: SetId): PartSet? = sets.firstOrNull { it.id == id }

    fun parts(ids: Collection<PartId>): List<Part> = parts.filter { it.id in ids }

    /** 화면에 그릴지. 부품이 숨겨졌거나 숨긴 세트에 속하면 보이지 않는다. */
    fun isVisible(p: Part): Boolean = !p.hidden && p.sets.none { set(it)?.hidden == true }

    // --- 묶음 ---

    /** [p]가 속한 가장 바깥 묶음. 묶음이 없으면 null. */
    fun rootGroupOf(p: Part): GroupId? {
        var g = p.group?.let(::group) ?: return null
        while (true) g = g.parent?.let(::group) ?: return g.id
    }

    fun ancestorsOf(g: GroupId): List<GroupId> {
        val out = mutableListOf<GroupId>()
        var cur = group(g)?.parent
        while (cur != null) {
            out += cur
            cur = group(cur)?.parent
        }
        return out
    }

    fun isInGroup(p: Part, g: GroupId): Boolean {
        val own = p.group ?: return false
        return own == g || g in ancestorsOf(own)
    }

    /** [g]와 그 아래 묶음에 든 모든 부품. */
    fun partsInGroup(g: GroupId): List<Part> = parts.filter { isInGroup(it, g) }

    /** 클릭한 부품에 대해 함께 선택될 부품들(가장 바깥 묶음 전체). */
    fun selectionFor(p: Part): Set<PartId> =
        rootGroupOf(p)?.let { g -> partsInGroup(g).map { it.id }.toSet() } ?: setOf(p.id)

    /**
     * [ids]를 새 묶음으로 묶는다. 선택이 묶음 전체를 포함하면 그 묶음이 새 묶음 안으로 들어간다.
     * 모든 항목이 같은 부모 아래 있으면 새 묶음도 그 부모 아래에 만든다.
     */
    fun groupParts(ids: Set<PartId>, name: String): Pair<Layout, GroupId>? {
        if (ids.size < 2) return null
        val newId = GroupId(nextId)
        // 각 부품에서 위로 올라가며, 그 묶음이 선택에 통째로 들어 있는 가장 바깥 묶음을 찾는다.
        val movedGroups = mutableSetOf<GroupId>()
        val movedParts = mutableSetOf<PartId>()
        for (p in parts(ids)) {
            var top: GroupId? = null
            var cur = p.group
            while (cur != null && partsInGroup(cur).all { it.id in ids }) {
                top = cur
                cur = group(cur)?.parent
            }
            if (top != null) movedGroups += top else movedParts += p.id
        }
        // 묶을 항목이 하나뿐이면(이미 묶음 하나와 정확히 같은 선택) 같은 묶음을 겹겹이 만들지 않는다.
        if (movedGroups.size + movedParts.size < 2) return null
        val parentsOfItems = movedGroups.map { group(it)?.parent } + movedParts.map { part(it)?.group }
        val commonParent = parentsOfItems.distinct().singleOrNull()
        return copy(
            parts = parts.map { if (it.id in movedParts) it.copy(group = newId) else it },
            groups = groups.map { if (it.id in movedGroups) it.copy(parent = newId) else it } +
                Group(newId, name, commonParent),
            nextId = nextId + 1,
        ) to newId
    }

    /** 묶음을 풀어 안의 항목을 한 단계 위로 올린다. */
    fun ungroup(g: GroupId): Layout {
        val parent = group(g)?.parent
        return copy(
            parts = parts.map { if (it.group == g) it.copy(group = parent) else it },
            groups = groups.filter { it.id != g }.map { if (it.parent == g) it.copy(parent = parent) else it },
        )
    }

    fun renameGroup(g: GroupId, name: String) = copy(groups = groups.map { if (it.id == g) it.copy(name = name) else it })

    // --- 세트 ---

    fun addSet(name: String): Pair<Layout, SetId> {
        val id = SetId(nextId)
        return copy(sets = sets + PartSet(id, name), nextId = nextId + 1) to id
    }

    fun removeSet(s: SetId) = copy(
        sets = sets.filter { it.id != s },
        parts = parts.map { if (s in it.sets) it.copy(sets = it.sets - s) else it },
    )

    fun updateSet(s: SetId, transform: (PartSet) -> PartSet) =
        copy(sets = sets.map { if (it.id == s) transform(it) else it })

    fun setMembership(ids: Set<PartId>, s: SetId, member: Boolean) =
        updateParts(ids) { it.copy(sets = if (member) it.sets + s else it.sets - s) }

    fun partsInSet(s: SetId): List<Part> = parts.filter { s in it.sets }

    // --- 부품 ---

    fun add(spec: PartSpec, center: Point, rotation: Angle = Angle.ZERO): Pair<Layout, PartId> {
        val id = PartId(nextId)
        return copy(parts = parts + Part(id, spec, center, rotation), nextId = nextId + 1) to id
    }

    fun update(id: PartId, transform: (Part) -> Part): Layout =
        copy(parts = parts.map { if (it.id == id) transform(it) else it })

    fun updateParts(ids: Set<PartId>, transform: (Part) -> Part): Layout =
        copy(parts = parts.map { if (it.id in ids) transform(it) else it })

    /** 부품을 지우고, 비게 된 묶음도 정리한다. */
    /** 부품을 지우고, 그 부품에 닿은 연결과 비게 된 묶음도 정리한다. */
    fun remove(ids: Set<PartId>): Layout = copy(
        parts = parts.filterNot { it.id in ids },
        connections = connections.filterNot { c -> c.from.part in ids || c.to.part in ids },
        netNames = netNames.filterKeys { it.part !in ids },
    ).pruneEmptyGroups()

    fun remove(id: PartId): Layout = remove(setOf(id))

    private fun pruneEmptyGroups(): Layout {
        var l = this
        while (true) {
            val empty = l.groups.firstOrNull { g -> l.partsInGroup(g.id).isEmpty() } ?: return l
            l = l.ungroup(empty.id)
        }
    }

    /**
     * [ids]를 [offset]만큼 옮긴 복제본을 맨 위에 추가한다.
     * 선택에 통째로 들어 있는 묶음은 묶음 구조도 함께 복제하고, 그렇지 않으면 원본과 같은 묶음에 둔다.
     * 세트 소속은 그대로 따라간다.
     */
    fun duplicate(ids: Set<PartId>, offset: Point): Pair<Layout, Set<PartId>> {
        var next = nextId
        val groupMap = mutableMapOf<GroupId, GroupId>()
        val newGroups = mutableListOf<Group>()
        fun copyGroup(g: GroupId): GroupId? {
            if (!partsInGroup(g).all { it.id in ids }) return null
            groupMap[g]?.let { return it }
            val src = group(g)!!
            val parentCopy = src.parent?.let(::copyGroup)
            val id = GroupId(next++)
            groupMap[g] = id
            newGroups += Group(id, src.name, parentCopy ?: src.parent)
            return id
        }
        val idMap = mutableMapOf<PartId, PartId>()
        val copies = parts(ids).map { p ->
            val g = p.group?.let { copyGroup(it) ?: it }
            val newId = PartId(next++)
            idMap[p.id] = newId
            p.copy(id = newId, center = p.center + offset, group = g)
        }
        // 양 끝이 모두 복제 대상인 연결은 함께 복제한다(꺾임점도 같이 옮김).
        val connCopies = connections.filter { it.from.part in idMap && it.to.part in idMap }.map { c ->
            c.copy(
                id = ConnId(next++),
                from = c.from.copy(part = idMap.getValue(c.from.part)),
                to = c.to.copy(part = idMap.getValue(c.to.part)),
                waypoints = c.waypoints.map { it + offset },
            )
        }
        return copy(parts = parts + copies, groups = groups + newGroups, connections = connections + connCopies, nextId = next) to
            copies.map { it.id }.toSet()
    }

    fun translate(ids: Set<PartId>, d: Point) = updateParts(ids) { it.translate(d) }.translateConnectionsOf(ids, d)

    /** 선택 부품을 돌린다. 양 끝이 모두 선택에 든 연결의 꺾임점도 같이 돈다. */
    fun rotate(ids: Set<PartId>, pivot: Vec2, delta: Angle) = updateParts(ids) { it.rotateAround(pivot, delta) }.copy(
        connections = connections.map { c ->
            if (c.from.part in ids && c.to.part in ids) {
                c.copy(waypoints = c.waypoints.map { w -> (pivot + (w.vec - pivot).rotated(delta)).let { Point.mm(it.x, it.y) } })
            } else c
        },
    )

    /** 선택 부품들을 맨 위(그리기 순서 끝)로 올린다. */
    fun bringToFront(ids: Set<PartId>) = copy(parts = parts.filterNot { it.id in ids } + parts.filter { it.id in ids })

    fun boundsOf(ids: Set<PartId>): Bounds? =
        parts(ids).map { it.bounds() }.reduceOrNull { a, b -> a.union(b) }

    // --- 연결 ---

    fun connection(id: ConnId): Connection? = connections.firstOrNull { it.id == id }

    /** 두 핀을 잇는다. 같은 핀끼리나 이미 같은 두 핀을 잇는 연결이 있으면 null. */
    fun connect(
        from: PinRef,
        to: PinRef,
        medium: Medium,
        joint: Joint = Connection.defaultJoint(medium),
        waypoints: List<Point> = emptyList(),
        color: Rgb = Rgb(0xD32F2F),
    ): Pair<Layout, ConnId>? {
        if (from == to) return null
        if (connections.any { (it.from == from && it.to == to) || (it.from == to && it.to == from) }) return null
        if (pinWorld(from) == null || pinWorld(to) == null) return null
        val id = ConnId(nextId)
        return copy(connections = connections + Connection(id, from, to, medium, joint, waypoints, color), nextId = nextId + 1) to id
    }

    fun updateConnection(id: ConnId, transform: (Connection) -> Connection) =
        copy(connections = connections.map { if (it.id == id) transform(it) else it })

    fun removeConnections(ids: Set<ConnId>) = copy(connections = connections.filterNot { it.id in ids })

    /** 꺾임점도 함께 옮긴다(양 끝 부품이 모두 옮겨질 때). */
    fun translateConnectionsOf(partIds: Set<PartId>, d: Point) = copy(
        connections = connections.map { c ->
            if (c.from.part in partIds && c.to.part in partIds) c.copy(waypoints = c.waypoints.map { it + d }) else c
        },
    )

    fun renameNet(key: PinRef, name: String?) =
        copy(netNames = if (name.isNullOrBlank()) netNames - key else netNames + (key to name.trim()))

    // --- 검사 ---

    /** 위에서 봤을 때 다른 부품과 넓이를 가지고 겹치는 부품들. 숨긴 부품도 포함한다. */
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

    /** [p]를 덮는 가장 위의 보이는 부품. */
    fun topmostAt(p: Vec2): Part? = parts.lastOrNull { isVisible(it) && it.contains(p) }

    /**
     * [area]에 닿는 보이는 부품들. 회전을 반영한 실제 모양으로 판정하고, 변이나 꼭짓점이 맞닿기만 해도 닿은 것으로 본다.
     */
    fun visibleTouching(area: Bounds): List<Part> {
        val rect = listOf(Vec2(area.minX, area.minY), Vec2(area.maxX, area.minY), Vec2(area.maxX, area.maxY), Vec2(area.minX, area.maxY))
        return parts.filter { p -> isVisible(p) && convexPolygonsTouch(p.footprint(), rect) }
    }
}
