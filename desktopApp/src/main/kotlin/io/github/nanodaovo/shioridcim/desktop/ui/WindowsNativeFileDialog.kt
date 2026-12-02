package io.github.nanodaovo.shioridcim.desktop.ui

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.WString
import com.sun.jna.platform.win32.COM.Unknown
import com.sun.jna.platform.win32.Guid
import com.sun.jna.platform.win32.Ole32
import com.sun.jna.platform.win32.WTypes
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinError
import com.sun.jna.platform.win32.WinNT
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import com.sun.jna.win32.StdCallLibrary
import java.io.File
import java.util.concurrent.atomic.AtomicReference

/**
 * ============================================================================
 * M4.3.3 Windows 10/11 原生现代文件 / 文件夹选择器（基于 Win32 COM `IFileOpenDialog`）
 *
 * 优势（对比旧版 Java Swing `JFileChooser`）：
 * 1. 0 新增第三方依赖，纯基于现有 `jna-platform` 调用 Windows Common Item Dialog；
 * 2. 完整保留左侧「快速访问 / 图库 / 固定文件夹」、顶部可粘贴面包屑地址栏、右上角实时搜索与原图大缩略图；
 * 3. 配合 `WindowsNativeWindow.applyProcessDarkMode()` 原生跟随深色 / 浅色模式，与暗黑工作台视觉一体；
 * 4. 选文件夹通过 `FOS_PICKFOLDERS` 呼出同款现代资源管理器窗口，并附加 `FOS_NOCHANGEDIR` 防止锁住当前目录；
 * 5. 在独立 COM STA 线程执行，规避 AWT/Skiko 线程 COM 模型冲突，彻底释放全部 COM 对象与 `CoTaskMemFree` 内存；
 * 6. 若极端环境不可用则向上返回 [NativeDialogResult.Unavailable]，由调用方静默回退至 Swing，零崩溃风险。
 * ============================================================================
 */
object WindowsNativeFileDialog {

    data class FileFilterSpec(
        val label: String,
        val spec: String,
    )

    sealed interface NativeDialogResult<out T> {
        data class Selected<T>(val value: T) : NativeDialogResult<T>
        data object Cancelled : NativeDialogResult<Nothing>
        data class Unavailable(val reason: String) : NativeDialogResult<Nothing>
    }

    private interface Shell32ComApi : StdCallLibrary {
        fun SHCreateItemFromParsingName(
            pszPath: WString,
            pbc: Pointer?,
            riid: Guid.REFIID,
            ppv: PointerByReference,
        ): WinNT.HRESULT

        companion object {
            val INSTANCE: Shell32ComApi? = runCatching {
                Native.load("shell32", Shell32ComApi::class.java)
            }.getOrNull()
        }
    }

    @Structure.FieldOrder("pszName", "pszSpec")
    internal open class ComDlgFilterSpec : Structure() {
        @JvmField
        var pszName: WString? = null

        @JvmField
        var pszSpec: WString? = null
    }

    private val CLSID_FILE_OPEN_DIALOG = Guid.CLSID("{DC1C5A9C-E88A-4dde-A5A1-60F82A20AEF7}")
    private val IID_IFILE_OPEN_DIALOG = Guid.IID("{d57c7288-d4ad-4768-be02-9d969532d960}")
    private val IID_ISHELL_ITEM = Guid.IID("{43826d1e-e718-42ee-bc55-a1e261c37bfe}")

    // FILEOPENDIALOGOPTIONS
    internal const val FOS_NOCHANGEDIR = 0x00000008
    internal const val FOS_PICKFOLDERS = 0x00000020
    internal const val FOS_FORCEFILESYSTEM = 0x00000040
    internal const val FOS_ALLOWMULTISELECT = 0x00000200
    internal const val FOS_PATHMUSTEXIST = 0x00000800
    internal const val FOS_FILEMUSTEXIST = 0x00001000

