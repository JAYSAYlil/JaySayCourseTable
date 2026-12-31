package com.jaysay.coursetable.data.backup

import android.content.Context
import android.net.Uri
import com.jaysay.coursetable.data.storage.AtomicFileStore
import java.io.File
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.jaysay.coursetable.data.diagnostics.ServiceStatusStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 启动时自动备份：向用户通过 SAF 选择过的文件位置静默覆盖写入完整备份。
 * 成功不提示，失败由调用方决定是否提示——自动行为不打扰是第一原则。
 */
object AutoBackup {
    private val writer = Mutex()

    suspend fun write(context: Context, uri: Uri, data: BackupData): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                writer.withLock {
                    val content = BackupCodec.encode(data)
                    val resolver = context.contentResolver
                    // SAF providers need not support rename. Keep the last readable copy
                    // in private storage before truncating, and repair a failed write.
                    fun read(): String {
                        val input = resolver.openInputStream(uri) ?: error("备份位置不可读")
                        return input.use {
                            val bytes = java.io.ByteArrayOutputStream()
                            val buffer = ByteArray(8192)
                            while (true) {
                                val n = it.read(buffer)
                                if (n < 0) break
                                require(bytes.size() + n <= BackupCodec.MAX_BYTES) { "备份文件过大" }
                                bytes.write(buffer, 0, n)
                            }
                            bytes.toString("UTF-8")
                        }
                    }
                    fun write(text: String) {
                        val stream = resolver.openOutputStream(uri, "wt") ?: error("备份位置不可写")
                        stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                        check(read() == text) { "备份回读校验失败" }
                    }
                    val previous = read()
                    if (previous.isNotEmpty()) {
                        BackupCodec.decode(previous)
                        AtomicFileStore(File(context.noBackupFilesDir, "previous-auto-backup.json")).write(previous)
                    }
                    try {
                        write(content)
                    } catch (failure: Exception) {
                        if (previous.isNotEmpty()) runCatching { write(previous) }.onFailure(failure::addSuppressed)
                        throw failure
                    }
                }
            }.also { ServiceStatusStore.record(context, "backup", it.isSuccess) }
        }
}
