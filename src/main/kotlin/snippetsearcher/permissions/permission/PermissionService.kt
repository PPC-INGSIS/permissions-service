package snippetsearcher.permissions.permission

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class PermissionService(
    private val repository: SnippetPermissionRepository,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Transactional
    fun register(
        callerId: String,
        snippetId: UUID,
        userId: String,
        role: String,
    ): RegisterAccessResult {
        val parsedRole = Role.of(role) ?: return RegisterAccessResult.InvalidRole(role)
        rejectionFor(callerId, snippetId, userId, parsedRole)?.let { return it }

        val id = SnippetPermissionId(snippetId, userId)

        if (repository.insertIfAbsent(snippetId, userId, parsedRole.name) == 0) {
            // Chocó: o ese usuario ya tenía acceso, o ganó otro dueño a la vez
            return if (repository.existsById(id)) {
                RegisterAccessResult.AlreadyRegistered
            } else {
                RegisterAccessResult.NotOwner
            }
        }

        log.info("Acceso {} registrado: snippet {}, usuario {}", parsedRole, snippetId, userId)
        return RegisterAccessResult.Registered(SnippetPermission(id, parsedRole))
    }

    @Transactional
    fun deleteAccessesOf(
        callerId: String,
        snippetId: UUID,
    ): DeleteAccessesResult {
        // Sin dueño no se rechaza: repetir el borrado tiene que dar el mismo resultado
        val dueno = ownerOf(snippetId)
        if (dueno != null && dueno != callerId) return DeleteAccessesResult.NotOwner

        val deleted = repository.deleteAllBySnippetId(snippetId)
        log.info("Borrados {} accesos del snippet {}", deleted, snippetId)
        return DeleteAccessesResult.Deleted(deleted)
    }

    @Transactional(readOnly = true)
    fun findRole(
        snippetId: UUID,
        userId: String,
    ): Role? = repository.findById(SnippetPermissionId(snippetId, userId)).orElse(null)?.role

    @Transactional(readOnly = true)
    fun accessesOf(
        userId: String,
        role: Role?,
    ): List<SnippetPermission> =
        if (role == null) {
            repository.findByIdUserId(userId)
        } else {
            repository.findByIdUserIdAndRole(userId, role)
        }

    // OWNER: solo para uno mismo, y si el snippet no tiene otro dueño. READ: solo lo da el dueño.
    private fun puedeRegistrar(
        callerId: String,
        snippetId: UUID,
        userId: String,
        role: Role,
    ): Boolean {
        val dueno = ownerOf(snippetId)
        return when (role) {
            Role.OWNER -> userId == callerId && (dueno == null || dueno == callerId)
            Role.READ -> dueno == callerId
        }
    }

    private fun ownerOf(snippetId: UUID): String? =
        repository.findByIdSnippetIdAndRole(snippetId, Role.OWNER)?.id?.userId

    private fun rejectionFor(
        callerId: String,
        snippetId: UUID,
        userId: String,
        role: Role,
    ): RegisterAccessResult? =
        when {
            userId.isBlank() -> RegisterAccessResult.BlankUserId
            userId.length > SnippetPermissionId.MAX_USER_ID_LENGTH -> RegisterAccessResult.UserIdTooLong
            !puedeRegistrar(callerId, snippetId, userId, role) -> RegisterAccessResult.NotOwner
            else -> null
        }
}
