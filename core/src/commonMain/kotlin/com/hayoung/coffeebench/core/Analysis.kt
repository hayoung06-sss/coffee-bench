package com.hayoung.coffeebench.core

import kotlin.math.roundToLong
import kotlin.math.sqrt

/** 서로 이어진 핀 묶음. [key]는 넷 이름을 저장할 때 쓰는 대표 핀(정렬상 첫 핀). */
data class Net(val key: PinRef, val pins: Set<PinRef>, val name: String, val volts: Double?)

enum class Severity { Error, Warning }

/** 검사 결과 하나. 화면에서 강조할 부품·연결·핀을 함께 담는다. */
data class Issue(
    val severity: Severity,
    val kind: String,
    val message: String,
    val parts: Set<PartId> = emptySet(),
    val connections: Set<ConnId> = emptySet(),
    val pins: Set<PinRef> = emptySet(),
)

/**
 * 배치의 전기 분석: 넷 계산, 브레드보드 자동 연결, 검사.
 * 부품 상태(스위치 위치)는 각 부품의 [Props.STATE]를 따른다.
 */
class Analysis(val layout: Layout) {
    /** 브레드보드 구멍에 꽂힌 핀 → 구멍. */
    val inserts: Map<PinRef, PinRef>
    val nets: List<Net>
    private val netOf: Map<PinRef, Net>
    val issues: List<Issue>

    init {
        val allPins = layout.parts.flatMap { p -> p.spec.electrical.pins.map { PinRef(p.id, it.id) to p.pinPosition(it) } }
        val uf = UnionFind(allPins.map { it.first })

        // 1) 연결
        for (c in layout.connections) if (c.from in uf && c.to in uf) uf.union(c.from, c.to)
        // 2) 부품 내부 연결(스위치 상태 반영)
        for (p in layout.parts) for (b in p.spec.electrical.activeBridges(p.state)) {
            val refs = b.pins.map { PinRef(p.id, it) }.filter { it in uf }
            refs.zipWithNext { a, c -> uf.union(a, c) }
        }
        // 3) 브레드보드 구멍 위 핀
        inserts = findInserts(allPins)
        for ((pin, hole) in inserts) uf.union(pin, hole)

        val groups = allPins.map { it.first }.groupBy { uf.find(it) }.values
        var counter = 0
        nets = groups.map { members ->
            val sorted = members.sortedWith(compareBy({ it.part.value }, { it.pin }))
            val key = sorted.first()
            val roles = members.map { it to roleOf(it) }
            val outs = roles.mapNotNull { (_, r) -> (r as? PinRole.PowerOut)?.volts }
            val hasGround = roles.any { it.second == PinRole.Ground }
            val volts = when {
                outs.isNotEmpty() -> outs.max()
                hasGround -> 0.0
                else -> null
            }
            val auto = when {
                outs.isNotEmpty() -> roles.first { it.second is PinRole.PowerOut }.let { (ref, _) -> pinLabel(ref) }
                hasGround -> "GND"
                else -> null
            }
            val name = layout.netNames[key] ?: auto ?: "NET ${++counter}"
            Net(key, members.toSet(), name, volts)
        }.sortedBy { it.name }
        netOf = nets.flatMap { n -> n.pins.map { it to n } }.toMap()
        issues = shortIssues() + ledIssues() + voltageIssues() + wireIssues()
    }

    fun netOf(ref: PinRef): Net? = netOf[ref]

    val errorCount get() = issues.count { it.severity == Severity.Error }
    val warningCount get() = issues.count { it.severity == Severity.Warning }

    // ---------- 도우미 ----------

    private fun partOf(ref: PinRef) = layout.part(ref.part)
    private fun pinOf(ref: PinRef) = partOf(ref)?.spec?.electrical?.pin(ref.pin)
    private fun roleOf(ref: PinRef): PinRole = pinOf(ref)?.role ?: PinRole.Passive
    private fun isBreadboardHole(ref: PinRef) = partOf(ref)?.spec?.electrical?.acceptsInserts == true

    /** "Arduino Nano의 3V3"처럼 사람이 읽는 이름. */
    fun pinLabel(ref: PinRef): String = "${partOf(ref)?.name ?: "?"}·${pinOf(ref)?.name ?: ref.pin}"

