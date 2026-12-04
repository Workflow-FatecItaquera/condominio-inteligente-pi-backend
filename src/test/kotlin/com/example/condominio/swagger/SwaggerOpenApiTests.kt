package com.example.condominio.swagger

import org.junit.jupiter.api.MethodOrderer
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestMethodOrder
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.test.context.SpringBootTest
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
class SwaggerOpenApiTests {

    @field:Value("\${local.server.port}")
    private var porta: Int = 0

    private val http = HttpClient.newHttpClient()

    private data class Resposta(val status: Int, val corpo: String)

    private fun chamar(
        titulo: String,
        metodo: String,
        caminho: String,
        corpo: String? = null,
        token: String? = null
    ): Resposta {
        val builder = HttpRequest.newBuilder(URI("http://localhost:$porta$caminho"))
            .header("Content-Type", "application/json")
            .header("Accept", "application/json, text/html, text/plain")
        if (token != null) builder.header("Authorization", "Bearer $token")
        builder.method(metodo, if (corpo == null) HttpRequest.BodyPublishers.noBody() else HttpRequest.BodyPublishers.ofString(corpo))
        val resp = http.send(builder.build(), HttpResponse.BodyHandlers.ofString())
        RegistroDeChamadas.registrar(
            ChamadaRegistrada(titulo, metodo, caminho, corpo, token != null, resp.statusCode(), resp.body())
        )
        return Resposta(resp.statusCode(), resp.body())
    }

    /** Conta fictícia que cadastra o próprio condomínio e, com isso, é o síndico dele. */
    private fun tokenSindico(): String {
        chamar(
            "Conta do síndico", "POST", "/auth/signup",
            """{"nome":"Sindico Swagger","cpf":"23456789012","email":"$EMAIL","senha":"$SENHA"}"""
        )
        val r = chamar("Login do síndico", "POST", "/auth/signin", """{"email":"$EMAIL","senha":"$SENHA"}""")
        assertEquals(200, r.status, "signin do síndico deveria retornar 200: ${r.corpo}")
        val token = r.corpo.trim().trim('"')
        chamar(
            "Condomínio do síndico", "POST", "/api/condominios",
            """{"nome":"Residencial Swagger","rua":"Rua Um","numero":1,"bairro":"Centro","cidade":"Santos","cnpj":"98765432000188"}""",
            token
        )
        return token
    }

    private companion object {
        const val EMAIL = "sindico.swagger@example.test"
        const val SENHA = "senha-somente-para-testes"
    }

    private fun ultimoId(json: String): Long =
        Regex("\"id\"\\s*:\\s*(\\d+)").findAll(json).map { it.groupValues[1].toLong() }.max()

    @Test
    @Order(1)
    fun `contrato OpenAPI e publico e descreve todos os controllers`() {
        val r = chamar("Contrato OpenAPI em JSON (sem token)", "GET", "/v3/api-docs")
        assertEquals(200, r.status)
        assertTrue(r.corpo.contains("\"openapi\":\"3"), "deveria ser um documento OpenAPI 3")
        assertTrue(r.corpo.contains("API Condomínio Inteligente"), "título configurado em OpenApiConfiguration")

        val caminhos = listOf(
            "/auth/signin", "/auth/signup",
            "/api/usuarios", "/api/usuarios/{id}", "/api/usuarios/{id}/papeis", "/api/usuarios/busca/{nome}",
            "/api/condominios", "/api/condominios/{id}", "/api/condominios/busca/{nome}",
            "/api/apartamentos", "/api/apartamentos/{id}", "/api/apartamentos/busca/{bloco}",
            "/api/areascomuns", "/api/areascomuns/{id}", "/api/areascomuns/busca/{nome}",
            "/api/cobrancas", "/api/cobrancas/{id}", "/api/cobrancas/busca/{descricao}",
            "/api/pagamentos", "/api/pagamentos/{id}", "/api/pagamentos/busca/{formaPagamento}",
            "/api/despesas", "/api/despesas/{id}", "/api/despesas/busca/{categoria}",
            "/api/condominios/{cid}/visitantes", "/api/condominios/{cid}/visitantes/{id}",
            "/api/condominios/{cid}/visitas", "/api/condominios/{cid}/visitas/esperadas",
            "/api/reservas", "/api/reservas/{id}", "/api/reservas/busca/{motivo}",
            "/api/encomendas", "/api/encomendas/{id}", "/api/encomendas/busca/{codigo}",
            "/api/ocorrencias", "/api/ocorrencias/{id}", "/api/ocorrencias/busca/{categoria}",
            "/api/produtos-iot", "/api/condominios/{cid}/dispositivos", "/api/condominios/{cid}/dispositivos/integracao",
            "/api/condominios/{cid}/usuarios",
            "/api/condominios/{cid}/dispositivos/{id}", "/api/condominios/{cid}/dispositivos/{id}/status",
            "/api/condominios/{cid}/dispositivos/{id}/eventos",
            "/api/condominios/{cid}/dispositivos/{id}/ultimo-movimento",
            "/api/condominios/{cid}/dispositivos/{id}/comandos", "/api/condominios/{cid}/comandos/{comandoId}",
            "/api/condominios/{cid}/eventos-dispositivos",
            "/api/dispositivos/logs-movimento", "/api/dispositivos/{deviceId}"
        )
        assertTrue(!r.corpo.contains("/api/dispositivos/{deviceId}/abrir"), "a antiga rota de abertura foi removida")
        assertTrue(!r.corpo.contains("\"/admin/"), "não há rotas de administrador")
        val faltando = caminhos.filter { !r.corpo.contains("\"$it\"") }
        assertTrue(faltando.isEmpty(), "caminhos ausentes no OpenAPI: $faltando")
    }

