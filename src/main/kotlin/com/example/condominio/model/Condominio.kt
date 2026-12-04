package com.example.condominio.model

import jakarta.persistence.*
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import org.hibernate.annotations.ColumnDefault
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes

@Entity
@Table(name = "condominios")
data class Condominio(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @Column(nullable = false, length = 100)
    val nome: String = "",

    @Column(nullable = false, length = 80)
    val rua: String = "",

    @Column(nullable = false)
    val numero: Int = 0,

    @Column(nullable = false, length = 80)
    val bairro: String = "",

    @Column(nullable = false, length = 80)
    val cidade: String = "",

    @Column(nullable = false, unique = true, length = 14)
    val cnpj: String = "",

    @Column(length = 255)
    val foto: String? = null,

    @Column(nullable = false)
    val active: Boolean = true,

    @Column(length = 8)
    val cep: String? = null,

    @Column(length = 2)
    val uf: String? = null,

    @Column(length = 80)
    val complemento: String? = null,

    @Column(length = 500)
    val descricao: String? = null,

    @Column(length = 20)
    val telefoneContato: String? = null,

    @Column(length = 200)
    val emailContato: String? = null,

    /** Quem cadastrou. Não concede papel: a administração vem dos vínculos ativos. */
    @ManyToOne
    @JoinColumn(name = "criado_por_id", updatable = false)
    val criadoPor: Usuario? = null,

    // O padrão da coluna vale para linhas anteriores à migração, todas cadastradas por um administrador.
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @ColumnDefault("'VERIFICADO'")
    @Column(nullable = false, length = 20)
    val statusVerificacao: StatusVerificacao = StatusVerificacao.PENDENTE,

    @ColumnDefault("true")
    @Column(nullable = false)
    val visivelNaBusca: Boolean = true,

    val dataCriacao: Instant? = Instant.now(),

    val atualizadoEm: Instant? = null,

    @ColumnDefault("'America/Sao_Paulo'")
    @Column(nullable = false, length = 50)
    val fusoHorario: String = "America/Sao_Paulo"
) {
    /** Condomínios rejeitados, suspensos ou arquivados não dão acesso aos membros. */
    fun habilitado(): Boolean =
        active && (statusVerificacao == StatusVerificacao.PENDENTE || statusVerificacao == StatusVerificacao.VERIFICADO)

    /** Data e hora no fuso do condomínio, como o portal as exibe. */
    fun horarioLocal(instante: Instant): String =
        instante.atZone(runCatching { ZoneId.of(fusoHorario) }.getOrDefault(ZoneId.of("America/Sao_Paulo")))
            .toLocalDateTime().truncatedTo(ChronoUnit.SECONDS).toString()
}
