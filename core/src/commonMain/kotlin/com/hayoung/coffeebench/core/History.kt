package com.hayoung.coffeebench.core

/**
 * 실행 취소/다시 실행 기록. 불변 객체.
 * 드래그처럼 이어지는 편집은 [preview]로 현재 값만 바꾸고, 끝날 때 [commit]으로 한 단계로 남긴다.
 */
class History<T> private constructor(
    val present: T,
    private val past: List<T>,
    private val future: List<T>,
    /** preview 중이면 preview를 시작하기 직전의 값. */
    private val previewBase: T?,
    private val previewing: Boolean,
    private val limit: Int,
) {
    constructor(initial: T, limit: Int = 200) : this(initial, emptyList(), emptyList(), null, false, limit)

    val canUndo: Boolean get() = past.isNotEmpty() || (previewing && previewBase != present)
    val canRedo: Boolean get() = future.isNotEmpty()

    /** 한 단계짜리 편집. preview 중이었다면 preview 전 값을 기준으로 한 단계가 된다. */
    fun push(value: T): History<T> {
        @Suppress("UNCHECKED_CAST")
        val base = if (previewing) previewBase as T else present
        if (value == base) return History(value, past, future, null, false, limit)
        return History(value, (past + base).takeLast(limit), emptyList(), null, false, limit)
    }

    /** 기록을 남기지 않고 현재 값만 바꾼다. 이어서 [commit] 또는 [cancelPreview]를 부른다. */
    fun preview(value: T): History<T> =
        History(value, past, future, if (previewing) previewBase else present, true, limit)

    fun commit(): History<T> = if (previewing) push(present) else this

    @Suppress("UNCHECKED_CAST")
    fun cancelPreview(): History<T> =
        if (previewing) History(previewBase as T, past, future, null, false, limit) else this

    fun undo(): History<T> {
        val s = commit()
        if (s.past.isEmpty()) return s
        return History(s.past.last(), s.past.dropLast(1), listOf(s.present) + s.future, null, false, limit)
    }

    fun redo(): History<T> {
        val s = commit()
        if (s.future.isEmpty()) return s
        return History(s.future.first(), s.past + s.present, s.future.drop(1), null, false, limit)
    }
}
