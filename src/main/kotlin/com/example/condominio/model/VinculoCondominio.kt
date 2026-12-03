package com.example.condominio.model

import jakarta.persistence.*
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.time.Instant

/** Participação de uma conta em um condomínio. Há no máximo um vínculo por par usuário–condomínio. */
@Entity
@Table(
    name = "vinculos_condominio",
    uniqueConstraints = [UniqueConstraint(name = "uk_vinculo_usuario_condominio", columnNames = ["usuario_id", "condominio_id"])],
    indexes = [Index(name = "ix_vinculo_condominio", columnList = "condominio_id")]
)
data class VinculoCondominio(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @ManyToOne(optional = false)
    @JoinColumn(name = "usuario_id", nullable = false, updatable = false)
    val usuario: Usuario = Usuario(),

    @ManyToOne(optional = false)
    @JoinColumn(name = "condominio_id", nullable = false, updatable = false)
    val condominio: Condominio = Condominio(),

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    val status: StatusVinculo = StatusVinculo.ATIVO,

    @Column(nullable = false)
    val dataIngresso: Instant = Instant.now(),

    @ManyToOne
    @JoinColumn(name = "aprovado_por_vinculo_id")
    val aprovadoPor: VinculoCondominio? = null,

    val encerradoEm: Instant? = null,

    @Column(length = 255)
    val motivoEncerramento: String? = null
) {
    @PrePersist
    @PreUpdate
    fun validarIntegridade() {
        check(aprovadoPor?.let { it.condominio.id == condominio.id } ?: true) {
            "O aprovador precisa pertencer ao mesmo condomínio"
        }
    }
}
