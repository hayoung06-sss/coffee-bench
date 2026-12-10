package com.hayoung.coffeebench.desktop

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.hayoung.coffeebench.core.Layout
import com.hayoung.coffeebench.render2d.BenchScreen
import com.hayoung.coffeebench.render2d.BenchScreenSize
import com.hayoung.coffeebench.render2d.BenchState
import kotlinx.coroutines.delay
import java.awt.FileDialog
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.beans.PropertyChangeListener
import java.io.File
import javax.imageio.ImageIO
import javax.swing.JOptionPane

/** 창·작업 표시줄 아이콘. tools/icon/apply-icon.ps1이 resources/icon.png를 만든다. */
private fun loadAppIcon(): BitmapPainter? =
    Thread.currentThread().contextClassLoader.getResourceAsStream("icon.png")
        ?.use { ImageIO.read(it) }
        ?.let { BitmapPainter(it.toComposeImageBitmap()) }

/** 자동 백업 간격. */
private const val BACKUP_INTERVAL_MS = 60_000L

fun main() = application {
    val calibrationStore = remember { CalibrationStore() }
    val settings = remember { AppSettings() }
    val (initialLibrary, libraryError) = remember { LibraryStore.load() }
    var library by remember { mutableStateOf(initialLibrary) }
    val state = remember { BenchState() }
    var currentFile by remember { mutableStateOf<File?>(null) }
    var notice by remember { mutableStateOf(libraryError) }
    // 창 닫기 콜백은 Window 밖에 있어서, 창 안에서 만든 DocumentActions를 담아 둔다(상태 아님).
    val docRef = remember { arrayOfNulls<DocumentActions>(1) }

    fun quit() {
        if (docRef[0]?.confirmDiscard() != false) {
            Backup.clear(currentFile)
            exitApplication()
        }
    }

    val appIcon = remember { loadAppIcon() }

    Window(
        onCloseRequest = ::quit,
        title = "${currentFile?.name ?: "제목 없음"}${if (state.isDirty) " *" else ""} — CoffeeBench",
        state = rememberWindowState(width = 1440.dp, height = 900.dp),
        icon = appIcon,
    ) {
        val doc = remember {
            DocumentActions(
                window = this,
                state = state,
                settings = settings,
                getFile = { currentFile },
                setFile = { currentFile = it },
                setNotice = { notice = it },
            ).also { docRef[0] = it }
        }

        // 시작: 마지막 파일을 열고, 비정상 종료로 남은 백업이 있으면 복구를 묻는다.
        LaunchedEffect(Unit) { doc.startup() }

        // 저장 안 한 변경이 있으면 주기적으로 백업한다.
        LaunchedEffect(Unit) {
            while (true) {
                delay(BACKUP_INTERVAL_MS)
                if (state.isDirty) runCatching { Backup.write(currentFile, state.layout) }
            }
        }

        doc.pendingBackup?.let { backup ->
            AlertDialog(
                onDismissRequest = {},
                title = { Text("백업 복구") },
                text = {
                    Text(
                        "지난번에 저장하지 않고 끝난 작업의 자동 백업이 있습니다.\n" +
                            "(${backup.name}, ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm").format(backup.lastModified())})\n" +
                            "복구할까요? 복구한 뒤 저장해야 파일에 반영됩니다.",
                    )
                },
                confirmButton = { TextButton(onClick = { doc.resolveBackup(true) }) { Text("복구") } },
                dismissButton = { TextButton(onClick = { doc.resolveBackup(false) }) { Text("버리기") } },
            )
        }

        MenuBar {
            Menu("파일") {
                Item("새로 만들기", shortcut = KeyShortcut(Key.N, ctrl = true), onClick = doc::newFile)
                Item("열기…", shortcut = KeyShortcut(Key.O, ctrl = true), onClick = doc::openDialog)
                Menu("최근 파일") {
                    val recent = settings.recentFiles
                    if (recent.isEmpty()) Item("(없음)", enabled = false, onClick = {})
                    recent.forEach { f -> Item(f.absolutePath, onClick = { doc.open(f) }) }
                }
                Separator()
                Item("저장", shortcut = KeyShortcut(Key.S, ctrl = true), onClick = { doc.save() })
                Item("다른 이름으로 저장…", shortcut = KeyShortcut(Key.S, ctrl = true, shift = true), onClick = { doc.saveAs() })
                Separator()
                Item("끝내기", onClick = ::quit)
            }
        }

        // 이보다 좁으면 도구 모음이 잘리므로 창을 더 줄이지 못하게 한다(창 크기 단위는 dp와 같음).
        LaunchedEffect(Unit) {
            window.minimumSize = java.awt.Dimension(BenchScreenSize.MIN_WIDTH_DP, BenchScreenSize.MIN_HEIGHT_DP)
        }

        val display = rememberDisplay()
        var calibration by remember(display.key) { mutableStateOf(calibrationStore.load(display.key)) }
        BenchScreen(
            state = state,
            library = library,
            onLibraryChange = {
                library = it
                runCatching { LibraryStore.save(it) }.onFailure { e -> notice = "라이브러리 저장 실패: ${e.message}" }
            },
            calibration = calibration,
            fallbackPxPerMm = display.fallbackPxPerMm,
            displayName = display.label,
            onCalibrationChange = {
                calibration = it
                calibrationStore.save(display.key, it)
            },
            notice = notice,
        )
    }
}