    private fun findInserts(allPins: List<Pair<PinRef, Vec2>>): Map<PinRef, PinRef> {
        val boardParts = layout.parts.filter { it.spec.electrical.acceptsInserts }.map { it.id }.toSet()
        if (boardParts.isEmpty()) return emptyMap()
        // 구멍을 0.5mm 칸으로 나눠 찾는다.
        fun cell(v: Vec2) = (v.x / CELL).roundToLong() to (v.y / CELL).roundToLong()
        val holes = HashMap<Pair<Long, Long>, MutableList<Pair<PinRef, Vec2>>>()
        for ((ref, pos) in allPins) if (ref.part in boardParts) holes.getOrPut(cell(pos)) { mutableListOf() }.add(ref to pos)
        val out = mutableMapOf<PinRef, PinRef>()
        for ((ref, pos) in allPins) {
            if (ref.part in boardParts) continue
            val (cx, cy) = cell(pos)
            var best: Pair<PinRef, Double>? = null
            for (dx in -2L..2L) for (dy in -2L..2L) {
                for ((hole, hp) in holes[(cx + dx) to (cy + dy)].orEmpty()) {
                    val d = dist(pos, hp)
                    if (d <= INSERT_TOLERANCE_MM && (best == null || d < best.second)) best = hole to d
                }
            }
            best?.let { out[ref] = it.first }
        }
        return out
    }

    // ---------- 단락 ----------

    private fun shortIssues(): List<Issue> {
        val out = mutableListOf<Issue>()
        for (n in nets) {
            val pins = n.pins.toList()
            val outs = pins.filter { roleOf(it) is PinRole.PowerOut }
            val grounds = pins.filter { roleOf(it) == PinRole.Ground }
            val gpios = pins.filter { roleOf(it) is PinRole.Gpio }
            if (outs.isNotEmpty() && grounds.isNotEmpty()) {
                out += Issue(
                    Severity.Error, "단락",
                    "전원 ${outs.joinToString { pinLabel(it) }}이(가) GND에 바로 이어져 있습니다(넷 ${n.name}).",
                    parts = (outs + grounds).map { it.part }.toSet(), pins = (outs + grounds).toSet(),
                )
            }
            val volts = outs.map { (roleOf(it) as PinRole.PowerOut).volts }.distinct()
            if (volts.size > 1 && volts.max() - volts.min() > VOLT_EPS) {
                out += Issue(
                    Severity.Error, "단락",
                    "서로 다른 전원(${outs.joinToString { "${pinLabel(it)} ${fmtNumber((roleOf(it) as PinRole.PowerOut).volts)}V" }})이 이어져 있습니다.",
                    parts = outs.map { it.part }.toSet(), pins = outs.toSet(),
                )
            }
            if (gpios.size >= 2) {
                out += Issue(
                    Severity.Warning, "출력 직결",
                    "GPIO ${gpios.joinToString { pinLabel(it) }}이(가) 서로 바로 이어져 있습니다. 둘 다 출력이면 단락됩니다.",
                    parts = gpios.map { it.part }.toSet(), pins = gpios.toSet(),
                )
            }
            if (gpios.isNotEmpty() && (outs.isNotEmpty() || grounds.isNotEmpty())) {
                val rail = (outs + grounds).first()
                out += Issue(
                    Severity.Warning, "출력 직결",
                    "GPIO ${gpios.joinToString { pinLabel(it) }}이(가) ${pinLabel(rail)}에 바로 이어져 있습니다. 출력으로 쓰면 단락됩니다.",
                    parts = (gpios + rail).map { it.part }.toSet(), pins = (gpios + rail).toSet(),
                )
            }
        }
        return out
    }

    // ---------- LED ----------

    /** 넷이 내는 "높은 쪽" 전압: 전원 출력 또는 GPIO 출력(High). */
    private fun sourceVolts(n: Net?): Double? {
        n ?: return null
        val outs = n.pins.mapNotNull { (roleOf(it) as? PinRole.PowerOut)?.volts }
        if (outs.isNotEmpty()) return outs.max()
        return n.pins.mapNotNull { (roleOf(it) as? PinRole.Gpio)?.highV }.maxOrNull()
    }

    /** 넷이 전류를 받아 낼 수 있는 "낮은 쪽"인지: GND 또는 GPIO(Low). */
    private fun isSink(n: Net?) = n != null && n.pins.any { roleOf(it) == PinRole.Ground || roleOf(it) is PinRole.Gpio }

