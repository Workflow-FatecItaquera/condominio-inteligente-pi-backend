package com.example.condominio

import com.example.condominio.model.*
import com.example.condominio.repository.ApartamentoRepository
import com.example.condominio.repository.AreaComumRepository
import com.example.condominio.repository.CondominioRepository
import com.example.condominio.repository.EncomendaRepository
import com.example.condominio.repository.OcorrenciaRepository
import com.example.condominio.repository.SolicitacaoIngressoRepository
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
        encomendas: EncomendaRepository,
        ocorrencias: OcorrenciaRepository,
        pedidos: SolicitacaoIngressoRepository,
        ambiente: org.springframework.core.env.Environment
    ) = ApplicationRunner {
        val senha = ambiente.getRequiredProperty("lumen.dev.senha")
        var sequencia = 1

        fun conta(nome: String, email: String): Long {
            usuarios.cadastrar(Usuario(nome = nome, cpf = "90000000" + "${sequencia++}".padStart(3, '0'), email = email, senha = senha))
            return contas.findByEmail(email)!!.id!!
        }

        fun unidade(c: Condominio, numero: Int) = apartamentos.save(
            Apartamento(condominio = c, bloco = "A", numero = numero, andar = "${numero / 100}", interfone = "$numero")
        )

        fun condominio(
            nome: String, cnpj: String, bairro: String, situacao: StatusVerificacao = StatusVerificacao.VERIFICADO
        ) = condominios.save(
            Condominio(nome = nome, rua = "Rua Exemplo", numero = 100, bairro = bairro, cidade = "São Paulo",
                cnpj = cnpj, statusVerificacao = situacao)
        )

        val aurora = condominio("Residencial Aurora", "00000000000101", "Centro")
        val jardim = condominio("Residencial Jardim", "00000000000102", "Vila Nova")
        val aurora101 = unidade(aurora, 101)
        val aurora102 = unidade(aurora, 102)
        unidade(aurora, 201)
        val jardim101 = unidade(jardim, 101)
        val jardim102 = unidade(jardim, 102)
        areas.save(AreaComum(condominio = aurora, nome = "Salão de festas", tipo = "Festa", capacidade = 40))
        areas.save(AreaComum(condominio = jardim, nome = "Churrasqueira", tipo = "Lazer", capacidade = 20))

        val sindico = conta("Ricardo Alves", "sindico@lumen.test")
        val sindicoJardim = conta("Paula Mendes", "sindico.jardim@lumen.test")
        val porteiro = conta("José Santos", "porteiro@lumen.test")
        val morador = conta("Ana Costa", "morador@lumen.test")
        val vizinho = conta("Bruno Rocha", "morador.jardim@lumen.test")
        val candidato = conta("Clara Nunes", "candidato@lumen.test")
        conta("Daniel Freitas", "novo@lumen.test")
        val fundador = conta("Elisa Martins", "fundador@lumen.test")

        vinculos.vincular(sindico, aurora.id!!, setOf(PapelCondominio.SINDICO))
        vinculos.vincular(sindicoJardim, jardim.id!!, setOf(PapelCondominio.SINDICO))
        vinculos.vincular(porteiro, aurora.id!!, setOf(PapelCondominio.PORTARIA))
        vinculos.associarApartamento(
            vinculos.vincular(morador, aurora.id!!, setOf(PapelCondominio.MORADOR)).id!!,
            aurora101.id!!, TipoOcupacao.PROPRIETARIO, true
        )
        vinculos.associarApartamento(
            vinculos.vincular(vizinho, jardim.id!!, setOf(PapelCondominio.MORADOR)).id!!,
            jardim101.id!!, TipoOcupacao.LOCATARIO, true
        )
        // O síndico do Aurora também mora no Jardim: mesma conta, papéis diferentes.
        vinculos.associarApartamento(
            vinculos.vincular(sindico, jardim.id!!, setOf(PapelCondominio.MORADOR)).id!!,
            jardim102.id!!, TipoOcupacao.PROPRIETARIO, true
        )

        // Pendências prontas para demonstrar a aprovação pelo síndico e a verificação pela plataforma.
        pedidos.save(
            SolicitacaoIngresso(usuario = contas.findById(candidato).orElseThrow(), condominio = aurora, apartamento = aurora102)
        )
        val emVerificacao = condominios.save(
            condominio("Residencial Horizonte", "00000000000103", "Mooca", StatusVerificacao.PENDENTE)
                .copy(criadoPor = contas.findById(fundador).orElseThrow())
        )
        vinculos.vincular(fundador, emVerificacao.id!!, setOf(PapelCondominio.SINDICO))

        encomendas.save(Encomenda(apartamento = aurora101, descricao = "Caixa pequena", codigo = "AUR-001", status = "Na portaria"))
        encomendas.save(Encomenda(apartamento = jardim101, descricao = "Envelope", codigo = "JAR-001", status = "Na portaria"))
        ocorrencias.save(Ocorrencia(condominio = aurora, descricao = "Lâmpada queimada no hall", categoria = "Manutenção", status = "Aberta"))
        ocorrencias.save(Ocorrencia(condominio = jardim, descricao = "Portão da garagem lento", categoria = "Manutenção", status = "Aberta"))

        println(
            """
            |
            |=== Lumen em modo de desenvolvimento (dados fictícios) ===
            |admin@condominio.com        administrador da plataforma
            |sindico@lumen.test          síndico no Aurora e morador no Jardim
            |sindico.jardim@lumen.test   síndica no Jardim
            |porteiro@lumen.test         portaria no Aurora
            |morador@lumen.test          moradora do Aurora, A 101
            |morador.jardim@lumen.test   morador do Jardim, A 101
            |candidato@lumen.test        pedido pendente para o Aurora
            |fundador@lumen.test         condomínio aguardando verificação
            |novo@lumen.test             conta sem vínculo
            |Senha desta execução para todas: $senha
            |
            """.trimMargin()
        )
    }
}
