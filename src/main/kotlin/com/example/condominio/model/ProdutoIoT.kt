package com.example.condominio.model

import jakarta.persistence.*

@Entity
@Table(name = "produtos_iot")
data class ProdutoIoT(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @Column(length = 40, nullable = false, unique = true, updatable = false)
    val codigo: String = "",

    @Column(length = 80, nullable = false)
    var nome: String = "",

    @Column(length = 255, nullable = false)
    var descricao: String = "",

    @Column(nullable = false)
    var disponivelParaVenda: Boolean = false,

    @Column(nullable = false)
    var active: Boolean = true
)
