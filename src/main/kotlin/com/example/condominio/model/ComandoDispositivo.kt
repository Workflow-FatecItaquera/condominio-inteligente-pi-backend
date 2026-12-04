package com.example.condominio.model

import jakarta.persistence.*
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.time.Instant

/** Registro de auditoria de cada pedido de abertura, inclusive os que não saíram do servidor. */
@Entity
@Table(name = "comandos_dispositivo", indexes = [
    Index(name = "idx_comando_dispositivo", columnList = "condominio_id, dispositivo_id")
])
data class ComandoDispositivo(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @ManyToOne(optional = false)
    @JoinColumn(name = "dispositivo_id", nullable = false, updatable = false)
    val dispositivo: Dispositivo,

    @ManyToOne(optional = false)
    @JoinColumn(name = "condominio_id", nullable = false, updatable = false)
    val condominio: Condominio,

    @ManyToOne(optional = false)
    @JoinColumn(name = "solicitado_por_vinculo_id", nullable = false, updatable = false)
    val solicitadoPor: VinculoCondominio,

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 20, nullable = false, updatable = false)
    val transporte: ModoTransporte,

    @Column(updatable = false)
    val visitaId: Long? = null,

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 20, nullable = false, updatable = false)
    val tipo: TipoComando = TipoComando.ABRIR,

    @Column(nullable = false, updatable = false)
    val solicitadoEm: Instant = Instant.now(),

    /** Um pedido que continue sem resultado depois deste instante é dado como expirado. */
    @Column(nullable = false, updatable = false)
    val expiraEm: Instant = solicitadoEm.plusSeconds(30),

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 20, nullable = false)
    var status: StatusComando = StatusComando.SOLICITADO,

    var enviadoEm: Instant? = null,

    @Column(length = 255)
    var motivoFalha: String? = null
)
