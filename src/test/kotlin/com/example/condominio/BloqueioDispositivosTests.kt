package com.example.condominio

import com.example.condominio.repository.UsuarioRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.test.context.SpringBootTest
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.UUID

/** A abertura do portão fica indisponível para qualquer perfil até existir autorização condominial. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = [
    "spring.datasource.url=jdbc:h2:mem:dispositivos;MODE=MySQL;DB_CLOSE_DELAY=-1"
])
class BloqueioDispositivosTests {
    @Value("\${local.server.port}")
    private var porta: Int = 0
    private val http = HttpClient.newHttpClient()
    @Autowired private lateinit var usuarios: UsuarioRepository

    private fun chamar(metodo: String, caminho: String, corpo: String? = null, token: String? = null): HttpResponse<String> {
        val pedido = HttpRequest.newBuilder(URI.create("http://localhost:$porta$caminho"))
            .header("Content-Type", "application/json")
            .method(metodo, corpo?.let { HttpRequest.BodyPublishers.ofString(it) } ?: HttpRequest.BodyPublishers.noBody())
        token?.let { pedido.header("Authorization", "Bearer $it") }
        return http.send(pedido.build(), HttpResponse.BodyHandlers.ofString())
    }

    @Test
    fun aberturaBloqueadaParaTodosEEventosRestritosAoAdministrador() {
        val senha = UUID.randomUUID().toString()
        val email = "dispositivos@example.test"
        assertEquals(201, chamar("POST", "/auth/register",
            """{"nome":"Pessoa Teste","cpf":"98765432100","email":"$email","senha":"$senha"}""").statusCode())
        val token = chamar("POST", "/auth/login", """{"email":"$email","senha":"$senha"}""").body()
        val abrir = "/api/dispositivos/portao-teste/abrir"
        val eventos = "/api/dispositivos/logs-movimento"

        assertEquals(401, chamar("POST", abrir).statusCode())
        assertEquals(403, chamar("POST", abrir, token = token).statusCode())
        assertEquals(403, chamar("GET", eventos, token = token).statusCode())

        usuarios.save(requireNotNull(usuarios.findByEmail(email)).copy(papeis = "ADMIN"))
        assertEquals(403, chamar("POST", abrir, token = token).statusCode())
        assertEquals(200, chamar("GET", eventos, token = token).statusCode())
    }
}
