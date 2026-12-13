package dev.lilrajoo.routines.engine

enum class Kind { TRIGGER, CONDITION, ACTION }

enum class ParamType { PLACE, TIME, TEXT, CHOICE }

data class ParamSpec(
    val key: String,
    val label: String,
    val type: ParamType,
    val choices: List<String> = emptyList(),
)

data class BlockSpec(val id: String, val kind: Kind, val label: String, val params: List<ParamSpec>)

class BlockRegistry {
    private class Entry(val spec: BlockSpec, val factory: (Map<String, String>) -> Any)

    private val entries = LinkedHashMap<String, Entry>()

    fun register(spec: BlockSpec, factory: (Map<String, String>) -> Any) {
        require(spec.id !in entries) { "Block already registered: ${spec.id}" }
        entries[spec.id] = Entry(spec, factory)
    }

    fun specs(kind: Kind): List<BlockSpec> =
        entries.values.map { it.spec }.filter { it.kind == kind }

    fun spec(id: String): BlockSpec? = entries[id]?.spec

    fun create(id: String, config: Map<String, String>): Any {
        val entry = requireNotNull(entries[id]) { "Unknown block: $id" }
        return entry.factory(config)
    }
}
