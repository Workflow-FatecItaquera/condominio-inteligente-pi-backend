package com.example.condominio.model

import jakarta.persistence.*
import java.time.Instant

@Entity
@Table(
    name = "apartamentos",
    uniqueConstraints = [UniqueConstraint(name = "uk_apartamento_unidade", columnNames = ["condominio_id", "bloco", "numero"])]
)
data class Apartamento(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @ManyToOne
    @JoinColumn(name = "condominio_id", nullable = false)
    val condominio: Condominio = Condominio(),

    @Column(nullable = false, length = 10)
    val bloco: String = "",

    @Column(nullable = false)
    val numero: Int = 0,

    @Column(nullable = false, length = 10)
    val andar: String = "",

    @Column(nullable = false, length = 10)
    val interfone: String = "",

    @Column(nullable = false)
    val active: Boolean = true,

    val dataCriacao: Instant? = Instant.now(),

    val atualizadoEm: Instant? = null
) {
    fun nomeDaUnidade() = "Bloco $bloco · $numero"
}
