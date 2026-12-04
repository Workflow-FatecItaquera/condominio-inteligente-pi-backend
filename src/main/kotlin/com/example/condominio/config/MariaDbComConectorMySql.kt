package com.example.condominio.config

import org.hibernate.dialect.MariaDBDialect
import org.hibernate.engine.jdbc.dialect.spi.DialectResolutionInfo

class MariaDbComConectorMySql : MariaDBDialect {
    constructor() : super()
    constructor(info: DialectResolutionInfo) : super(info)

    override fun supportsInsertReturning() = false
}
