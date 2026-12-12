package snippetsearcher.permissions.permission

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface SnippetPermissionRepository : JpaRepository<SnippetPermission, SnippetPermissionId> {
    // Devuelve 1 si insertó, 0 si chocó. Un solo statement: dos pedidos simultáneos no fallan.
    // ON CONFLICT sin columnas cubre la clave primaria y el índice de un solo dueño.
    @Modifying
    @Query(
        value = """
            INSERT INTO snippet_permission (snippet_id, user_id, role)
            VALUES (:snippetId, :userId, :role)
            ON CONFLICT DO NOTHING
        """,
        nativeQuery = true,
    )
    fun insertIfAbsent(
        @Param("snippetId") snippetId: UUID,
        @Param("userId") userId: String,
        @Param("role") role: String,
    ): Int

    // Un solo DELETE: el deleteBy derivado borra fila por fila
    @Modifying
    @Query("DELETE FROM SnippetPermission p WHERE p.id.snippetId = :snippetId")
    fun deleteAllBySnippetId(
        @Param("snippetId") snippetId: UUID,
    ): Int

    fun findByIdSnippetIdAndRole(
        snippetId: UUID,
        role: Role,
    ): SnippetPermission?

    fun findByIdUserId(userId: String): List<SnippetPermission>

    fun findByIdUserIdAndRole(
        userId: String,
        role: Role,
    ): List<SnippetPermission>
}
