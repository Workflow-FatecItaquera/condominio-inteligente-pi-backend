package com.example.condominio.model

import com.example.condominio.security.Papeis
import jakarta.persistence.*
import org.hibernate.annotations.ColumnDefault
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.time.Instant
import java.time.LocalDateTime

/** Conta pessoal da plataforma. Papéis em condomínios pertencem a [VinculoCondominio]. */
@Entity
@Table(name = "usuarios")
data class Usuario(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @Column(nullable = false, length = 100)
    val nome: String = "",

    @Column(nullable = false, unique = true, length = 11)
    val cpf: String = "",

    @Column(nullable = false, unique = true, length = 200)
    val email: String = "",

    @Column(nullable = false, length = 255)
    val senha: String = "",

    @Column(length = 20)
    val telefone: String? = null,

    /** LEGADO: mantido para não perder dados. Só o valor ADMIN ainda tem efeito. */
    @Column(nullable = false)
    val papeis: String = Papeis.MORADOR,

    @Column(length = 255)
    val foto: String? = null,

    @Column(nullable = false)
    val active: Boolean = true,

    @Column(nullable = false)
    val dataRegistro: LocalDateTime = LocalDateTime.now(),

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @ColumnDefault("'USUARIO'")
    @Column(nullable = false, length = 20)
    val papelGlobal: PapelGlobal = PapelGlobal.USUARIO,

    val emailVerificadoEm: Instant? = null,

    val ultimoAcessoEm: Instant? = null,

    val atualizadoEm: Instant? = null,

    /** Preferência de tela: exibir avisos na página inicial. */
    @ColumnDefault("true")
    @Column(nullable = false)
    val avisosAtivos: Boolean = true
) {
    /** Contas administradoras criadas antes de [papelGlobal] são reconhecidas pela coluna legada. */
    fun ehAdminPlataforma(): Boolean =
        papelGlobal == PapelGlobal.ADMIN || papeis.split(",").any { it.trim() == Papeis.ADMIN }
}
