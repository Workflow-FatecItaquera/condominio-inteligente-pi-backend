package com.example.condominio.model

import jakarta.persistence.*
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.time.Instant

@Entity
@Table(
    name = "vinculos_papel",
    uniqueConstraints = [UniqueConstraint(name = "uk_vinculo_papel", columnNames = ["vinculo_id", "papel"])]
)
data class VinculoPapel(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @ManyToOne(optional = false)
    @JoinColumn(name = "vinculo_id", nullable = false, updatable = false)
    val vinculo: VinculoCondominio = VinculoCondominio(),

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20, updatable = false)
    val papel: PapelCondominio = PapelCondominio.MORADOR,

    @Column(nullable = false)
    val concedidoEm: Instant = Instant.now(),

    @ManyToOne
    @JoinColumn(name = "concedido_por_vinculo_id")
    val concedidoPor: VinculoCondominio? = null
) {
    @PrePersist
    @PreUpdate
    fun validarIntegridade() {
        check(concedidoPor?.let { it.condominio.id == vinculo.condominio.id } ?: true) {
            "Quem concede o papel precisa pertencer ao mesmo condomínio"
        }
    }
}
