package com.example.condominio

import com.example.condominio.model.Usuario
import com.example.condominio.repository.UsuarioRepository
import com.example.condominio.security.JwtUtils
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.doThrow
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.dao.DataAccessResourceFailureException
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = [
    "spring.datasource.url=jdbc:h2:mem:cadastro-login;MODE=MySQL;DB_CLOSE_DELAY=-1"
])
class CadastroELoginTests : ApoioDeTeste() {

    @MockitoSpyBean private lateinit var contas: UsuarioRepository
    @Autowired private lateinit var jwt: JwtUtils
    @Autowired private lateinit var codificador: PasswordEncoder

    private fun cadastro(nome: String, cpf: String, email: String, quem: Pessoa? = null) =
        chamar("POST", "/auth/register", quem, """{"nome":"$nome","cpf":"$cpf","email":"$email","senha":"$senha"}""")

    @Test
    fun cadastroGuardaEmailEmMinusculasEOLoginIgnoraCaixaEEspacos() {
        assertEquals(201, cadastro("Caixa Alta", "61000000001", "Caixa.Alta@Example.test").status)
        assertNotNull(usuarios.findByEmail("caixa.alta@example.test"))
        assertEquals(200, entrar("CAIXA.ALTA@EXAMPLE.TEST").status)
        assertEquals(200, entrar("  caixa.alta@example.test ").status)

        val mesmoEmail = cadastro("Outra Pessoa", "61000000002", "caixa.alta@EXAMPLE.test")
        assertEquals(409, mesmoEmail.status)
        assertEquals("O e-mail informado já está cadastrado.", mesmoEmail.json.get("mensagem").asText())
        val mesmoCpf = cadastro("Outra Pessoa", "61000000001", "outra@example.test")
        assertEquals(409, mesmoCpf.status)
        assertEquals("O CPF informado já está cadastrado.", mesmoCpf.json.get("mensagem").asText())
    }

    @Test
    fun contaPublicaNaoExigeCpf() {
        fun semCpf(email: String, extra: String = "") =
            chamar("POST", "/auth/register", corpo = """{"nome":"Sem Documento","email":"$email","senha":"$senha"$extra}""")
        assertEquals(201, semCpf("sem.cpf@example.test").status)
        // Mais de uma conta sem CPF, inclusive quando o formulário manda o campo em branco.
        assertEquals(201, semCpf("sem.cpf.dois@example.test", ""","cpf":""""").status)
        assertEquals(null, usuarios.findByEmail("sem.cpf.dois@example.test")!!.cpf)

        val login = entrar("sem.cpf@example.test")
        assertEquals(200, login.status)
        val conta = usuarios.findByEmail("sem.cpf@example.test")!!
        val pessoa = Pessoa(conta.id!!, conta.email, login.corpo)
        val propria = chamar("GET", "/api/usuarios/me", pessoa)
        assertEquals(200, propria.status, propria.corpo)
        // Quem cadastra o condomínio sem ter CPF também vira síndico e enxerga a própria conta.
        val condominio = chamar("POST", "/api/condominios", pessoa,
            """{"nome":"Sem Documento","cnpj":"61000000000104","rua":"Rua A","numero":1,"bairro":"Centro","cidade":"Santos"}""")
        assertEquals(201, condominio.status, condominio.corpo)
        // "Meus condomínios" mostra onde fica cada um; sem fotografia gravada, não há endereço de imagem.
        val acesso = chamar("GET", "/api/usuarios/me", pessoa).json.get("condominios").single()
        assertEquals("Centro", acesso.get("bairro").asText())
        assertEquals("Santos", acesso.get("cidade").asText())
        assertTrue(acesso.get("fotoUrl")?.isNull != false)
        val usuarioDoCadastro = chamar("GET", "/api/usuarios/${conta.id}", pessoa)
        assertEquals(200, usuarioDoCadastro.status, usuarioDoCadastro.corpo)
        assertEquals("", usuarioDoCadastro.json.get("cpf").asText())
        // O CPF continua opcional ao alterar a conta; quando informado, precisa ter 11 dígitos.
        val semDocumento = chamar("PUT", "/api/usuarios/${conta.id}", pessoa, """{"nome":"Sem Documento","cpf":""}""")
        assertEquals(200, semDocumento.status, semDocumento.corpo)
        assertEquals(null, usuarios.findByEmail(conta.email)!!.cpf)
        assertEquals(400, chamar("PUT", "/api/usuarios/${conta.id}", pessoa, """{"nome":"Sem Documento","cpf":"123"}""").status)
        // O síndico também cadastra pessoas sem CPF, e mais de uma.
        val pessoas = "/api/condominios/${chamar("GET", "/api/usuarios/me", pessoa).json.get("condominios").single().get("id").asLong()}/usuarios"
        for (numero in 1..2) {
            val nova = chamar("POST", pessoas, pessoa,
                """{"nome":"Porteiro Sem Documento","cpf":"","email":"porteiro.sem.cpf$numero@example.test","senha":"$senha","papel":"PORTARIA"}""")
            assertEquals(201, nova.status, nova.corpo)
        }
        val completo = chamar("PUT", "/api/usuarios/${conta.id}", pessoa, """{"nome":"Com Documento","cpf":"61000000009"}""")
        assertEquals(200, completo.status, completo.corpo)
        assertEquals("61000000009", usuarios.findByEmail("sem.cpf@example.test")!!.cpf)
    }