    /** [n]에 다리 하나가 있는 저항들과, 각 저항의 반대쪽 넷. */
    private fun resistorsOn(n: Net?): List<Triple<Part, Double, Net?>> {
        n ?: return emptyList()
        return n.pins.mapNotNull { ref ->
            val p = partOf(ref) ?: return@mapNotNull null
            val ohm = p.spec.props[Props.RESISTANCE]?.toDoubleOrNull() ?: return@mapNotNull null
            val other = p.spec.electrical.pins.firstOrNull { it.id != ref.pin } ?: return@mapNotNull null
            Triple(p, ohm, netOf(PinRef(p.id, other.id)))
        }
    }

    private fun ledIssues(): List<Issue> {
        val out = mutableListOf<Issue>()
        for (p in layout.parts) {
            val pins = p.spec.electrical.pins
            val a = pins.firstOrNull { it.role == PinRole.LedAnode } ?: continue
            val k = pins.firstOrNull { it.role == PinRole.LedCathode } ?: continue
            val an = netOf(PinRef(p.id, a.id))
            val kn = netOf(PinRef(p.id, k.id))
            val vf = p.spec.props[Props.LED_VF]?.toDoubleOrNull() ?: 2.0
            val label = p.name

            // 저항 없이 바로
            val directV = sourceVolts(an)
            if (directV != null && isSink(kn)) {
                out += Issue(
                    Severity.Error, "LED 저항", "$label 에 직렬 저항이 없습니다(${fmtNumber(directV)}V가 바로 걸림). 저항을 넣으세요.",
                    parts = setOf(p.id), pins = setOf(PinRef(p.id, a.id), PinRef(p.id, k.id)),
                )
                continue
            }
            // 저항이 캐소드 쪽 또는 애노드 쪽에
            val viaCathode = if (directV != null) resistorsOn(kn).firstOrNull { isSink(it.third) }?.let { directV to it } else null
            val viaAnode = if (isSink(kn)) resistorsOn(an).firstNotNullOfOrNull { r -> sourceVolts(r.third)?.let { it to r } } else null
            val found = viaCathode ?: viaAnode
            if (found != null) {
                val (vs, r) = found
                val ma = (vs - vf) / r.second * 1000
                when {
                    ma > LED_MAX_MA -> out += Issue(
                        Severity.Error, "LED 저항",
                        "$label 전류가 약 ${fmtNumber(ma)}mA로 너무 큽니다(최대 ${LED_MAX_MA.toInt()}mA). ${r.first.name}보다 큰 저항을 쓰세요.",
                        parts = setOf(p.id, r.first.id),
                    )
                    ma < LED_MIN_MA -> out += Issue(
                        Severity.Warning, "LED 저항",
                        "$label 전류가 약 ${fmtNumber(ma.coerceAtLeast(0.0))}mA라 어둡거나 켜지지 않을 수 있습니다.",
                        parts = setOf(p.id, r.first.id),
                    )
                }
                continue
            }
            // 극성 반대
            val reverseSource = sourceVolts(kn) ?: resistorsOn(kn).firstNotNullOfOrNull { sourceVolts(it.third) }
            val reverseSink = an?.pins?.any { roleOf(it) == PinRole.Ground } == true ||
                resistorsOn(an).any { r -> r.third?.pins?.any { roleOf(it) == PinRole.Ground } == true }
            if (reverseSource != null && reverseSink) {
                out += Issue(
                    Severity.Warning, "LED 극성", "$label 의 방향이 반대로 보입니다(애노드가 GND 쪽).",
                    parts = setOf(p.id), pins = setOf(PinRef(p.id, a.id), PinRef(p.id, k.id)),
                )
            }
        }
        return out
    }

    // ---------- 전압 ----------

