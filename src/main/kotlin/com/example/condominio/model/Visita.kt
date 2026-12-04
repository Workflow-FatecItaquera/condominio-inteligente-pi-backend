package com.example.condominio.model

import jakarta.persistence.*
import java.time.Instant

@Entity
@Table(name = "visitas", uniqueConstraints = [
    UniqueConstraint(name = "uk_visita_codigo", columnNames = ["condominio_id", "codigo"])
], indexes = [Index(name = "ix_visitas_agenda", columnList = "condominio_id,inicio_previsto,fim_previsto")])
data class Visita(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @ManyToOne(optional = false)
    @JoinColumn(name = "condominio_id", nullable = false, updatable = false)
    val condominio: Condominio,

    @ManyToOne(optional = false)
    @JoinColumn(name = "visitante_id", nullable = false, updatable = false)
    val visitante: Visitante,

    @ManyToOne(optional = false)
    @JoinColumn(name = "apartamento_id", nullable = false, updatable = false)
    val apartamento: Apartamento,

    @ManyToOne(optional = false)
    @JoinColumn(name = "autorizado_por_id", nullable = false, updatable = false)
    val autorizadoPor: VinculoCondominio,

    @Column(name = "inicio_previsto", nullable = false, updatable = false)
    val inicioPrevisto: Instant,

    @Column(name = "fim_previsto", nullable = false, updatable = false)
    val fimPrevisto: Instant,

    @Column(nullable = false, updatable = false, length = 32)
    val codigo: String,

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24, columnDefinition = "varchar(24)")
    private var estadoGravado: StatusVisita = StatusVisita.AUTORIZADA,

    var entradaEm: Instant? = null,

    var saidaEm: Instant? = null,

    @ManyToOne
    var entradaRegistradaPor: VinculoCondominio? = null,

    @ManyToOne
    var saidaRegistradaPor: VinculoCondominio? = null,

    var motivo: String? = null,

    @Column(nullable = false, updatable = false)
    val criadaEm: Instant = Instant.now()
) {
    /** Uma autorização vencida é lida como expirada sem precisar de rotina de atualização. */
    @get:Transient
    var status: StatusVisita
        get() = statusEm(Instant.now())
        set(value) { estadoGravado = value }

    fun statusEm(agora: Instant): StatusVisita =
        if (estadoGravado in StatusVisita.ANTES_DA_ENTRADA && agora >= fimPrevisto) StatusVisita.EXPIRADA else estadoGravado

    @PrePersist @PreUpdate
    private fun validarCondominio() {
        val cid = requireNotNull(condominio.id)
        require(visitante.condominio.id == cid && apartamento.condominio.id == cid && autorizadoPor.condominio.id == cid)
        entradaRegistradaPor?.let { require(it.condominio.id == cid) }
        saidaRegistradaPor?.let { require(it.condominio.id == cid) }
    }
}