    @Test
    fun contaGravadaComMaiusculasContinuaEntrando() {
        usuarios.save(
            Usuario(nome = "Conta Antiga", cpf = "61000000003", email = "Conta.Antiga@example.test",
                senha = codificador.encode(senha)!!)
        )
        assertEquals(200, entrar("conta.antiga@example.test").status)
    }

    @Test
    fun loginExplicaOMotivoDaRecusa() {
        val ana = pessoa("ana")
        val desconhecida = entrar("ninguem@example.test")
        assertEquals(401, desconhecida.status)
        assertEquals("Não encontramos uma conta com este e-mail.", desconhecida.json.get("mensagem").asText())
        val errada = entrar(ana.email, "outra-senha")
        assertEquals(401, errada.status)
        assertEquals("A senha está incorreta.", errada.json.get("mensagem").asText())
        usuarios.save(usuarios.findById(ana.id).orElseThrow().copy(active = false))
        val inativa = entrar(ana.email)
        assertEquals(401, inativa.status)
        assertEquals("Esta conta está desativada.", inativa.json.get("mensagem").asText())
    }

    @Test
    fun falhaDoBancoNoLoginNaoViraCredencialInvalida() {
        doThrow(DataAccessResourceFailureException("indisponível")).`when`(contas).findByEmail("queda@example.test")
        val resposta = entrar("queda@example.test")
        assertEquals(503, resposta.status, resposta.corpo)
        assertEquals(
            "Não foi possível acessar o banco de dados. Tente novamente em instantes.",
            resposta.json.get("mensagem").asText()
        )
    }

    @Test
    fun tokenDeContaInexistenteNaoAtrapalhaOCadastro() {
        val token = jwt.generateToken("fantasma@example.test", mapOf("roles" to listOf("ROLE_MORADOR")))
        val fantasma = Pessoa(0, "fantasma@example.test", token)
        val resposta = cadastro("Pessoa Nova", "61000000004", "nova.conta@example.test", fantasma)
        assertEquals(201, resposta.status, resposta.corpo)
        assertEquals(401, chamar("GET", "/api/usuarios/me", fantasma).status)
    }

    @Test
    fun corpoIncompletoOuMalFormadoApontaOProblema() {
        val semSenha = chamar("POST", "/auth/login", corpo = """{"email":"a@example.test"}""")
        assertEquals(400, semSenha.status)
        assertEquals("Informe a senha.", semSenha.json.get("senha").asText())

        val nulo = chamar("POST", "/auth/login", corpo = """{"email":null,"senha":"x"}""")
        assertEquals(400, nulo.status)
        assertEquals("O campo email está vazio ou em formato inválido.", nulo.json.get("mensagem").asText())

        val quebrado = chamar("POST", "/auth/login", corpo = """{"email":""")
        assertEquals(400, quebrado.status)
        assertEquals("Não foi possível ler os dados enviados. Confira o formato.", quebrado.json.get("mensagem").asText())

        val invalido = chamar("POST", "/auth/register", corpo = """{"nome":"Al","cpf":"123","email":"x","senha":"1"}""")
        assertEquals(400, invalido.status)
        assertEquals("O nome precisa ter entre 3 e 100 caracteres.", invalido.json.get("nome").asText())
        assertEquals("O CPF precisa ter 11 dígitos.", invalido.json.get("cpf").asText())
        assertEquals("Informe um e-mail válido.", invalido.json.get("email").asText())
        assertEquals("A senha precisa ter entre 6 e 50 caracteres.", invalido.json.get("senha").asText())
    }

    @Test
    fun navegadorNosEnderecosLocaisEhAceito() {
        fun preflight(origem: String) = chamar(
            "OPTIONS", "/auth/register",
            cabecalhos = mapOf("Origin" to origem, "Access-Control-Request-Method" to "POST")
        ).status
        for (origem in listOf("http://localhost:8081", "http://127.0.0.1:8081", "http://[::1]:8081")) {
            assertEquals(200, preflight(origem), origem)
        }
        assertTrue(preflight("http://192.168.0.10:8081") == 403)
    }
}
