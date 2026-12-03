package com.example.condominio.model

import jakarta.persistence.*
import java.time.LocalDateTime

/** Quem, além do autor e da administração (síndico), enxerga a ocorrência. */
enum class VisibilidadeOcorrencia {
    /** Somente o autor e o síndico. */
    RESTRITA,

    /** Autor, síndico e a portaria do condomínio. */
    PORTARIA,

    /** Todos os membros ativos do condomínio. */
    CONDOMINIO
}

@Entity
@Table(name = "ocorrencias")
data class Ocorrencia(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @ManyToOne
    @JoinColumn(name = "condominio_id", nullable = false)
    val condominio: Condominio = Condominio(),

    @Column(length = 255, nullable = false)
    val descricao: String = "",

    @Column(length = 50, nullable = false)
    val categoria: String = "",

    @Column(length = 30, nullable = false)
    val status: String = "",

    @Column(nullable = false)
    val criadaEm: LocalDateTime = LocalDateTime.now(),

    @Column(nullable = false)
    val active: Boolean = true,

    /** Retorno da administração ao atender ou resolver. */
    @Column(length = 255)
    val resposta: String? = null,

    /** Vínculo que registrou a ocorrência. Vem da sessão, nunca do corpo; nulo em registros anteriores. */
    @ManyToOne
    @JoinColumn(name = "autor_vinculo_id", updatable = false)
    val autor: VinculoCondominio? = null,

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false, columnDefinition = "varchar(20) default 'RESTRITA'")
    val visibilidade: VisibilidadeOcorrencia = VisibilidadeOcorrencia.RESTRITA
)
