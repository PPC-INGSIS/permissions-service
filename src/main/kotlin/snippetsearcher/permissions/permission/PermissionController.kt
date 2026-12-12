package snippetsearcher.permissions.permission

import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/permissions")
class PermissionController(
    private val service: PermissionService,
) {
    @PostMapping
    fun register(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestBody request: RegisterAccessRequest,
    ): ResponseEntity<out Any> {
        val callerId = jwt.subject ?: return sinSub()

        return when (val result = service.register(callerId, request.snippetId, request.userId, request.role)) {
            is RegisterAccessResult.Registered ->
                ResponseEntity.status(HttpStatus.CREATED).body(result.permission.toResponse())

            is RegisterAccessResult.AlreadyRegistered ->
                error(HttpStatus.CONFLICT, "El usuario ya tiene un rol sobre ese snippet")

            is RegisterAccessResult.InvalidRole ->
                error(
                    HttpStatus.BAD_REQUEST,
                    "El rol '${result.role}' no existe. Los validos son: ${Role.entries.joinToString()}",
                )

            is RegisterAccessResult.BlankUserId ->
                error(HttpStatus.BAD_REQUEST, "Falta el userId")

            is RegisterAccessResult.UserIdTooLong ->
                error(
                    HttpStatus.BAD_REQUEST,
                    "El userId no puede superar los ${SnippetPermissionId.MAX_USER_ID_LENGTH} caracteres",
                )

            RegisterAccessResult.NotOwner -> noAutorizado()
        }
    }

    // Query param y no path: el sub de Auth0 puede traer "/" y Tomcat lo rechaza en el path
    @GetMapping("/{snippetId}")
    fun role(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable snippetId: UUID,
        @RequestParam userId: String,
    ): ResponseEntity<out Any> {
        val callerId = jwt.subject ?: return sinSub()
        if (userId != callerId) return noAutorizado()

        return service.findRole(snippetId, userId)?.let {
            ResponseEntity.ok(PermissionResponse(snippetId, userId, it))
        } ?: error(HttpStatus.NOT_FOUND, "El usuario no tiene acceso a ese snippet")
    }

    // Idempotente: responde 204 aunque no hubiera accesos
    @DeleteMapping("/{snippetId}")
    fun deleteAccesses(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable snippetId: UUID,
    ): ResponseEntity<out Any> {
        val callerId = jwt.subject ?: return sinSub()

        return when (service.deleteAccessesOf(callerId, snippetId)) {
            is DeleteAccessesResult.Deleted -> ResponseEntity.noContent().build()
            DeleteAccessesResult.NotOwner -> noAutorizado()
        }
    }

    @GetMapping
    fun list(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestParam userId: String,
        @RequestParam(required = false) role: String?,
    ): ResponseEntity<out Any> {
        val callerId = jwt.subject ?: return sinSub()
        if (userId != callerId) return noAutorizado()

        val filtro =
            if (role == null) {
                null
            } else {
                Role.of(role) ?: return error(
                    HttpStatus.BAD_REQUEST,
                    "El rol '$role' no existe. Los validos son: ${Role.entries.joinToString()}",
                )
            }

        return ResponseEntity.ok(service.accessesOf(userId, filtro).map { it.toResponse() })
    }

    // Mismo mensaje siempre: el motivo revelaría si el snippet existe
    private fun noAutorizado() = error(HttpStatus.FORBIDDEN, "No se puede operar sobre los accesos de ese snippet")

    private fun sinSub() = error(HttpStatus.UNAUTHORIZED, "El token no trae el sub del usuario")

    private fun error(
        status: HttpStatus,
        message: String,
    ): ResponseEntity<ErrorResponse> = ResponseEntity.status(status).body(ErrorResponse(message))
}

// role es texto y no enum: con el enum, Jackson rechazaría un rol inválido antes del controller
data class RegisterAccessRequest(
    val snippetId: UUID,
    val userId: String,
    val role: String,
)

data class PermissionResponse(
    val snippetId: UUID,
    val userId: String,
    val role: Role,
)

data class ErrorResponse(
    val message: String,
)

private fun SnippetPermission.toResponse() = PermissionResponse(id.snippetId, id.userId, role)
