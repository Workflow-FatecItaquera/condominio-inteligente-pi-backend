package com.example.condominio

import com.example.condominio.model.*
import com.example.condominio.mqtt.BrokerMqttDeTeste
import com.example.condominio.repository.ApartamentoRepository
import com.example.condominio.repository.AreaComumRepository
import com.example.condominio.repository.AtivacaoDispositivoRepository
import com.example.condominio.repository.DispositivoRepository
import com.example.condominio.repository.CondominioRepository
import com.example.condominio.repository.EncomendaRepository
import com.example.condominio.repository.OcorrenciaRepository
import com.example.condominio.repository.SolicitacaoIngressoRepository
import com.example.condominio.repository.UsuarioRepository
import com.example.condominio.service.ProdutoIoTService
import com.example.condominio.service.UsuarioService
import com.example.condominio.service.VinculoService
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.security.crypto.password.PasswordEncoder
import java.time.Instant
import java.util.UUID

/**
 * Backend de desenvolvimento: `gradlew bootTestRun`. Dados fictícios de dois condomínios; por padrão
 * em H2 na memória, ou num banco de homologação (ver [BancoDeDesenvolvimento]).
 * Fica nas fontes de teste e não entra no pacote de produção.
 *
 * Conexões e a senha das contas fictícias (`lumen.dev.senha`) vêm do `application.properties` local;
 * ver [LeitorDeDesenvolvimento].
 *
 * MQTT, pela variável de ambiente `LUMEN_DEV_MQTT`:
 * - ausente: MQTT desligado; a abertura usa o transporte SIMULADO (nada sai do servidor);
 * - `local`: broker mínimo em 127.0.0.1 e equipamentos simulados dentro do próprio processo;
 * - `externo`: broker informado em `app.mqtt.*` ou nas variáveis LUMEN_MQTT_*
 *   (usado com o Wokwi e o ESP32 físico).
 */
fun main(args: Array<String>) {
    val leitor = LeitorDeDesenvolvimento.doArquivoLocal()
    val definida = leitor.ler("LUMEN_DEV_SENHA").orEmpty()
    require(definida.isEmpty() || definida.length >= 8) { "Use ao menos 8 caracteres em lumen.dev.senha." }
    val senha = definida.ifEmpty { "dev-" + UUID.randomUUID().toString().take(12) }
    val mqtt = ModoMqttDeDesenvolvimento.doAmbiente(leitor::ler)
    val banco = BancoDeDesenvolvimento.doAmbiente(leitor::ler)
    // Argumentos de linha de comando têm precedência sobre qualquer application.properties local.
    SpringApplicationBuilder(CondominioApplication::class.java, DadosDeDesenvolvimento::class.java)
        .run(
            *args,
            *banco.argumentos.toTypedArray(),
            *mqtt.argumentos.toTypedArray(),
            "--lumen.dev.senha=$senha",
            "--lumen.dev.senha-definida=${definida.isNotEmpty()}",
            // Chave só desta execução: a demonstração não usa a do arquivo local.
            "--app.jwt.secret=${UUID.randomUUID()}${UUID.randomUUID()}",
            "--app.admin.senha=$senha",
            "--server.address=127.0.0.1"
        )
    println(banco.descricao)
    println(mqtt.descricao)
    mqtt.broker?.let(::iniciarEquipamentosSimulados)
}