    private fun voltageIssues(): List<Issue> {
        val out = mutableListOf<Issue>()
        for (n in nets) {
            val v = n.volts ?: continue
            for (ref in n.pins) {
                when (val r = roleOf(ref)) {
                    is PinRole.Gpio -> if (v > r.maxV + VOLT_EPS) out += Issue(
                        Severity.Error, "전압 초과", "${pinLabel(ref)}에 ${fmtNumber(v)}V가 걸립니다(최대 ${fmtNumber(r.maxV)}V).",
                        parts = setOf(ref.part), pins = setOf(ref),
                    )
                    is PinRole.SignalIn -> if (v > r.maxV + VOLT_EPS) out += Issue(
                        Severity.Error, "전압 초과", "${pinLabel(ref)}에 ${fmtNumber(v)}V가 걸립니다(최대 ${fmtNumber(r.maxV)}V).",
                        parts = setOf(ref.part), pins = setOf(ref),
                    )
                    is PinRole.PowerIn -> if (v > 0 && (v < r.minV - VOLT_EPS || v > r.maxV + VOLT_EPS)) out += Issue(
                        if (v > r.maxV + VOLT_EPS) Severity.Error else Severity.Warning, "전원 범위",
                        "${pinLabel(ref)}에 ${fmtNumber(v)}V가 들어갑니다(허용 ${fmtNumber(r.minV)}~${fmtNumber(r.maxV)}V).",
                        parts = setOf(ref.part), pins = setOf(ref),
                    )
                    else -> Unit
                }
            }
        }
        // 신호 레벨: GPIO로 구동하는 디지털 입력이 같은 부품 전원의 일정 비율보다 낮게 구동되는지
        for (n in nets) {
            val drive = n.pins.mapNotNull { (roleOf(it) as? PinRole.Gpio)?.highV }.maxOrNull() ?: continue
            if (n.pins.any { roleOf(it) is PinRole.PowerOut }) continue
            for (ref in n.pins) {
                val r = roleOf(ref) as? PinRole.SignalIn ?: continue
                val part = partOf(ref) ?: continue
                val supply = part.spec.electrical.pins.filter { it.role is PinRole.PowerIn }
                    .mapNotNull { netOf(PinRef(part.id, it.id))?.volts }.maxOrNull() ?: continue
                if (drive < r.minHighFraction * supply - VOLT_EPS) out += Issue(
                    Severity.Warning, "신호 레벨",
                    "${pinLabel(ref)}을(를) ${fmtNumber(drive)}V로 구동하는데 전원이 ${fmtNumber(supply)}V라 High 기준(${fmtNumber(r.minHighFraction * supply)}V)보다 낮습니다. 동작이 불안정할 수 있습니다(레벨 변환 권장).",
                    parts = setOf(part.id), pins = setOf(ref),
                )
            }
        }
        return out
    }

    // ---------- 전선 ----------

