package com.example.condominio.config

import org.hibernate.dialect.MariaDBDialect
import org.hibernate.engine.jdbc.dialect.spi.DialectResolutionInfo

/**
 * Dialeto para MariaDB acessado pelo conector do MySQL: o dialeto padrão do MariaDB usa
 * `INSERT ... RETURNING`, que esse conector recusa. Só vale quando configurado em `hibernate.dialect`.
 */
class MariaDbComConectorMySql : MariaDBDialect {
    constructor() : super()
    constructor(info: DialectResolutionInfo) : super(info)

    override fun supportsInsertReturning() = false
}