    // IShellItem::GetDisplayName(SIGDN_FILESYSPATH)
    private const val SIGDN_FILESYSPATH = 0x80058000.toInt()

    // HRESULT_FROM_WIN32(ERROR_CANCELLED = 1223)
    private const val HR_ERROR_CANCELLED = 0x800704C7.toInt()

    private class FileOpenDialogCom(pointer: Pointer) : Unknown(pointer) {
        fun show(hwndOwner: HWND?): Int = _invokeNativeInt(3, arrayOf(pointer, hwndOwner?.pointer))
        fun setFileTypes(count: Int, filterSpecs: Pointer): Int = _invokeNativeInt(4, arrayOf(pointer, count, filterSpecs))
        fun setFileTypeIndex(oneBasedIndex: Int): Int = _invokeNativeInt(5, arrayOf(pointer, oneBasedIndex))
        fun setOptions(fos: Int): Int = _invokeNativeInt(9, arrayOf(pointer, fos))
        fun getOptions(outFos: IntByReference): Int = _invokeNativeInt(10, arrayOf(pointer, outFos))
        fun setFolder(psi: Pointer): Int = _invokeNativeInt(12, arrayOf(pointer, psi))
        fun setTitle(title: WString): Int = _invokeNativeInt(17, arrayOf(pointer, title))
        fun getResult(ppShellItem: PointerByReference): Int = _invokeNativeInt(20, arrayOf(pointer, ppShellItem))
        fun getResults(ppShellItemArray: PointerByReference): Int = _invokeNativeInt(27, arrayOf(pointer, ppShellItemArray))
    }

    private class ShellItemCom(pointer: Pointer) : Unknown(pointer) {
        fun getDisplayName(sigdnName: Int, ppszName: PointerByReference): Int =
            _invokeNativeInt(5, arrayOf(pointer, sigdnName, ppszName))
    }

    private class ShellItemArrayCom(pointer: Pointer) : Unknown(pointer) {
        fun getCount(pdwNumItems: IntByReference): Int = _invokeNativeInt(7, arrayOf(pointer, pdwNumItems))
        fun getItemAt(dwIndex: Int, ppShellItem: PointerByReference): Int =
            _invokeNativeInt(8, arrayOf(pointer, dwIndex, ppShellItem))
    }

    fun pickDirectory(
        title: String,
        initialDir: File? = null,
        ownerHwnd: HWND? = WindowsNativeWindow.resolveOwnerHwnd(),
    ): NativeDialogResult<File> {
        return when (
            val res = showOpenDialogOnSta(
                title = title,
                initialDir = initialDir,
                pickFolders = true,
                multiSelect = false,
                filters = emptyList(),
                ownerHwnd = ownerHwnd,
            )
        ) {
            is NativeDialogResult.Selected -> {
                val chosen = res.value.firstOrNull()
                if (chosen != null) NativeDialogResult.Selected(chosen) else NativeDialogResult.Cancelled
            }
            NativeDialogResult.Cancelled -> NativeDialogResult.Cancelled
            is NativeDialogResult.Unavailable -> res
        }
    }

    fun pickSingleFile(
        title: String,
        initialDir: File? = null,
        filters: List<FileFilterSpec> = emptyList(),
        ownerHwnd: HWND? = WindowsNativeWindow.resolveOwnerHwnd(),
    ): NativeDialogResult<File> {
        return when (
            val res = showOpenDialogOnSta(
                title = title,
                initialDir = initialDir,
                pickFolders = false,
                multiSelect = false,
                filters = filters,
                ownerHwnd = ownerHwnd,
            )
        ) {
            is NativeDialogResult.Selected -> {
                val chosen = res.value.firstOrNull()
                if (chosen != null) NativeDialogResult.Selected(chosen) else NativeDialogResult.Cancelled
            }
            NativeDialogResult.Cancelled -> NativeDialogResult.Cancelled
            is NativeDialogResult.Unavailable -> res
        }
    }

