package com.example.condominio.config

import org.hibernate.dialect.MariaDBDialect
import org.hibernate.engine.jdbc.dialect.spi.DialectResolutionInfo

/**
 * Dialeto para um servidor MariaDB acessado pelo conector do MySQL (o único incluído no projeto).
 * O dialeto padrão do MariaDB grava com `INSERT ... RETURNING` por `executeQuery`, que esse conector
 * recusa; aqui a chave gerada volta pelo caminho comum do JDBC. O restante do SQL continua o do MariaDB.
 * Só é usado quando configurado em `hibernate.dialect`.
 */
class MariaDbComConectorMySql : MariaDBDialect {
    constructor() : super()
    constructor(info: DialectResolutionInfo) : super(info)

    override fun supportsInsertReturning() = false
}
