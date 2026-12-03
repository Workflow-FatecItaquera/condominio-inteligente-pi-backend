package com.example.condominio.model

/** Papel da conta na plataforma. Não concede acesso local a nenhum condomínio. */
enum class PapelGlobal { USUARIO, ADMIN }

/** Papéis válidos somente dentro de um vínculo usuário–condomínio. */
enum class PapelCondominio { MORADOR, PORTARIA, SINDICO }

enum class StatusVinculo { ATIVO, SUSPENSO, ENCERRADO }

enum class TipoOcupacao { PROPRIETARIO, LOCATARIO, DEPENDENTE }

enum class StatusVerificacao { PENDENTE, VERIFICADO, REJEITADO, SUSPENSO }

enum class StatusSolicitacao { PENDENTE, APROVADA, RECUSADA, CANCELADA }