private class DocumentActions(
    private val window: FrameWindowScope,
    private val state: BenchState,
    private val settings: AppSettings,
    private val getFile: () -> File?,
    private val setFile: (File?) -> Unit,
    private val setNotice: (String?) -> Unit,
) {
    /**
     * 저장 안 한 변경이 있으면 저장할지 묻는다. 계속 진행해도 되면 true.
     * 「예」를 골랐는데 파일 이름이 없으면 「다른 이름으로 저장」을 띄운다.
     */
    fun confirmDiscard(): Boolean {
        if (!state.isDirty) return true
        val answer = JOptionPane.showConfirmDialog(
            window.window,
            "저장하지 않은 변경이 있습니다. 저장할까요?",
            "CoffeeBench",
            JOptionPane.YES_NO_CANCEL_OPTION,
            JOptionPane.WARNING_MESSAGE,
        )
        return when (answer) {
            JOptionPane.YES_OPTION -> save()
            JOptionPane.NO_OPTION -> true
            else -> false
        }
    }

    /** 비정상 종료로 남은 백업. 화면에서 복구 여부를 묻는다. */
    var pendingBackup by mutableStateOf<File?>(null)
        private set

    /** 시작: 마지막 파일을 열고, 그 파일(또는 제목 없음)의 백업이 남아 있으면 복구를 묻도록 표시한다. */
    fun startup() {
        settings.lastFile?.let { open(it, askDiscard = false) }
        pendingBackup = Backup.pending(getFile())
    }

    fun resolveBackup(restore: Boolean) {
        val backup = pendingBackup ?: return
        pendingBackup = null
        if (!restore) {
            Backup.clear(getFile())
            return
        }
        runCatching { readProject(backup) }
            .onSuccess { restored ->
                // 복구한 내용은 "저장 안 한 변경"으로 둔다.
                state.edit(restored)
                setNotice("백업에서 복구했습니다. 저장해야 파일에 반영됩니다")
            }
            .onFailure { setNotice("백업을 읽지 못했습니다: ${it.message}") }
    }

    fun newFile() {
        if (!confirmDiscard()) return
        Backup.clear(getFile())
        state.load(Layout())
        setFile(null)
        settings.clearLast()
        setNotice(null)
    }

    fun openDialog() {
        if (!confirmDiscard()) return
        val f = chooseFile(FileDialog.LOAD) ?: return
        open(f, askDiscard = false)
    }

    fun open(f: File, askDiscard: Boolean = true) {
        if (askDiscard && !confirmDiscard()) return
        runCatching { readProject(f) }
            .onSuccess { layout ->
                Backup.clear(getFile())
                state.load(layout)
                setFile(f)
                settings.opened(f)
                setNotice("${f.name}을(를) 열었습니다")
            }
            .onFailure { setNotice("${f.name}을(를) 열지 못했습니다: ${it.message}") }
    }

    fun save(): Boolean {
        val f = getFile() ?: return saveAs()
        return write(f)
    }

    fun saveAs(): Boolean {
        val f = chooseFile(FileDialog.SAVE) ?: return false
        val target = if (f.name.endsWith(".cbx", ignoreCase = true)) f else File(f.parentFile, f.name + ".cbx")
        val previous = getFile()
        return write(target).also {
            if (it) {
                Backup.clear(previous)
                setFile(target)
                settings.opened(target)
            }
        }
    }

    private fun write(f: File): Boolean = runCatching {
        writeProject(f, state.layout)
        state.markSaved()
        Backup.clear(f)
        setNotice("${f.name}에 저장했습니다")
        true
    }.getOrElse {
        setNotice("저장하지 못했습니다: ${it.message}")
        false
    }

    private fun chooseFile(mode: Int): File? {
        val dialog = FileDialog(window.window, if (mode == FileDialog.LOAD) "열기" else "저장", mode)
        dialog.file = getFile()?.name ?: "*.cbx"
        getFile()?.parentFile?.let { dialog.directory = it.absolutePath }
        dialog.setFilenameFilter { _, name -> name.endsWith(".cbx", ignoreCase = true) }
        dialog.isVisible = true
        val name = dialog.file ?: return null
        return File(dialog.directory, name)
    }
}

/** 창이 놓인 모니터를 추적한다. 다른 모니터로 옮기거나 배율이 바뀌면 바뀐다. */
@Composable
private fun FrameWindowScope.rememberDisplay(): DisplayInfo {
    var display by remember { mutableStateOf(DisplayInfo.of(window.graphicsConfiguration)) }
    DisposableEffect(window) {
        val refresh = { display = DisplayInfo.of(window.graphicsConfiguration) }
        val moved = object : ComponentAdapter() {
            override fun componentMoved(e: ComponentEvent) = refresh()
            override fun componentResized(e: ComponentEvent) = refresh()
        }
        val gcChanged = PropertyChangeListener { refresh() }
        window.addComponentListener(moved)
        window.addPropertyChangeListener("graphicsConfiguration", gcChanged)
        onDispose {
            window.removeComponentListener(moved)
            window.removePropertyChangeListener("graphicsConfiguration", gcChanged)
        }
    }
    return display
}
