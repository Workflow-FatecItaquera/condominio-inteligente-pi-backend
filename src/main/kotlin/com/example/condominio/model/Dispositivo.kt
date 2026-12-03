package com.example.condominio.model

import jakarta.persistence.*
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.time.Instant

/** Equipamento físico (ou virtual, no Wokwi), identificado pelo deviceId que publica no MQTT. */
@Entity
@Table(name = "dispositivos")
class Dispositivo(
    @Column(length = 50, nullable = false, unique = true, updatable = false)
    val identificadorExterno: String,

    /** Nome de exibição: começa igual ao deviceId e pode ser editado. */
    @Column(length = 100, nullable = false)
    var nome: String = identificadorExterno,

    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 20, nullable = false)
    var statusAtivacao: StatusAtivacao = StatusAtivacao.PENDENTE
) {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) val id: Long? = null

    @Column(length = 60, unique = true) var numeroSerie: String? = null
    @ManyToOne @JoinColumn(name = "produto_id") var produto: ProdutoIoT? = null

    /** Definido somente pela ativação autorizada, nunca pelo que o equipamento envia. */
    @ManyToOne @JoinColumn(name = "condominio_id") var condominio: Condominio? = null
    @ManyToOne @JoinColumn(name = "area_comum_id") var areaComum: AreaComum? = null
    @Column(length = 150) var localizacao: String? = null

    /** Resumo BCrypt do código de ativação. O código nunca é gravado nem devolvido. */
    @Column(length = 100) var codigoAtivacaoHash: String? = null

    @Column(length = 30) var macAddress: String? = null
    @Column(length = 50) var ipAddress: String? = null
    var ultimoContatoEm: Instant? = null
    var ativadoEm: Instant? = null

    @Column(nullable = false, updatable = false) val registradoEm: Instant = Instant.now()
    @Column(nullable = false) var active: Boolean = true

    /** Duas ativações simultâneas do mesmo equipamento: a segunda recebe 409. */
    @Version var versao: Long = 0
}
