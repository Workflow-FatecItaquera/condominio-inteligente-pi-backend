package com.example.condominio.model

import jakarta.persistence.*
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.time.Instant

/** Quem é o dono de uma imagem. Novos valores permitem reaproveitar a tabela (usuário, condomínio, área comum). */
enum class TipoDonoImagem { VISITANTE, USUARIO, CONDOMINIO, AREA_COMUM }

/**
 * Imagem binária guardada no próprio MySQL (tabela `imagens_armazenadas`).
 * Fica fora da entidade do dono para que nenhuma consulta de listagem carregue os bytes.
 * Existe no máximo uma imagem por (tipo de dono, dono). O condomínio é nulo apenas quando o dono não
 * pertence a um condomínio (foto de perfil).
 */
@Entity
@Table(name = "imagens_armazenadas", uniqueConstraints = [
    UniqueConstraint(name = "uk_imagem_dono", columnNames = ["tipo_dono", "dono_id"])
])
class ImagemArmazenada(
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "condominio_id", updatable = false)
    val condominio: Condominio?,
    @Enumerated(EnumType.STRING)
    // Texto, e não ENUM do banco: um novo tipo de dono não exige ALTER.
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "tipo_dono", nullable = false, updatable = false, length = 24)
    val tipoDono: TipoDonoImagem,
    @Column(name = "dono_id", nullable = false, updatable = false) val donoId: Long,
    /** Sempre deduzido do conteúdo (`image/jpeg` ou `image/png`), nunca do que o cliente declarou. */
    @Column(name = "content_type", nullable = false, length = 32) var contentType: String,
    @Column(nullable = false) var tamanho: Int,
    @Column(nullable = false, length = 64) var sha256: String,
    @Lob @Column(nullable = false, columnDefinition = "mediumblob") var dados: ByteArray
) {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) val id: Long? = null
    @Column(name = "criada_em", nullable = false, updatable = false) val criadaEm: Instant = Instant.now()
    @Column(name = "atualizada_em", nullable = false) var atualizadaEm: Instant = criadaEm
}
