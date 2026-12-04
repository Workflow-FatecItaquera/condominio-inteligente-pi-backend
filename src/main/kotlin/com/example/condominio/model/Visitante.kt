package com.example.condominio.model

import jakarta.persistence.*
import java.time.LocalDateTime

@Entity
@Table(name = "visitantes", uniqueConstraints = [
    UniqueConstraint(name = "uk_visitante_documento", columnNames = ["condominio_id", "documento"])
])
data class Visitante(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @ManyToOne
    @JoinColumn(name = "condominio_id", updatable = false, nullable = true)
    val condominio: Condominio,

    @ManyToOne
    @JoinColumn(name = "cadastrado_por_id", updatable = false)
    val cadastradoPor: VinculoCondominio? = null,

    @Column(length = 100, nullable = false)
    val nome: String = "",

    @Column(length = 20, nullable = false)
    val documento: String = "",

    @Column(length = 20)
    val telefone: String? = null,

    @Column(length = 100)
    val email: String? = null,

    @Column(length = 255)
    val foto: String? = null,

    @Column(nullable = false)
    val active: Boolean = true,

    @Column(nullable = false, updatable = false)
    val dataRegistro: LocalDateTime = LocalDateTime.now(),

    @Column(nullable = false)
    val visitaAutorizada: Boolean = false,

    val ultimaVisita: LocalDateTime? = null
) {
    @PrePersist @PreUpdate
    private fun validarAutoria() {
        cadastradoPor?.let { require(it.condominio.id == condominio.id) { "Autor de outro condomínio" } }
    }
}
