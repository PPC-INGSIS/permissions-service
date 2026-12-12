package snippetsearcher.permissions.permission

sealed interface RegisterAccessResult {
    data class Registered(
        val permission: SnippetPermission,
    ) : RegisterAccessResult

    data object AlreadyRegistered : RegisterAccessResult

    data class InvalidRole(
        val role: String,
    ) : RegisterAccessResult

    data object BlankUserId : RegisterAccessResult

    // Un solo caso a propósito: distinguirlos revelaría si el snippet existe
    data object NotOwner :
        RegisterAccessResult,
        NotAllowed

    /** Más largo que la columna: sin esto, la base lo rechaza y sale un 500. */
    data object UserIdTooLong : RegisterAccessResult
}

sealed interface DeleteAccessesResult {
    data class Deleted(
        val count: Int,
    ) : DeleteAccessesResult

    data object NotOwner :
        DeleteAccessesResult,
        NotAllowed
}

sealed interface NotAllowed
