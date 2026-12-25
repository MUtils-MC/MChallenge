package de.miraculixx.mtimer.fabric

import de.miraculixx.mcommons.serializer.jsonPretty
import de.miraculixx.mtimer.data.*
import kotlinx.serialization.KSerializer
import net.fabricmc.loader.api.FabricLoader
import java.io.File
import java.util.*

/** Designs, rules, goals and settings, shared by all worlds in `config/MUtils/Timer`. Same files as the Paper plugin */
object TimerConfig {
    val folder: File = FabricLoader.getInstance().configDir.resolve("MUtils/Timer").toFile()
    private val designFolder = File(folder, "designs")
    private val presets = TimerPresets.entries.filter { it != TimerPresets.PRESET }.associate { it.uuid to it.design }

    var settings = Settings()
        private set
    var rules = Rules()
        private set
    var goals = Goals()
        private set
    private val own = LinkedHashMap<UUID, TimerDesign>()

    val designs: Map<UUID, TimerDesign> get() = presets + own

    fun design(id: UUID?) = id?.let { designs[it] }
    fun designOrDefault(id: UUID?) = design(id) ?: presets.getValue(TimerPresets.CLASSIC.uuid)
    fun isPreset(id: UUID) = id in presets

    fun load() {
        folder.mkdirs()
        settings = read("settings.json", Settings.serializer()) ?: Settings()
        rules = read("rules.json", Rules.serializer()) ?: Rules()
        goals = read("goals.json", Goals.serializer()) ?: Goals()
        own.clear()
        designFolder.listFiles { it.extension == "json" }?.sortedBy { it.name }?.forEach { file ->
            val id = runCatching { UUID.fromString(file.nameWithoutExtension) }.getOrNull() ?: return@forEach
            val design = runCatching { jsonPretty.decodeFromString(TimerDesign.serializer(), file.readText()) }.getOrNull()
            if (design?.running == null || design.idle == null) return@forEach logger.warn("Ignored broken timer design ${file.name}")
            if (id !in presets) own[id] = design
        }
    }

    fun save() {
        write("settings.json", Settings.serializer(), settings)
        write("rules.json", Rules.serializer(), rules)
        write("goals.json", Goals.serializer(), goals)
    }

    /** @return false for presets, they can not be changed */
    fun saveDesign(id: UUID, design: TimerDesign): Boolean {
        if (id in presets) return false
        own[id] = design
        designFolder.mkdirs()
        File(designFolder, "$id.json").writeText(jsonPretty.encodeToString(TimerDesign.serializer(), design))
        return true
    }

    /** Paper deleted the file from the wrong folder, so deleted designs came back after a restart */
    fun deleteDesign(id: UUID): Boolean {
        if (own.remove(id) == null) return false
        File(designFolder, "$id.json").delete()
        return true
    }

    inline fun changeRules(change: Rules.() -> Unit) {
        rules.change()
        save()
    }

    inline fun changeGoals(change: Goals.() -> Unit) {
        goals.change()
        save()
    }

    inline fun changeSettings(change: Settings.() -> Unit) {
        settings.change()
        save()
    }

    private fun <T> read(name: String, serializer: KSerializer<T>): T? {
        val file = File(folder, name)
        if (!file.exists()) return null
        return runCatching { jsonPretty.decodeFromString(serializer, file.readText()) }.onFailure { logger.warn("Ignored broken $name", it) }.getOrNull()
    }

    private fun <T> write(name: String, serializer: KSerializer<T>, value: T) {
        folder.mkdirs()
        File(folder, name).writeText(jsonPretty.encodeToString(serializer, value))
    }
}