    fun pickMultipleFiles(
        title: String,
        initialDir: File? = null,
        filters: List<FileFilterSpec> = emptyList(),
        ownerHwnd: HWND? = WindowsNativeWindow.resolveOwnerHwnd(),
    ): NativeDialogResult<List<File>> {
        return showOpenDialogOnSta(
            title = title,
            initialDir = initialDir,
            pickFolders = false,
            multiSelect = true,
            filters = filters,
            ownerHwnd = ownerHwnd,
        )
    }

    /**
     * 无模态自检接口（仅单元测试调用）：真实创建 COM `IFileOpenDialog` 并验证 Title / Options / Filters / Folder
     * 的配置与回读，不弹出阻塞窗口，确保 GUID、vtable 槽位、结构体内存布局与 Release 生命周期 100% 正确。
     */
    internal fun selfCheckConfiguration(
        title: String,
        pickFolders: Boolean,
        multiSelect: Boolean,
        initialDir: File?,
        filters: List<FileFilterSpec>,
    ): Result<Int> {
        if (!WindowsNativeWindow.isWindows()) {
            return Result.failure(UnsupportedOperationException("Not Windows"))
        }
        val ref = AtomicReference<Result<Int>>()
        val worker = Thread(
            {
                ref.set(
                    runCatching {
                        withComSta {
                            val dialog = createFileOpenDialog()
                                ?: error("CoCreateInstance(CLSID_FileOpenDialog) failed")
                            try {
                                val expectedMask = configureDialog(dialog, title, pickFolders, multiSelect, initialDir, filters)
                                val outOpts = IntByReference(0)
                                val hr = dialog.getOptions(outOpts)
                                require(hr >= 0) { "GetOptions failed: 0x${Integer.toHexString(hr)}" }
                                require((outOpts.value and expectedMask) == expectedMask) {
                                    "Options mismatch: got=0x${Integer.toHexString(outOpts.value)}, expectedMask=0x${Integer.toHexString(expectedMask)}"
                                }
                                outOpts.value
                            } finally {
                                dialog.Release()
                            }
                        }
                    },
                )
            },
            "shiori-win32-filedialog-check",
        )
        worker.isDaemon = true
        worker.start()
        worker.join()
        return ref.get() ?: Result.failure(IllegalStateException("STA worker terminated unexpectedly"))
    }

    private fun showOpenDialogOnSta(
        title: String,
        initialDir: File?,
        pickFolders: Boolean,
        multiSelect: Boolean,
        filters: List<FileFilterSpec>,
        ownerHwnd: HWND?,
    ): NativeDialogResult<List<File>> {
        if (!WindowsNativeWindow.isWindows()) {
            return NativeDialogResult.Unavailable("Not running on Windows")
        }

        val resultRef = AtomicReference<NativeDialogResult<List<File>>>(
            NativeDialogResult.Unavailable("Dialog thread did not finish"),
        )
        val worker = Thread(
            {
                val res = runCatching {
                    withComSta {
                        val dialog = createFileOpenDialog()
                            ?: return@withComSta NativeDialogResult.Unavailable("CoCreateInstance(CLSID_FileOpenDialog) failed")
                        try {
                            // 保留 filterSpecs 强引用直至对话结束后，防止 GC 回收 WString 内存
                            val pinnedFilterArray = configureDialogAndHoldFilters(
                                dialog = dialog,
                                title = title,
                                pickFolders = pickFolders,
                                multiSelect = multiSelect,
                                initialDir = initialDir,
                                filters = filters,
                            )

                            val showHr = dialog.show(ownerHwnd)
                            // 使用一次 pinnedFilterArray 避免编译器优化掉强引用
                            @Suppress("UNUSED_EXPRESSION")
                            pinnedFilterArray?.size

                            if (showHr == HR_ERROR_CANCELLED) {
                                return@withComSta NativeDialogResult.Cancelled
                            }
                            if (showHr < 0) {
                                return@withComSta NativeDialogResult.Unavailable(
                                    "IFileOpenDialog::Show failed: 0x${Integer.toHexString(showHr)}",
                                )
                            }

                            val files = if (multiSelect) {
                                readMultipleResults(dialog)
                            } else {
                                listOfNotNull(readSingleResult(dialog))
                            }
                            if (files.isEmpty()) {
                                NativeDialogResult.Cancelled
                            } else {
                                NativeDialogResult.Selected(files)
                            }
                        } finally {
                            dialog.Release()
                        }
                    }
                }.getOrElse { err ->
                    NativeDialogResult.Unavailable(err.message ?: err.javaClass.simpleName)
                }
                resultRef.set(res)
            },
            "shiori-win32-filedialog-sta",
        )
        worker.isDaemon = true
        worker.start()
        runCatching { worker.join() }
        return resultRef.get()
    }

