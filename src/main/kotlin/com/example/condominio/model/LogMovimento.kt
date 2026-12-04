package com.example.condominio.model

import jakarta.persistence.*
import java.time.LocalDateTime
import java.time.ZoneOffset

/** Evento publicado pelo equipamento (tabela `log_movimento`, evoluída para multi-tenant). */
@Entity
@Table(name = "log_movimento", indexes = [
    Index(name = "idx_log_movimento_dispositivo", columnList = "dispositivo_id, receivedAt"),
    Index(name = "idx_log_movimento_condominio", columnList = "condominio_id, receivedAt")
])
data class LogMovimento(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @Column(length = 50, nullable = false)
    val deviceId: String = "",

    @Column(length = 50, nullable = false)
    val eventType: String = "",

    @Column(length = 30, nullable = false)
    val sensor: String = "",

    @Column(length = 30, nullable = false)
    val macAddress: String = "",

    @Column(length = 50, nullable = false)
    val ipAddress: String = "",

    /** Hora local do equipamento (UTC−3). Nulo quando ele não tinha relógio: nunca é inventado. */
    @Column(nullable = true)
    val timestamp: LocalDateTime? = null,

    /** O equipamento acendeu o LED que representa a câmera. Não há fotografia. */
    @Column(nullable = false)
    val cameraTriggered: Boolean = false,

    /** Hora do servidor, no mesmo fuso do equipamento. */
    @Column(nullable = false)
    val receivedAt: LocalDateTime = LocalDateTime.now(),

    @Column(nullable = false)
    val active: Boolean = true,

    /** Nulo em linhas antigas e quando o teto de equipamentos desconhecidos foi atingido. */
    @ManyToOne @JoinColumn(name = "dispositivo_id")
    val dispositivo: Dispositivo? = null,

    /** Condomínio no momento do recebimento; só equipamentos ativados atribuem eventos. */
    @ManyToOne @JoinColumn(name = "condominio_id")
    val condominio: Condominio? = null
) {
    companion object {
        /** O firmware envia hora local sem fuso, em UTC−3. */
        val FUSO_DO_DISPOSITIVO: ZoneOffset = ZoneOffset.of("-03:00")
    }
}
