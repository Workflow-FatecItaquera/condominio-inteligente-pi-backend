package com.example.condominio.model

import jakarta.persistence.*
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.time.Instant

@Entity
@Table(
    name = "solicitacoes_ingresso",
    uniqueConstraints = [UniqueConstraint(
        name = "uk_solicitacao_aberta", columnNames = ["usuario_id", "condominio_id", "papel", "alvo", "aberta"]
    )],
    indexes = [Index(name = "ix_solicitacao_condominio", columnList = "condominio_id")]
)
data class SolicitacaoIngresso(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @ManyToOne(optional = false)
    @JoinColumn(name = "usuario_id", nullable = false, updatable = false)
    val usuario: Usuario = Usuario(),

    @ManyToOne(optional = false)
    @JoinColumn(name = "condominio_id", nullable = false, updatable = false)
    val condominio: Condominio = Condominio(),

    @ManyToOne
    @JoinColumn(name = "apartamento_id", updatable = false)
    val apartamento: Apartamento? = null,

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20, updatable = false)
    val papel: PapelCondominio = PapelCondominio.MORADOR,

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    val status: StatusSolicitacao = StatusSolicitacao.PENDENTE,

    @Column(nullable = false)
    val criadaEm: Instant = Instant.now(),

    val decididaEm: Instant? = null,

    @ManyToOne
    @JoinColumn(name = "decidida_por_vinculo_id")
    val decididaPor: VinculoCondominio? = null,

    @Column(length = 255)
    val motivo: String? = null,

    @Version
    val versao: Long? = null
) {
    @Column(name = "alvo", nullable = false)
    var alvo: Long = 0
        protected set

    @Column(name = "aberta")
    var aberta: Boolean? = true
        protected set

    @PrePersist
    @PreUpdate
    fun sincronizar() {
        check(papel != PapelCondominio.SINDICO) { "A função de síndico não é obtida por solicitação" }
        check((papel == PapelCondominio.MORADOR) == (apartamento != null)) {
            "Somente a solicitação de morador indica uma unidade"
        }
        check(apartamento?.let { it.condominio.id == condominio.id } ?: true) {
            "A unidade precisa pertencer ao condomínio solicitado"
        }
        check(decididaPor?.let { it.condominio.id == condominio.id } ?: true) {
            "Quem decide precisa pertencer ao condomínio"
        }
        alvo = apartamento?.id ?: 0
        aberta = if (status == StatusSolicitacao.PENDENTE) true else null
    }
}