    @Test
    @Order(2)
    fun `contrato declara o esquema de seguranca Bearer JWT e as tags`() {
        val r = chamar("Esquema de segurança e tags no OpenAPI", "GET", "/v3/api-docs")
        assertTrue(r.corpo.contains("\"bearerAuth\""), "securityScheme bearerAuth")
        assertTrue(r.corpo.contains("\"bearerFormat\":\"JWT\""), "bearerFormat JWT")
        listOf(
            "Autenticação", "Usuários", "Condomínios", "Apartamentos", "Áreas comuns", "Cobranças",
            "Pagamentos", "Despesas", "Visitantes", "Reservas", "Encomendas", "Ocorrências",
            "Dispositivos", "Eventos dos dispositivos", "Comandos dos dispositivos", "Produtos IoT", "Fotografias"
        ).forEach { tag -> assertTrue(r.corpo.contains("\"$tag\""), "tag ausente: $tag") }
    }

    @Test
    @Order(4)
    fun `contrato descreve as fotografias com envio multipart e token`() {
        val r = chamar("Fotografias no OpenAPI", "GET", "/v3/api-docs")
        val caminhos = listOf(
            "/api/condominios/{cid}/visitantes/{id}/foto", "/api/usuarios/me/foto", "/api/usuarios/{id}/foto",
            "/api/condominios/{cid}/foto", "/api/condominios/{cid}/areascomuns/{id}/foto"
        )
        val rotas = JsonMapper.builder().build().readTree(r.corpo).path("paths")
        for (caminho in caminhos) {
            val rota = rotas.path(caminho)
            assertTrue(!rota.isMissingNode, "caminho ausente no OpenAPI: $caminho")
            assertTrue("bearerAuth" in rota.path("get").path("security").toString(), "sem token declarado: $caminho")
            if (caminho != "/api/usuarios/{id}/foto")
                assertTrue("multipart/form-data" in rota.path("post").path("requestBody").toString(), "sem multipart: $caminho")
        }
    }

    @Test
    @Order(3)
    fun `Swagger UI esta acessivel sem autenticacao`() {
        val r = chamar("Swagger UI (index.html)", "GET", "/swagger-ui/index.html")
        assertEquals(200, r.status)
        assertTrue(r.corpo.contains("Swagger UI", ignoreCase = true))
    }

    @Test
    @Order(10)
    fun `signin com credenciais invalidas retorna 401`() {
        tokenSindico()
        val r = chamar("Login com senha errada", "POST", "/auth/signin", """{"email":"$EMAIL","senha":"senha-errada"}""")
        assertEquals(401, r.status)
        assertTrue(r.corpo.contains("A senha está incorreta."))
    }

    @Test
    @Order(11)
    fun `signin retorna token JWT`() {
        val token = tokenSindico()
        assertEquals(3, token.split(".").size, "JWT tem 3 partes separadas por ponto")
    }