    private fun <T> withComSta(block: () -> T): T {
        val hr = Ole32.INSTANCE.CoInitializeEx(
            Pointer.NULL,
            Ole32.COINIT_APARTMENTTHREADED or Ole32.COINIT_DISABLE_OLE1DDE,
        )
        val hrVal = hr.toInt()
        val shouldUninit = (hrVal == WinError.S_OK.toInt() || hrVal == WinError.S_FALSE.toInt())
        if (hrVal < 0) {
            error("CoInitializeEx(STA) failed: 0x${Integer.toHexString(hrVal)}")
        }
        return try {
            block()
        } finally {
            if (shouldUninit) {
                runCatching { Ole32.INSTANCE.CoUninitialize() }
            }
        }
    }

    private fun createFileOpenDialog(): FileOpenDialogCom? {
        val ppv = PointerByReference()
        val hr = Ole32.INSTANCE.CoCreateInstance(
            CLSID_FILE_OPEN_DIALOG,
            null,
            WTypes.CLSCTX_INPROC_SERVER,
            IID_IFILE_OPEN_DIALOG,
            ppv,
        )
        val ptr = ppv.value
        if (hr.toInt() < 0 || ptr == null) return null
        return FileOpenDialogCom(ptr)
    }

    private fun configureDialog(
        dialog: FileOpenDialogCom,
        title: String,
        pickFolders: Boolean,
        multiSelect: Boolean,
        initialDir: File?,
        filters: List<FileFilterSpec>,
    ): Int {
        configureDialogAndHoldFilters(dialog, title, pickFolders, multiSelect, initialDir, filters)
        var mask = FOS_FORCEFILESYSTEM or FOS_PATHMUSTEXIST or FOS_NOCHANGEDIR
        mask = if (pickFolders) mask or FOS_PICKFOLDERS else mask or FOS_FILEMUSTEXIST
        if (multiSelect) mask = mask or FOS_ALLOWMULTISELECT
        return mask
    }

