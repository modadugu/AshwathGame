package com.skillquest.tools.validator

import com.skillquest.core.content.ContentPackValidator
import java.io.File
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    val rootDir = File(args.firstOrNull() ?: "content")
    val packsDir = File(rootDir, "packs")
    if (!packsDir.exists() || !packsDir.isDirectory) {
        System.err.println("ERROR: Content packs directory not found at ${packsDir.absolutePath}")
        exitProcess(1)
    }

    val packFiles = packsDir.walkTopDown().filter { it.isFile && it.name == "pack.json" }.toList()
    if (packFiles.isEmpty()) {
        System.err.println("ERROR: Zero pack.json files found under ${packsDir.absolutePath}")
        exitProcess(1)
    }

    val validator = ContentPackValidator()
    var hasFailure = false

    for (file in packFiles) {
        val report = validator.validateJson(file.readText(Charsets.UTF_8))
        if (report.isValid && report.pack != null) {
            val p = report.pack!!
            println("VALID: ${file.path} -> packKey=${p.packKey} v${p.version} (${p.worlds.size} worlds, ${p.skills.size} skills, ${p.games.size} games, ${p.missions.size} missions)")
        } else {
            hasFailure = true
            System.err.println("INVALID: ${file.path}")
            report.errors.forEach { err -> System.err.println("  - $err") }
        }
    }

    if (hasFailure) {
        exitProcess(1)
    }
}
