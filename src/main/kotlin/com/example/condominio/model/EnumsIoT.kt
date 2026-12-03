package com.example.condominio.model

/** Situação do equipamento perante a plataforma e o condomínio. */
enum class StatusAtivacao {
    /** Apenas visto no MQTT: ninguém autorizou, não pertence a condomínio. */
    PENDENTE,
    /** Registrado pela plataforma com código de ativação, aguardando o síndico. */
    DISPONIVEL,
    ATIVADO,
    /** Continua do condomínio, mas não recebe eventos nem comandos até ser reativado. */
    DESATIVADO
}

enum class TipoComando { ABRIR }

/** Não existe "confirmado": o firmware não publica retorno da abertura física. */
enum class StatusComando { SOLICITADO, ENVIADO, FALHOU, EXPIRADO }

/** Por onde um comando sai. SIMULADO não envia nada a equipamento algum. */
enum class ModoTransporte { DESATIVADO, SIMULADO, MQTT }
