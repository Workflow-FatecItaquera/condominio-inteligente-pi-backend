package com.example.condominio

import com.example.condominio.model.*
import com.example.condominio.repository.ApartamentoRepository
import com.example.condominio.repository.AreaComumRepository
import com.example.condominio.repository.CondominioRepository
import com.example.condominio.repository.UsuarioRepository
import com.example.condominio.service.UsuarioService
import com.example.condominio.service.VinculoService
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import java.util.UUID

/**
 * Backend de desenvolvimento: `gradlew bootTestRun`. Usa H2 em memória, MQTT desligado e dados
 * fictícios de dois condomínios. Nunca toca em banco real e tudo se perde ao encerrar.
 * Fica nas fontes de teste e não entra no pacote de produção.
 */
fun main(args: Array<String>) {
    val senha = System.getenv("LUMEN_DEV_SENHA")?.takeIf { it.length >= 8 }
        ?: "dev-" + UUID.randomUUID().toString().take(12)
    // Argumentos de linha de comando têm precedência sobre qualquer application.properties local.
    SpringApplicationBuilder(CondominioApplication::class.java, DadosDeDesenvolvimento::class.java)
        .properties("lumen.dev.senha=$senha")
        .run(
            *args,
            "--spring.datasource.url=jdbc:h2:mem:lumendev;MODE=MySQL;DB_CLOSE_DELAY=-1",
            "--spring.datasource.driver-class-name=org.h2.Driver",
            "--spring.datasource.username=sa",
            "--spring.datasource.password=",
            "--spring.jpa.hibernate.ddl-auto=create-drop",
            "--spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
            "--app.mqtt.enabled=false",
            "--app.admin.senha=$senha",
            "--server.address=127.0.0.1"
        )
}

@TestConfiguration(proxyBeanMethods = false)
class DadosDeDesenvolvimento {

    @Bean
    fun massaDeDesenvolvimento(
        usuarios: UsuarioService,
        contas: UsuarioRepository,
        vinculos: VinculoService,
        condominios: CondominioRepository,
        apartamentos: ApartamentoRepository,
        areas: AreaComumRepository,
        ambiente: org.springframework.core.env.Environment
    ) = ApplicationRunner {
        val senha = ambiente.getRequiredProperty("lumen.dev.senha")
        var sequencia = 1

        fun conta(nome: String, email: String): Long {
            usuarios.cadastrar(Usuario(nome = nome, cpf = "9000000000${sequencia++}", email = email, senha = senha))
            return contas.findByEmail(email)!!.id!!
        }

        fun condominio(nome: String, cnpj: String): Pair<Long, Long> {
            val c = condominios.save(
                Condominio(nome = nome, rua = "Rua Exemplo", numero = 100, bairro = "Centro", cidade = "São Paulo",
                    cnpj = cnpj, statusVerificacao = StatusVerificacao.VERIFICADO)
            )
            val unidade = apartamentos.save(Apartamento(condominio = c, bloco = "A", numero = 101, andar = "1", interfone = "101"))
            areas.save(AreaComum(condominio = c, nome = "Salão de festas", tipo = "Festa", capacidade = 40))
            return c.id!! to unidade.id!!
        }

        val (aurora, unidadeAurora) = condominio("Residencial Aurora", "00000000000101")
        val (jardim, unidadeJardim) = condominio("Residencial Jardim", "00000000000102")

        val sindico = conta("Síndico Aurora", "sindico@lumen.test")
        val porteiro = conta("Porteiro Aurora", "porteiro@lumen.test")
        val morador = conta("Moradora Aurora", "morador@lumen.test")
        val vizinho = conta("Morador Jardim", "morador.jardim@lumen.test")
        conta("Conta sem vínculo", "novo@lumen.test")

        vinculos.vincular(sindico, aurora, setOf(PapelCondominio.SINDICO))
        vinculos.vincular(porteiro, aurora, setOf(PapelCondominio.PORTARIA))
        vinculos.associarApartamento(
            vinculos.vincular(morador, aurora, setOf(PapelCondominio.MORADOR)).id!!,
            unidadeAurora, TipoOcupacao.PROPRIETARIO, true
        )
        vinculos.associarApartamento(
            vinculos.vincular(vizinho, jardim, setOf(PapelCondominio.MORADOR)).id!!,
            unidadeJardim, TipoOcupacao.LOCATARIO, true
        )
        // O síndico do Aurora também mora no Jardim: mesma conta, papéis diferentes.
        vinculos.vincular(sindico, jardim, setOf(PapelCondominio.MORADOR))

        println(
            """
            |
            |=== Lumen em modo de desenvolvimento (dados fictícios) ===
            |Contas: admin@condominio.com, sindico@lumen.test, porteiro@lumen.test,
            |        morador@lumen.test, morador.jardim@lumen.test, novo@lumen.test
            |Senha desta execução para todas: $senha
            |
            """.trimMargin()
        )
    }
}
