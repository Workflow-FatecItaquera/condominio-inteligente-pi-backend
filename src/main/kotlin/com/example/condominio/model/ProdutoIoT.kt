package com.example.condominio.model

import jakarta.persistence.*

/** Catálogo mínimo: o suficiente para dizer a que produto o equipamento corresponde. */
@Entity
@Table(name = "produtos_iot")
class ProdutoIoT(
    @Column(length = 40, nullable = false, unique = true, updatable = false) val codigo: String,
    @Column(length = 80, nullable = false) var nome: String,
    @Column(length = 255, nullable = false) var descricao: String,
    /** Não há venda: o único exemplar é o protótipo acadêmico. */
    @Column(nullable = false) var disponivelParaVenda: Boolean = false
) {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) val id: Long? = null
    @Column(nullable = false) var active: Boolean = true
}
