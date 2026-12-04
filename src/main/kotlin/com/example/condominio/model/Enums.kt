package com.example.condominio.model

/** LEGADO: do antigo administrador da plataforma. ADMIN existe só para ler registros antigos e não concede nada. */
enum class PapelGlobal { USUARIO, ADMIN }

enum class PapelCondominio { MORADOR, PORTARIA, SINDICO }

enum class StatusVinculo { ATIVO, SUSPENSO, ENCERRADO }

enum class TipoOcupacao { PROPRIETARIO, LOCATARIO, DEPENDENTE }

enum class StatusVerificacao { PENDENTE, VERIFICADO, REJEITADO, SUSPENSO }

enum class StatusSolicitacao { PENDENTE, APROVADA, RECUSADA, CANCELADA }
