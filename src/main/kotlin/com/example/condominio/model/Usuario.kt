package com.example.condominio.model

import com.example.condominio.security.Papeis
import jakarta.persistence.*
import org.hibernate.annotations.ColumnDefault
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.time.Instant
import java.time.LocalDateTime

@Entity
@Table(name = "usuarios")
data class Usuario(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @Column(nullable = false, length = 100)
    val nome: String = "",

    /** Vazio nas contas criadas pelo cadastro público, que pede só nome, e-mail e senha. */
    @Column(unique = true, length = 11)
    val cpf: String? = null,

    @Column(nullable = false, unique = true, length = 200)
    val email: String = "",

    @Column(nullable = false, length = 255)
    val senha: String = "",

    @Column(length = 20)
    val telefone: String? = null,

    /** LEGADO: coluna obrigatória no banco existente. Não concede acesso; os papéis ficam nos vínculos. */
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

    @ColumnDefault("true")
    @Column(nullable = false)
    val avisosAtivos: Boolean = true
)
