package com.anztdree.anztdroid.cap.sandbox

import android.content.Context
import com.anztdree.anztdroid.core.workspace.WorkspaceFileGate
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.security.MessageDigest
import com.anztdree.anztdroid.core.workspace.SandboxTree
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 */
class SandboxDirs internal constructor(
    val root: File, val tmp: File, val nativeDir: File,
    val gate: WorkspaceFileGate,
    val tree: SandboxTree,
) {
    constructor(context: Context) : this(
        File(context.filesDir, "sandbox"), File(context.cacheDir, "proot-tmp"), File(context.applicationInfo.nativeLibraryDir),
        AndroidFdSys.gate, SandboxOwner.of(context).sandboxTree,
    )

    val rootfs: File get() = File(root, "rootfs")
    val work: File get() = File(root, "work")
    val skills: File get() = File(root, "skills")
    val procStandIns: File get() = File(root, "proc")
    val mcpCache: File get() = File(root, "mcp-cache")

    fun workspace(key: WorkspaceKey): File = File(work, dirName(key))

    fun lib(name: String): File = File(nativeDir, name)

    /**
     */
    suspend fun <T> exclusiveWrite(block: suspend () -> T): T = tree.exclusive { withContext(Dispatchers.IO) { block() } }

    suspend fun deleteWorkspace(key: WorkspaceKey) = deleteWorkDir(workspace(key).name)

    /**
     */
    suspend fun deleteWorkDir(dirName: String) {
        if (withContext(Dispatchers.IO) { !Files.exists(File(work, dirName).toPath(), LinkOption.NOFOLLOW_LINKS) }) return
        exclusiveWrite { gate.deleteTree(work, dirName) }
    }

    /**
     */
    fun ensureBindSources(workspace: File) {
        for (d in listOf(workspace, skills, tmp, mcpCache)) d.mkdirs()
    }

    private fun dirName(key: WorkspaceKey): String = when (key) {
        is WorkspaceKey.Project -> "p-${key.id}"
        is WorkspaceKey.Conversation -> conversationDirName(key.id)
    }

    private fun conversationDirName(id: String): String =
        if (SAFE_ID.matches(id)) "c-$id"
        else "h-" + MessageDigest.getInstance("SHA-256").digest(id.toByteArray()).joinToString("") { "%02x".format(it) }.take(32)

    private companion object {
        val SAFE_ID = Regex("^[A-Za-z0-9_-]{1,100}$")
    }
}