    @Test
    @Order(12)
    fun `signup cadastra morador, rejeita duplicado e dados invalidos`() {
        val corpo = """
            {"nome":"Maria Souza","cpf":"12345678901","email":"maria.swagger@email.com","senha":"senha123","telefone":"11988887777"}
        """.trimIndent()
        assertEquals(201, chamar("Cadastro de morador (signup)", "POST", "/auth/signup", corpo).status)
        assertEquals(409, chamar("Cadastro duplicado (e-mail/CPF)", "POST", "/auth/signup", corpo).status)
        assertEquals(
            400,
            chamar(
                "Cadastro com CPF inválido", "POST", "/auth/signup",
                """{"nome":"Fulano","cpf":"123","email":"fulano@email.com","senha":"senha123"}"""
            ).status
        )
    }

    @Test
    @Order(20)
    fun `endpoint protegido sem token e negado`() {
        val r = chamar("GET /api/apartamentos sem token", "GET", "/api/apartamentos")
        assertTrue(r.status == 401 || r.status == 403, "esperado 401/403 sem token, veio ${r.status}")
    }

    @Test
    @Order(21)
    fun `todos os controllers respondem 200 na listagem para o sindico`() {
        val token = tokenSindico()
        listOf(
            "usuarios", "condominios", "apartamentos", "areascomuns", "cobrancas",
            "pagamentos", "despesas", "reservas", "encomendas", "ocorrencias"
        ).forEach { recurso ->
            val r = chamar("Listagem /api/$recurso (síndico)", "GET", "/api/$recurso", token = token)
            assertEquals(200, r.status, "GET /api/$recurso: ${r.corpo}")
        }
    }

    @Test
    @Order(22)
    fun `visitantes ficam nas rotas do proprio condominio`() {
        val token = tokenSindico()
        for (rota in listOf("/api/visitantes", "/api/condominios/999999/visitantes")) {
            assertEquals(403, chamar("Isolamento de visitantes", "GET", rota, token = token).status)
        }
    }

    @Test
    @Order(30)
    fun `CRUD de condominio e apartamento pelos controllers`() {
        val token = tokenSindico()

        // validação: corpo vazio -> 400 com mapa campo/mensagem (ApplicationExceptionHandler)
        assertEquals(400, chamar("Cadastro de condomínio inválido", "POST", "/api/condominios", "{}", token).status)

        val condominio = """
            {"nome":"Residencial Aurora","rua":"Rua das Flores","numero":120,"bairro":"Itaquera","cidade":"São Paulo","cnpj":"12345678000199","active":true}
        """.trimIndent()
        assertEquals(201, chamar("Cadastro de condomínio", "POST", "/api/condominios", condominio, token).status)

        val listaCond = chamar("Lista de condomínios", "GET", "/api/condominios", token = token)
        assertEquals(200, listaCond.status)
        val condominioId = ultimoId(listaCond.corpo)
        assertEquals(200, chamar("Condomínio por id", "GET", "/api/condominios/$condominioId", token = token).status)

        val apartamento = """{"condominioId":$condominioId,"bloco":"A","numero":101,"andar":"1","interfone":"101","active":true}"""
        assertEquals(201, chamar("Cadastro de apartamento", "POST", "/api/apartamentos", apartamento, token).status)

        val listaAp = chamar("Lista de apartamentos", "GET", "/api/apartamentos", token = token)
        assertEquals(200, listaAp.status)
        val apId = ultimoId(listaAp.corpo)
        assertEquals(200, chamar("Apartamentos do bloco A", "GET", "/api/apartamentos/busca/A", token = token).status)

        val apAtualizado = """{"condominioId":$condominioId,"bloco":"B","numero":202,"andar":"2","interfone":"202","active":true}"""
        assertEquals(200, chamar("Atualização do apartamento", "PUT", "/api/apartamentos/$apId", apAtualizado, token).status)

        assertEquals(200, chamar("Remoção do apartamento", "DELETE", "/api/apartamentos/$apId", token = token).status)
        assertEquals(404, chamar("Apartamento removido não existe mais", "GET", "/api/apartamentos/$apId", token = token).status)
    }

    @Test
    @Order(31)
    fun `conta comum nao cadastra condominio com CNPJ ja usado`() {
        val login = chamar(
            "Login do morador criado no signup", "POST", "/auth/signin",
            """{"email":"maria.swagger@email.com","senha":"senha123"}"""
        )
        assertEquals(200, login.status, login.corpo)
        val tokenMorador = login.corpo.trim().trim('"')

        val r = chamar(
            "MORADOR tenta cadastrar condomínio", "POST", "/api/condominios",
            """{"nome":"X","rua":"Rua","numero":1,"bairro":"B","cidade":"C","cnpj":"12345678000199"}""",
            tokenMorador
        )
        assertEquals(409, r.status)
    }
}
