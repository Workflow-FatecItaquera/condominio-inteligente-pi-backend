package com.example.condominio

import com.example.condominio.model.*
import com.example.condominio.repository.ApartamentoRepository
import com.example.condominio.repository.CondominioRepository
import com.example.condominio.repository.UsuarioRepository
import com.example.condominio.service.UsuarioService
import com.example.condominio.service.VinculoService
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import org.junit.jupiter.api.Assertions.assertEquals
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/** Chamadas HTTP e massa mínima compartilhadas pelos testes de integração. */
abstract class ApoioDeTeste {

    /** Única na JVM: métodos da mesma classe de teste compartilham o banco. */
    private companion object { val sequencia = AtomicInteger(100) }

    @Value("\${local.server.port}") protected var porta: Int = 0
    @Autowired protected lateinit var usuarioService: UsuarioService
    @Autowired protected lateinit var vinculoService: VinculoService
    @Autowired protected lateinit var usuarios: UsuarioRepository
    @Autowired protected lateinit var condominios: CondominioRepository
    @Autowired protected lateinit var apartamentos: ApartamentoRepository

    private val http = HttpClient.newHttpClient()
    private val conversor = ObjectMapper()
    protected val senha: String = UUID.randomUUID().toString()

    protected class Pessoa(val id: Long, val email: String, val token: String)

    protected class Resposta(val status: Int, val corpo: String, private val conversor: ObjectMapper) {
        val json: JsonNode get() = conversor.readTree(corpo)
    }

    protected fun chamar(
        metodo: String, caminho: String, quem: Pessoa? = null, corpo: String? = null,
        cabecalhos: Map<String, String> = emptyMap()
    ): Resposta {
        val pedido = HttpRequest.newBuilder(URI.create("http://localhost:$porta$caminho"))
            .header("Content-Type", "application/json")
            .method(metodo, corpo?.let { HttpRequest.BodyPublishers.ofString(it) } ?: HttpRequest.BodyPublishers.noBody())
        quem?.let { pedido.header("Authorization", "Bearer ${it.token}") }
        cabecalhos.forEach { (nome, valor) -> pedido.header(nome, valor) }
        val resposta: HttpResponse<String> = http.send(pedido.build(), HttpResponse.BodyHandlers.ofString())
        return Resposta(resposta.statusCode(), resposta.body(), conversor)
    }

    protected fun status(metodo: String, caminho: String, quem: Pessoa, corpo: String? = null) =
        chamar(metodo, caminho, quem, corpo).status

    protected fun ler(caminho: String, quem: Pessoa): JsonNode {
        val resposta = chamar("GET", caminho, quem)
        assertEquals(200, resposta.status, "GET $caminho: ${resposta.corpo}")
        return resposta.json
    }

    /** Ids de uma listagem do portal (`content`) ou de uma lista simples. */
    protected fun ids(caminho: String, quem: Pessoa): Set<Long> {
        val raiz = ler(caminho, quem)
        val itens = if (raiz.isArray) raiz else raiz.get("content")
        return itens.map { it.get("id").asLong() }.toSet()
    }

    protected fun criado(caminho: String, quem: Pessoa, corpo: String): Long {
        val resposta = chamar("POST", caminho, quem, corpo)
        assertEquals(201, resposta.status, "POST $caminho: ${resposta.corpo}")
        return resposta.json.get("id").asLong()
    }

    protected fun entrar(email: String, segredo: String = senha): Resposta =
        chamar("POST", "/auth/login", corpo = """{"email":"$email","senha":"$segredo"}""")

    protected fun pessoa(nome: String): Pessoa {
        val n = sequencia.incrementAndGet()
        val email = "$nome.$n@example.test"
        assert(usuarioService.cadastrar(Usuario(nome = "Pessoa $nome", cpf = "80000000$n", email = email, senha = senha)))
        return Pessoa(usuarios.findByEmail(email)!!.id!!, email, entrar(email).corpo)
    }

    protected fun administrador(): Pessoa {
        val pessoa = pessoa("admin")
        usuarios.save(usuarios.findById(pessoa.id).orElseThrow().copy(papelGlobal = PapelGlobal.ADMIN))
        return pessoa
    }

    protected fun condominio(nome: String, cnpj: String, situacao: StatusVerificacao = StatusVerificacao.VERIFICADO): Condominio =
        condominios.save(
            Condominio(nome = nome, rua = "Rua Um", numero = 10, bairro = "Centro", cidade = "São Paulo",
                cnpj = cnpj, statusVerificacao = situacao)
        )

    protected fun unidade(condominio: Condominio, numero: Int): Apartamento =
        apartamentos.save(Apartamento(condominio = condominio, bloco = "A", numero = numero, andar = "1", interfone = "$numero"))

    protected fun membro(nome: String, onde: Condominio, papel: PapelCondominio, unidade: Apartamento? = null): Pessoa {
        val pessoa = pessoa(nome)
        val vinculo = vinculoService.vincular(pessoa.id, onde.id!!, setOf(papel))
        unidade?.let { vinculoService.associarApartamento(vinculo.id!!, it.id!!, TipoOcupacao.PROPRIETARIO, true) }
        return pessoa
    }
}