/** A senha escolhida por quem iniciou nunca aparece no console; só a sorteada, que ninguém teria como saber. */
private fun comoObterASenha(senha: String, definida: Boolean) =
    if (definida) "Senha de todas: a definida em lumen.dev.senha."
    else "Senha sorteada para todas (preencha lumen.dev.senha para não exibi-la): $senha"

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
        dispositivos: DispositivoRepository,
        ativacoes: AtivacaoDispositivoRepository,
        produtos: ProdutoIoTService,
        codificador: PasswordEncoder,
        ambiente: org.springframework.core.env.Environment
    ) = ApplicationRunner {
        val senha = ambiente.getRequiredProperty("lumen.dev.senha")
        var sequencia = 1

        // Num banco que permanece entre execuções a massa é criada uma única vez.
        if (contas.findByEmail("sindico@lumen.test") != null) {
            val wokwi = dispositivos.findByIdentificadorExterno(DEVICE_WOKWI)
            checkNotNull(wokwi) { "Massa fictícia incompleta neste banco; use um banco de homologação vazio" }
            println("\n=== Massa fictícia já existente; nada foi recriado ===")
            println("As contas mantêm a senha definida na primeira execução.")
            if (wokwi.statusAtivacao == StatusAtivacao.DISPONIVEL) {
                val codigo = UUID.randomUUID().toString().take(13)
                wokwi.codigoAtivacaoHash = codificador.encode(codigo)
                dispositivos.save(wokwi)
                println("$DEVICE_WOKWI no estoque; código de ativação desta execução: $codigo")
            }
            return@ApplicationRunner
        }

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

        val sindicoDoAurora = vinculos.vincular(sindico, aurora.id!!, setOf(PapelCondominio.SINDICO))
        vinculos.vincular(sindicoJardim, jardim.id!!, setOf(PapelCondominio.SINDICO))
        vinculos.vincular(porteiro, aurora.id!!, setOf(PapelCondominio.PORTARIA))
        val moradorDoAurora = vinculos.vincular(morador, aurora.id!!, setOf(PapelCondominio.MORADOR))
        vinculos.associarApartamento(moradorDoAurora.id!!, aurora101.id!!, TipoOcupacao.PROPRIETARIO, true)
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
        ocorrencias.save(
            Ocorrencia(condominio = aurora, descricao = "Barulho depois das 22h no bloco A", categoria = "Barulho",
                status = "Aberta", autor = moradorDoAurora)
        )
        ocorrencias.save(Ocorrencia(condominio = jardim, descricao = "Portão da garagem lento", categoria = "Manutenção", status = "Aberta"))

        // O equipamento do grupo já vem ativado no Aurora; o do Wokwi fica no estoque para o síndico ativar.
        val lumenAccess = produtos.lumenAccess()
        val fisico = dispositivos.save(Dispositivo(DEVICE_FISICO, statusAtivacao = StatusAtivacao.ATIVADO).apply {
            numeroSerie = "DEMO-0001"
            produto = lumenAccess
            condominio = aurora
            localizacao = "Entrada principal"
            ativadoEm = Instant.now()
        })
        ativacoes.save(AtivacaoDispositivo(fisico, aurora, sindicoDoAurora))
        val codigoWokwi = UUID.randomUUID().toString().take(13)
        dispositivos.save(Dispositivo(DEVICE_WOKWI, statusAtivacao = StatusAtivacao.DISPONIVEL).apply {
            numeroSerie = "DEMO-0002"
            produto = lumenAccess
            codigoAtivacaoHash = codificador.encode(codigoWokwi)
        })

        println(
            """
            |
            |=== Lume em modo de desenvolvimento (dados fictícios) ===
            |admin@condominio.com        administrador da plataforma
            |sindico@lumen.test          síndico no Aurora e morador no Jardim
            |sindico.jardim@lumen.test   síndica no Jardim
            |porteiro@lumen.test         portaria no Aurora
            |morador@lumen.test          moradora do Aurora, A 101
            |morador.jardim@lumen.test   morador do Jardim, A 101
            |candidato@lumen.test        pedido pendente para o Aurora
            |fundador@lumen.test         condomínio aguardando verificação
            |novo@lumen.test             conta sem vínculo
            |${comoObterASenha(senha, ambiente.getProperty("lumen.dev.senha-definida").toBoolean())}
            |
            |Equipamentos: $DEVICE_FISICO ativado no Aurora
            |              $DEVICE_WOKWI no estoque; código de ativação desta execução: $codigoWokwi
            |
            """.trimMargin()
        )
    }
}