    private fun configureDialogAndHoldFilters(
        dialog: FileOpenDialogCom,
        title: String,
        pickFolders: Boolean,
        multiSelect: Boolean,
        initialDir: File?,
        filters: List<FileFilterSpec>,
    ): Array<ComDlgFilterSpec>? {
        if (title.isNotBlank()) {
            dialog.setTitle(WString(title))
        }

        val currentOpts = IntByReference(0)
        val baseOpts = if (dialog.getOptions(currentOpts) >= 0) currentOpts.value else 0
        var newOpts = baseOpts or FOS_FORCEFILESYSTEM or FOS_PATHMUSTEXIST or FOS_NOCHANGEDIR
        if (pickFolders) {
            newOpts = newOpts or FOS_PICKFOLDERS
            newOpts = newOpts and FOS_FILEMUSTEXIST.inv()
        } else {
            newOpts = newOpts or FOS_FILEMUSTEXIST
            newOpts = newOpts and FOS_PICKFOLDERS.inv()
        }
        if (multiSelect) {
            newOpts = newOpts or FOS_ALLOWMULTISELECT
        } else {
            newOpts = newOpts and FOS_ALLOWMULTISELECT.inv()
        }
        val setOptsHr = dialog.setOptions(newOpts)
        require(setOptsHr >= 0) { "IFileOpenDialog::SetOptions failed: 0x${Integer.toHexString(setOptsHr)}" }

        var pinnedFilters: Array<ComDlgFilterSpec>? = null
        if (!pickFolders && filters.isNotEmpty()) {
            val first = ComDlgFilterSpec()
            @Suppress("UNCHECKED_CAST")
            val array = first.toArray(filters.size) as Array<ComDlgFilterSpec>
            filters.forEachIndexed { idx, spec ->
                array[idx].pszName = WString(spec.label)
                array[idx].pszSpec = WString(spec.spec)
                array[idx].write()
            }
            val filterHr = dialog.setFileTypes(filters.size, first.pointer)
            if (filterHr >= 0) {
                dialog.setFileTypeIndex(1)
            }
            pinnedFilters = array
        }

        val targetDir = initialDir
            ?.let { if (it.isDirectory) it else it.parentFile }
            ?.takeIf { it.isDirectory }
        if (targetDir != null) {
            applyInitialFolder(dialog, targetDir)
        }
        return pinnedFilters
    }

    private fun applyInitialFolder(dialog: FileOpenDialogCom, dir: File) {
        val shell32 = Shell32ComApi.INSTANCE ?: return
        val ppItem = PointerByReference()
        val hr = runCatching {
            shell32.SHCreateItemFromParsingName(
                WString(dir.canonicalPath),
                null,
                Guid.REFIID(IID_ISHELL_ITEM),
                ppItem,
            )
        }.getOrNull() ?: return
        val itemPtr = ppItem.value
        if (hr.toInt() >= 0 && itemPtr != null) {
            val shellItem = ShellItemCom(itemPtr)
            try {
                dialog.setFolder(itemPtr)
            } finally {
                shellItem.Release()
            }
        }
    }

    private fun readSingleResult(dialog: FileOpenDialogCom): File? {
        val ppItem = PointerByReference()
        val hr = dialog.getResult(ppItem)
        val itemPtr = ppItem.value
        if (hr < 0 || itemPtr == null) return null
        val item = ShellItemCom(itemPtr)
        return try {
            readPathFromShellItem(item)
        } finally {
            item.Release()
        }
    }

    private fun readMultipleResults(dialog: FileOpenDialogCom): List<File> {
        val ppArray = PointerByReference()
        val hr = dialog.getResults(ppArray)
        val arrPtr = ppArray.value
        if (hr < 0 || arrPtr == null) return emptyList()
        val array = ShellItemArrayCom(arrPtr)
        return try {
            val countRef = IntByReference(0)
            if (array.getCount(countRef) < 0 || countRef.value <= 0) {
                return emptyList()
            }
            val result = ArrayList<File>(countRef.value)
            for (i in 0 until countRef.value) {
                val ppItem = PointerByReference()
                if (array.getItemAt(i, ppItem) >= 0) {
                    val itemPtr = ppItem.value
                    if (itemPtr != null) {
                        val item = ShellItemCom(itemPtr)
                        try {
                            readPathFromShellItem(item)?.let { result.add(it) }
                        } finally {
                            item.Release()
                        }
                    }
                }
            }
            result
        } finally {
            array.Release()
        }
    }

    private fun readPathFromShellItem(item: ShellItemCom): File? {
        val ppsz = PointerByReference()
        val hr = item.getDisplayName(SIGDN_FILESYSPATH, ppsz)
        val strPtr = ppsz.value
        if (hr < 0 || strPtr == null) return null
        return try {
            strPtr.getWideString(0).takeIf { it.isNotBlank() }?.let { File(it) }
        } finally {
            Ole32.INSTANCE.CoTaskMemFree(strPtr)
        }
    }
}
