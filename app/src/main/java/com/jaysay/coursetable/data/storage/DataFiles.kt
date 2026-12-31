package com.jaysay.coursetable.data.storage

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/** All readers (including receivers and widgets) share this process monitor.
 * A committed marker describes the exact pre-write file set, including missing files.
 * A crash before the marker is removed rolls back both stores on the next access.
 */
internal object DataFiles {
    private val names = listOf("tables.json", "tables.json.bak", "preferences.json", "preferences.json.bak")

    @Synchronized fun <T> access(dir: File, block: () -> T): T {
        recover(dir)
        return block()
    }

    @Synchronized fun <T> transaction(dir: File, block: () -> T): T {
        recover(dir)
        dir.mkdirs()
        val marker = File(dir, ".paired-write")
        val pending = File(dir, ".paired-write.tmp")
        val present = names.map { name ->
            val source = File(dir, name)
            if (source.exists()) {
                copySynced(source, File(dir, "$name.rollback"))
                '1'
            } else '0'
        }.joinToString("")
        FileOutputStream(pending).use { it.write(present.toByteArray()); it.fd.sync() }
        Files.move(pending.toPath(), marker.toPath(), ATOMIC_MOVE)
        try {
            val result = block()
            check(marker.delete())
            cleanup(dir)
            return result
        } catch (failure: Throwable) {
            runCatching { recover(dir) }.onFailure(failure::addSuppressed)
            throw failure
        }
    }

    private fun recover(dir: File) {
        val marker = File(dir, ".paired-write")
        if (!marker.exists()) return
        val flags = marker.readText()
        check(flags.length == names.size && flags.all { it == '0' || it == '1' })
        names.forEachIndexed { i, name ->
            val target = File(dir, name)
            if (flags[i] == '1') {
                val pending = File(dir, "$name.recovering")
                copySynced(File(dir, "$name.rollback"), pending)
                Files.move(pending.toPath(), target.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
            } else if (target.exists()) check(target.delete())
        }
        check(marker.delete())
        cleanup(dir)
    }

    private fun cleanup(dir: File) {
        names.forEach { File(dir, "$it.rollback").delete() }
    }

    private fun copySynced(source: File, target: File) {
        source.inputStream().use { input ->
            FileOutputStream(target).use { output -> input.copyTo(output); output.fd.sync() }
        }
    }
}
