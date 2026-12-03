package com.example.condominio.model

import jakarta.persistence.*
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.time.Instant

/** Ocupação de uma unidade por um membro. O histórico é preservado: encerrar preenche [fimEm]. */
@Entity
@Table(
    name = "vinculos_apartamento",
    uniqueConstraints = [UniqueConstraint(name = "uk_ocupacao_vigente", columnNames = ["vinculo_id", "apartamento_id", "vigente"])],
    indexes = [Index(name = "ix_ocupacao_apartamento", columnList = "apartamento_id")]
)
data class VinculoApartamento(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @ManyToOne(optional = false)
    @JoinColumn(name = "vinculo_id", nullable = false, updatable = false)
    val vinculo: VinculoCondominio = VinculoCondominio(),

    @ManyToOne(optional = false)
    @JoinColumn(name = "apartamento_id", nullable = false, updatable = false)
    val apartamento: Apartamento = Apartamento(),

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    val tipo: TipoOcupacao = TipoOcupacao.PROPRIETARIO,

    @Column(nullable = false)
    val responsavelFinanceiro: Boolean = false,

    @Column(nullable = false)
    val inicioEm: Instant = Instant.now(),

    val fimEm: Instant? = null
) {
    // true enquanto vigente e NULL depois: NULLs não colidem na restrição única, permitindo histórico.
    @Column(name = "vigente")
    var vigente: Boolean? = true
        protected set

    @PrePersist
    @PreUpdate
    fun sincronizar() {
        check(apartamento.condominio.id == vinculo.condominio.id) {
            "A unidade precisa pertencer ao condomínio do vínculo"
        }
        vigente = if (fimEm == null) true else null
    }
}
