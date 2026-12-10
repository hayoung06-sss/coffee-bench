package com.hayoung.coffeebench.desktop

import com.hayoung.coffeebench.core.DefaultLibrary
import com.hayoung.coffeebench.core.Layout
import com.hayoung.coffeebench.core.Library
import com.hayoung.coffeebench.core.io.ProjectXml
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties

/** 사용자 설정 폴더: Windows는 %APPDATA%\CoffeeBench, 그 밖은 ~/.config/CoffeeBench. */
object AppDirs {
    val base: File = (System.getenv("APPDATA")?.let(::File) ?: File(System.getProperty("user.home"), ".config"))
        .resolve("CoffeeBench")
    val calibration = base.resolve("calibration.properties")
    val settings = base.resolve("settings.properties")
    val library = base.resolve("library.xml")
    val backups = base.resolve("backup")
}

/** 임시 파일에 쓴 뒤 바꿔 넣어, 저장 중 앱이 죽어도 원본이 깨지지 않게 한다. */
fun writeAtomically(target: File, text: String) {
    target.absoluteFile.parentFile.mkdirs()
    val tmp = File(target.absoluteFile.parentFile, ".${target.name}.tmp")
    tmp.writeText(text, Charsets.UTF_8)
    try {
        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    } catch (_: Exception) {
        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}

fun readProject(file: File): Layout = ProjectXml.decode(file.readText(Charsets.UTF_8))

fun writeProject(file: File, layout: Layout) = writeAtomically(file, ProjectXml.encode(layout))

/** 최근 파일(최대 10개)과 마지막으로 연 파일. */
class AppSettings(private val file: File = AppDirs.settings) {
    private val props = Properties().apply { if (file.isFile) file.inputStream().use { load(it) } }

    val recentFiles: List<File>
        get() = (0 until MAX_RECENT).mapNotNull { props.getProperty("recent.$it")?.let(::File) }.filter { it.isFile }

    val lastFile: File? get() = props.getProperty("last")?.let(::File)?.takeIf { it.isFile }

    fun opened(f: File) {
        val list = (listOf(f.absoluteFile) + recentFiles.filter { it.absoluteFile != f.absoluteFile }).take(MAX_RECENT)
        (0 until MAX_RECENT).forEach { props.remove("recent.$it") }
        list.forEachIndexed { i, r -> props.setProperty("recent.$i", r.absolutePath) }
        props.setProperty("last", f.absolutePath)
        save()
    }

    fun clearLast() {
        props.remove("last")
        save()
    }

    private fun save() {
        file.parentFile.mkdirs()
        file.outputStream().use { props.store(it, "CoffeeBench settings") }
    }

    companion object {
        const val MAX_RECENT = 10
    }
}

/** 기본 부품 + 개인 부품(library.xml). 기본 부품의 최근 사용 시각도 library.xml에 둔다. */
object LibraryStore {
    fun load(file: File = AppDirs.library): Pair<Library, String?> {
        val base = Library(DefaultLibrary.items)
        if (!file.isFile) return base to null
        return try {
            val user = ProjectXml.decodeLibrary(file.readText(Charsets.UTF_8))
            val builtIns = DefaultLibrary.items.map { it.copy(lastUsed = user.builtInLastUsed[it.id]) }
            Library(builtIns + user.items) to null
        } catch (e: Exception) {
            // 깨진 파일은 덮어쓰지 않도록 옆으로 옮겨 둔다.
            val broken = File(file.parentFile, "library.broken-${System.currentTimeMillis()}.xml")
            file.renameTo(broken)
            base to "개인 라이브러리를 읽지 못해 ${broken.name}(으)로 옮겼습니다: ${e.message}"
        }
    }

    fun save(library: Library, file: File = AppDirs.library) = writeAtomically(file, ProjectXml.encodeLibrary(library))
}

/**
 * 자동 백업. 원본 파일은 건드리지 않고 backup 폴더에 따로 쓴다.
 * 정상적으로 저장하거나 저장하지 않고 닫기로 한 경우 지운다. 남아 있으면 비정상 종료로 보고 복구를 묻는다.
 */
object Backup {
    private const val UNTITLED = "제목없음"

    fun fileFor(project: File?): File {
        val key = project?.absolutePath?.let { "${it.substringAfterLast(File.separatorChar).removeSuffix(".cbx")}-${it.hashCode().toUInt().toString(16)}" }
            ?: UNTITLED
        return AppDirs.backups.resolve("$key.cbx.bak")
    }

    fun write(project: File?, layout: Layout) = writeAtomically(fileFor(project), ProjectXml.encode(layout))

    fun clear(project: File?) {
        fileFor(project).delete()
    }

    /** [project]의 백업이 있고 원본보다 새로우면 그 파일. */
    fun pending(project: File?): File? {
        val b = fileFor(project)
        if (!b.isFile) return null
        if (project != null && project.isFile && project.lastModified() >= b.lastModified()) return null
        return b
    }
}
