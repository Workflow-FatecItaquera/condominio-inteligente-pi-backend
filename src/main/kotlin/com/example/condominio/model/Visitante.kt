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

    // A coluna aceita NULL só para preservar linhas antigas.
    @ManyToOne
    @JoinColumn(name = "condominio_id", updatable = false, nullable = true)
    val condominio: Condominio,

    @ManyToOne
    @JoinColumn(name = "cadastrado_por_id", updatable = false)
    val cadastradoPor: VinculoCondominio? = null,

    @Column(length = 100, nullable = false)
    var nome: String = "",

    @Column(length = 20, nullable = false)
    var documento: String = "",

    @Column(length = 20)
    var telefone: String? = null,

    @Column(length = 100)
    var email: String? = null,

    @Column(length = 255)
    var foto: String? = null,

    @Column(nullable = false)
    var active: Boolean = true,

    @Column(nullable = false, updatable = false)
    val dataRegistro: LocalDateTime = LocalDateTime.now(),

    // Mantido por compatibilidade com o armazenamento antigo.
    @Column(nullable = false)
    val visitaAutorizada: Boolean = false,

    val ultimaVisita: LocalDateTime? = null
) {
    @PrePersist @PreUpdate
    private fun validarAutoria() {
        cadastradoPor?.let { require(it.condominio.id == condominio.id) { "Autor de outro condomínio" } }
    }
}
