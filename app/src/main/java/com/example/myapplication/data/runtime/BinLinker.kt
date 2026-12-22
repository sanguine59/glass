package com.example.myapplication.data.runtime

import org.json.JSONObject
import java.io.File
import java.nio.file.Files

class BinLinker {

    fun link(project: File, node: File): Int {
        val modules = File(project, "node_modules")
        if (!modules.isDirectory) return 0
        val bin = File(modules, ".bin").apply { mkdirs() }
        return declaredBins(modules)
            .mapValues { (name, declared) -> npmChoice(File(bin, name)) ?: declared }
            .count { (name, target) -> writeWrapper(File(bin, name), target, node) }
    }

    private fun declaredBins(modules: File): Map<String, File> = buildMap {
        packageDirs(modules).forEach { dir ->
            bins(dir).forEach { (name, rel) ->
                val target = File(dir, rel).normalize()
                if (VALID_NAME.matches(name) && target.isFile) putIfAbsent(name, target)
            }
        }
    }

    private fun packageDirs(modules: File): Sequence<File> =
        modules.listFiles().orEmpty().asSequence()
            .filter { it.isDirectory && !it.name.startsWith(".") }
            .flatMap { if (it.name.startsWith("@")) it.listFiles().orEmpty().asSequence() else sequenceOf(it) }
            .filter { File(it, "package.json").isFile }

    private fun bins(dir: File): Map<String, String> = runCatching {
        val pkg = JSONObject(File(dir, "package.json").readText())
        when (val bin = pkg.opt("bin")) {
            is String -> mapOf(pkg.optString("name", dir.name).substringAfterLast('/') to bin)
            is JSONObject -> bin.keys().asSequence().associateWith { bin.optString(it) }.filterValues { it.isNotEmpty() }
            else -> emptyMap()
        }
    }.getOrDefault(emptyMap())

    private fun npmChoice(entry: File): File? = runCatching {
        val path = entry.toPath()
        if (!Files.isSymbolicLink(path)) return null
        path.toRealPath().toFile().takeIf { it.isFile }
    }.getOrNull()

    private fun writeWrapper(entry: File, target: File, node: File): Boolean = runCatching {
        val script = target.absolutePath
        if (UNSAFE.containsMatchIn(script)) return false
        val command = when (kind(target)) {
            Kind.NODE -> "exec \"${node.absolutePath}\" \"$script\" \"$@\""
            Kind.SHELL -> "exec /system/bin/sh \"$script\" \"$@\""
            Kind.NATIVE -> {
                target.setExecutable(true, false)
                "exec \"$script\" \"$@\""
            }
        }
        Files.deleteIfExists(entry.toPath())
        entry.writeText("#!/system/bin/sh\n$command\n")
        entry.setExecutable(true, false)
    }.getOrDefault(false)

    private fun kind(file: File): Kind {
        val head = ByteArray(HEAD_BYTES)
        val read = file.inputStream().use { it.read(head) }.coerceAtLeast(0)
        if (read >= 4 && head[0] == 0x7F.toByte() && head[1] == 'E'.code.toByte() &&
            head[2] == 'L'.code.toByte() && head[3] == 'F'.code.toByte()
        ) return Kind.NATIVE
        val text = String(head, 0, read, Charsets.UTF_8)
        if (!text.startsWith("#!")) return Kind.NODE
        val shebang = text.lineSequence().first()
        return when {
            "node" in shebang -> Kind.NODE
            SHELL.containsMatchIn(shebang) -> Kind.SHELL
            else -> Kind.NATIVE
        }
    }

    private enum class Kind { NODE, SHELL, NATIVE }

    private companion object {
        const val HEAD_BYTES = 128
        val VALID_NAME = Regex("""(?!\.{1,2}$)[A-Za-z0-9@._+-]+""")
        val UNSAFE = Regex("""["$`\\]""")
        val SHELL = Regex("""\b(sh|bash|dash|zsh)\b""")
    }
}
