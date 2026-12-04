package com.example.condominio.model

enum class StatusAtivacao {
    PENDENTE,
    DISPONIVEL,
    ATIVADO,
    DESATIVADO
}

enum class TipoComando { ABRIR }

enum class StatusComando { SOLICITADO, ENVIADO, FALHOU, EXPIRADO }

enum class ModoTransporte { DESATIVADO, SIMULADO, MQTT }
