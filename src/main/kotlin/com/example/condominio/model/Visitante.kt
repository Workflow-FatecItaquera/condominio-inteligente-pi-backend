package com.example.condominio.model

import jakarta.persistence.*
import java.time.LocalDateTime

@Entity
@Table(name = "visitantes", uniqueConstraints = [
    UniqueConstraint(name = "uk_visitante_documento", columnNames = ["condominio_id", "documento"])
])
class Visitante(
    // A coluna aceita NULL exclusivamente para preservar as linhas anteriores à V2.
    @ManyToOne @JoinColumn(name = "condominio_id", updatable = false, nullable = true)
    val condominio: Condominio,
    @ManyToOne @JoinColumn(name = "cadastrado_por_id", updatable = false)
    val cadastradoPor: VinculoCondominio?,
    @Column(length = 100, nullable = false) var nome: String,
    @Column(length = 20, nullable = false) var documento: String,
    @Column(length = 20) var telefone: String? = null,
    @Column(length = 100) var email: String? = null,
    @Column(length = 255) var foto: String? = null
) {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) val id: Long? = null
    @Column(nullable = false) var active: Boolean = true
    @Column(nullable = false, updatable = false) val dataRegistro: LocalDateTime = LocalDateTime.now()

    @PrePersist @PreUpdate
    private fun validarAutoria() {
        cadastradoPor?.let { require(it.condominio.id == condominio.id) { "Autor de outro condomínio" } }
    }

    // Compatibilidade de armazenamento com a V1.
    @Column(nullable = false) val visitaAutorizada: Boolean = false
    val ultimaVisita: LocalDateTime? = null
}
