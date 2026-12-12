package snippetsearcher.permissions.permission

// OWNER creó el snippet y puede todo; READ solo lo lee
enum class Role {
    OWNER,
    READ,
    ;

    companion object {
        fun of(value: String): Role? = entries.firstOrNull { it.name == value }
    }
}
