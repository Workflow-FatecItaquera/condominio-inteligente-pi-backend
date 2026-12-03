package com.example.condominio

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.beans.factory.annotation.Value
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.UUID
import com.example.condominio.repository.UsuarioRepository
import org.springframework.beans.factory.annotation.Autowired

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = [
    "spring.datasource.url=jdbc:h2:mem:integracao;MODE=MySQL",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.jpa.hibernate.ddl-auto=create-drop"
])
class IntegracaoFrontendTests {
    @Value("\${local.server.port}")
    private var porta: Int = 0
    private val http = HttpClient.newHttpClient()
    @Autowired private lateinit var usuarios: UsuarioRepository

    private fun requisicao(caminho: String) =
        HttpRequest.newBuilder(URI.create("http://localhost:$porta$caminho"))

    private fun enviar(builder: HttpRequest.Builder) =
        http.send(builder.build(), HttpResponse.BodyHandlers.ofString())

    @Test
    fun navegadorAlcancaAsRotasDaPlataformaSomenteDeOrigemLocal() {
        fun preflight(caminho: String, origem: String) = enviar(requisicao(caminho)
            .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
            .header("Origin", origem)
            .header("Access-Control-Request-Method", "GET")
            .header("Access-Control-Request-Headers", "authorization"))
        val local = "http://localhost:8081"
        for (caminho in listOf("/admin/dispositivos", "/admin/dispositivos/diagnostico")) {
            val aceito = preflight(caminho, local)
            assertEquals(200, aceito.statusCode())
            assertEquals(local, aceito.headers().firstValue("Access-Control-Allow-Origin").orElse(""))
            assertEquals(403, preflight(caminho, "https://outro.example").statusCode())
            // Liberar a origem não libera o acesso: sem sessão continua 401.
            assertEquals(401, enviar(requisicao(caminho).header("Origin", local)).statusCode())
        }
    }

    @Test
    fun cadastroLoginEConsultaAutenticadaPeloNavegador() {
        val origem = "http://localhost:8081"
        assertEquals(401, enviar(requisicao("/api/condominios")).statusCode())
        val preflight = enviar(requisicao("/api/condominios")
            .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
            .header("Origin", origem)
            .header("Access-Control-Request-Method", "GET")
            .header("Access-Control-Request-Headers", "authorization"))
        assertEquals(200, preflight.statusCode())
        assertEquals(origem, preflight.headers().firstValue("Access-Control-Allow-Origin").orElse(""))

        val senha = UUID.randomUUID().toString()
        val email = "morador@example.test"
        fun post(caminho: String, json: String) = enviar(requisicao(caminho)
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json)))
        assertEquals(201, post("/auth/register",
            """{"nome":"Morador Teste","cpf":"12345678901","email":"$email","senha":"$senha"}""").statusCode())
        val login = post("/auth/login", """{"email":"$email","senha":"$senha"}""")
        assertEquals(200, login.statusCode())
        val lista = enviar(requisicao("/api/condominios")
            .header("Origin", origem)
            .header("Authorization", "Bearer ${login.body()}"))
        assertEquals(200, lista.statusCode())
        assertTrue(lista.body().trimStart().startsWith("["))

        val tentativaMorador = enviar(requisicao("/api/condominios")
            .header("Origin", origem)
            .header("Authorization", "Bearer ${login.body()}")
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString("{}")))
        // O cadastro é aberto a qualquer conta; um corpo incompleto é apenas inválido.
        assertEquals(400, tentativaMorador.statusCode())

        val usuario = requireNotNull(usuarios.findByEmail(email))
        usuarios.save(usuario.copy(papeis = "ADMIN"))
        fun operacao(metodo: String, caminho: String, dados: String? = null) =
            enviar(requisicao(caminho).header("Authorization", "Bearer ${login.body()}")
                .header("Content-Type", "application/json")
                .method(metodo, dados?.let { HttpRequest.BodyPublishers.ofString(it) }
                    ?: HttpRequest.BodyPublishers.noBody()))
        val caminho = "/api/condominios"
        val novo = """{"nome":"Residencial Teste","rua":"Rua A","numero":1,"bairro":"Centro","cidade":"SP","cnpj":"12345678000190"}"""
        assertEquals(201, operacao("POST", caminho, novo).statusCode())
        val registros = operacao("GET", caminho).body()
        val id = requireNotNull(Regex(""""id"\s*:\s*(\d+)""").find(registros)).groupValues[1]
        assertEquals(200, operacao("PUT", "$caminho/$id", novo.replace("Rua A", "Rua B")).statusCode())
        assertTrue(operacao("GET", "$caminho/$id").body().contains("Rua B"))
        assertEquals(200, operacao("DELETE", "$caminho/$id").statusCode())
        assertEquals("[]", operacao("GET", caminho).body().trim())
    }
}