    private fun wireIssues(): List<Issue> {
        val out = mutableListOf<Issue>()
        val paths = layout.connections.mapNotNull { c -> layout.pathOf(c)?.let { c to it } }
        for ((c, path) in paths) {
            val half = c.medium.widthMm / 2
            val bands = path.zipWithNext().mapNotNull { (a, b) -> segmentBand(a, b, half) }
            // 전선 ↔ 부품 몸체 (양 끝 부품과 브레드보드 제외)
            for (p in layout.parts) {
                if (c.touches(p.id) || p.spec.electrical.acceptsInserts) continue
                val fp = p.footprint()
                if (bands.any { convexPolygonsOverlap(it, fp) }) out += Issue(
                    Severity.Warning, "전선 충돌", "${c.medium.label}이(가) ${p.name} 위를 지나갑니다.",
                    parts = setOf(p.id), connections = setOf(c.id),
                )
            }
            // 전선 ↔ 다른 핀 (브레드보드 구멍 제외)
            val crossed = mutableSetOf<PinRef>()
            for (p in layout.parts) {
                if (p.spec.electrical.acceptsInserts) continue
                for (pin in p.spec.electrical.pins) {
                    val ref = PinRef(p.id, pin.id)
                    if (ref == c.from || ref == c.to) continue
                    val pos = p.pinPosition(pin)
                    if (path.zipWithNext().any { (a, b) -> distToSegment(pos, a, b) <= half + PIN_RADIUS_MM }) crossed += ref
                }
            }
            if (crossed.isNotEmpty()) out += Issue(
                Severity.Warning, "전선 충돌", "${c.medium.label}이(가) 다른 핀(${crossed.joinToString { pinLabel(it) }}) 위를 지나갑니다.",
                parts = crossed.map { it.part }.toSet(), connections = setOf(c.id), pins = crossed,
            )
            // 듀폰 점퍼 길이
            val m = c.medium
            if (m is Medium.Dupont) {
                val need = pathLength(path)
                if (need > m.lengthMm) out += Issue(
                    Severity.Warning, "길이 부족", "${m.label}보다 경로가 깁니다(필요 약 ${fmtNumber(need)}mm).",
                    connections = setOf(c.id),
                )
            }
        }
        // 피복 없는 납땜 끝 ↔ 다른 넷의 핀·노출 끝
        val exposedEnds = layout.connections.filter { it.joint.exposed }.flatMap { c ->
            listOfNotNull(layout.pinWorld(c.from)?.let { Triple(c, c.from, it) }, layout.pinWorld(c.to)?.let { Triple(c, c.to, it) })
        }
        val allPins = layout.parts.flatMap { p -> p.spec.electrical.pins.map { PinRef(p.id, it.id) to p.pinPosition(it) } }
        val reported = mutableSetOf<Pair<ConnId, PinRef>>()
        for ((c, end, pos) in exposedEnds) {
            val endNet = netOf(end)
            for ((ref, pp) in allPins) {
                if (netOf(ref) == endNet || isBreadboardHole(ref)) continue
                if (dist(pos, pp) <= Connection.EXPOSED_RADIUS_MM + PIN_RADIUS_MM && reported.add(c.id to ref)) out += Issue(
                    Severity.Error, "노출 접촉",
                    "${pinLabel(end)}의 피복 없는 납땜이 다른 넷의 ${pinLabel(ref)}에 닿습니다. 열수축 튜브를 씌우거나 떨어뜨리세요.",
                    parts = setOf(end.part, ref.part), connections = setOf(c.id), pins = setOf(end, ref),
                )
            }
        }
        for (i in exposedEnds.indices) for (j in i + 1 until exposedEnds.size) {
            val (c1, e1, p1) = exposedEnds[i]
            val (c2, e2, p2) = exposedEnds[j]
            if (netOf(e1) == netOf(e2)) continue
            if (dist(p1, p2) <= 2 * Connection.EXPOSED_RADIUS_MM) out += Issue(
                Severity.Error, "노출 접촉", "피복 없는 납땜 ${pinLabel(e1)}와(과) ${pinLabel(e2)}가 서로 닿습니다.",
                parts = setOf(e1.part, e2.part), connections = setOf(c1.id, c2.id), pins = setOf(e1, e2),
            )
        }
        return out
    }

    companion object {
        /** 브레드보드 구멍과 핀의 거리가 이 안이면 꽂힌 것으로 본다(mm). */
        const val INSERT_TOLERANCE_MM = 0.6
        /** 핀을 원으로 볼 때의 반지름(mm). */
        const val PIN_RADIUS_MM = 0.5
        const val LED_MAX_MA = 20.0
        const val LED_MIN_MA = 1.0
        private const val VOLT_EPS = 0.05
        private const val CELL = 0.5

        fun dist(a: Vec2, b: Vec2): Double {
            val d = b - a
            return sqrt(d dot d)
        }

        fun distToSegment(p: Vec2, a: Vec2, b: Vec2): Double {
            val ab = b - a
            val len2 = ab dot ab
            if (len2 == 0.0) return dist(p, a)
            val t = (((p - a) dot ab) / len2).coerceIn(0.0, 1.0)
            return dist(p, a + ab * t)
        }

        /** 선분을 폭 2×[half]의 사각형으로. 길이 0이면 null. */
        fun segmentBand(a: Vec2, b: Vec2, half: Double): List<Vec2>? {
            val d = b - a
            val len = sqrt(d dot d)
            if (len == 0.0) return null
            val n = Vec2(-d.y / len * half, d.x / len * half)
            return listOf(a + n, b + n, b - n, a - n)
        }
    }
}

private class UnionFind(items: List<PinRef>) {
    private val parent = HashMap<PinRef, PinRef>().apply { items.forEach { put(it, it) } }
    operator fun contains(x: PinRef) = x in parent
    fun find(x: PinRef): PinRef {
        var r = x
        while (parent.getValue(r) != r) r = parent.getValue(r)
        var c = x
        while (parent.getValue(c) != r) { val n = parent.getValue(c); parent[c] = r; c = n }
        return r
    }
    fun union(a: PinRef, b: PinRef) {
        val ra = find(a); val rb = find(b)
        if (ra != rb) parent[ra] = rb
    }
}
