package com.example.condominio.model

import jakarta.persistence.*
import java.time.Instant

@Entity
@Table(name = "ativacoes_dispositivo")
data class AtivacaoDispositivo(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @ManyToOne(optional = false)
    @JoinColumn(name = "dispositivo_id", updatable = false)
    val dispositivo: Dispositivo,

    @ManyToOne(optional = false)
    @JoinColumn(name = "condominio_id", updatable = false)
    val condominio: Condominio,

    @ManyToOne(optional = false)
    @JoinColumn(name = "ativado_por_id", updatable = false)
    val ativadoPor: VinculoCondominio,

    @Column(nullable = false, updatable = false)
    val ativadoEm: Instant = Instant.now(),

    var desativadoEm: Instant? = null
)
