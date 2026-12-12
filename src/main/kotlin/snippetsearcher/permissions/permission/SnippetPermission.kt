package snippetsearcher.permissions.permission

import jakarta.persistence.Column
import jakarta.persistence.EmbeddedId
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table

@Entity
@Table(name = "snippet_permission")
class SnippetPermission(
    @EmbeddedId
    val id: SnippetPermissionId,
    // STRING: con ORDINAL, reordenar el enum cambiaría lo que ya está guardado
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var role: Role,
)
