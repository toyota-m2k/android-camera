package io.github.toyota32k.secureCamera.utils

import io.github.toyota32k.logger.UtLog
import java.io.File
import java.util.UUID

object FileUtil {
    private val logger = UtLog("FileUtil", null, FileUtil::class.java)

    fun safeDeleteFile(file:File) {
        try {
            if (file.exists()) {
                file.delete()
            }
        } catch (_:Throwable) {
        }
    }

    fun File.safeDelete() {
        safeDeleteFile(this)
    }

    fun deleteAllFilesInDir(dir: File) {
        if (dir.isDirectory) {
            dir.listFiles()?.forEach { child ->
                deleteDir(child)
            }
        }
    }

    fun deleteDir(file: File) {
        if (file.isDirectory) {
            file.listFiles()?.forEach { child ->
                deleteDir(child)
            }
        }
        try {
            file.delete()
        } catch(_:Throwable) {
        }
    }

    /**
     * ファイルを移動する。リネームできなければコピーする。
     * File.renameTo() は、失敗しても例外を投げずに false を返すので、必ず戻り値を確認すること。
     * @return true: 移動できた / false: 失敗（src は元のまま。書きかけの dst は残さない）
     */
    private fun moveFile(src:File, dst:File):Boolean {
        if (src.renameTo(dst)) return true
        logger.warn("cannot rename, trying to copy: ${src.name} -> ${dst.name}")
        return try {
            src.copyTo(dst, overwrite = true)
            if (dst.length() != src.length()) throw IllegalStateException("copied file is incomplete.")
            // src を消せなければ、移動できていないので失敗とする（dst は下の catch で取り除く）
            if (!src.delete()) throw IllegalStateException("cannot delete the source file.")
            true
        } catch (e:Throwable) {
            logger.error(e, "cannot copy")
            safeDeleteFile(dst)
            false
        }
    }

    /**
     * dstFile を srcFile で置き換える。
     * 失敗したときは、dstFile を元の内容に戻す。戻すこともできなければ、バックアップを backupDir に残す。
     *
     * @return true: 置き換えた / false: 失敗（呼び出し元は、元のデータを消してはならない）
     */
    fun safeOverwrite(srcFile:File, dstFile:File, backupDir:File):Boolean {
        return safeOverwrite(srcFile, dstFile, backupDir, ::moveFile)
    }

    internal fun safeOverwrite(srcFile:File, dstFile:File, backupDir:File, move:(File,File)->Boolean):Boolean {
        if (!srcFile.isFile || srcFile.length() == 0L) {
            logger.error("no source file: ${srcFile.name}")
            return false
        }
        if (!dstFile.exists()) {
            return move(srcFile, dstFile)
        }
        // dstをバックアップ（残っている他のバックアップを上書きしないよう、毎回違う名前にする）
        val bakFile = File(backupDir, "tc-backup-${UUID.randomUUID()}")
        if (!move(dstFile, bakFile)) {
            logger.error("cannot backup")
            return false
        }
        if (move(srcFile, dstFile)) {
            safeDeleteFile(bakFile)
            return true
        }
        // 置き換えられなかったので、バックアップから復元する。
        logger.error("cannot overwrite")
        if (!move(bakFile, dstFile)) {
            logger.error("cannot restore. the original file is left as ${bakFile.path}")
        }
        return false
    }
}
