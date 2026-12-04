package com.example.condominio.service

import com.example.condominio.dto.CampoMenuDTOResponse
import com.example.condominio.dto.ItemMenuDTOResponse
import com.example.condominio.model.PapelCondominio
import com.example.condominio.model.PapelCondominio.MORADOR
import com.example.condominio.model.PapelCondominio.PORTARIA
import com.example.condominio.model.PapelCondominio.SINDICO
import com.example.condominio.model.TipoOcupacao
import com.example.condominio.model.VisibilidadeOcorrencia
import org.springframework.stereotype.Service

/** Menu do portal. É só apresentação: cada operação é autorizada de novo no serviço correspondente. */
@Service
class MenuService(private val autorizacao: AutorizacaoCondominioService) {

    private val campoCondominio = CampoMenuDTOResponse("condominioId", tipo = "Long", referencia = "condominios")

    private val camposDoCondominio = listOf(
        CampoMenuDTOResponse("nome"), CampoMenuDTOResponse("cnpj"), CampoMenuDTOResponse("rua"),
        CampoMenuDTOResponse("numero", tipo = "Int"), CampoMenuDTOResponse("bairro"), CampoMenuDTOResponse("cidade"),
        CampoMenuDTOResponse("uf", false), CampoMenuDTOResponse("cep", false), CampoMenuDTOResponse("descricao", false)
    )

    private val camposDaUnidade = listOf(
        campoCondominio, CampoMenuDTOResponse("bloco"), CampoMenuDTOResponse("numero", tipo = "Int"),
        CampoMenuDTOResponse("andar"), CampoMenuDTOResponse("interfone", false)
    )

    private val camposDaOcupacao = listOf(
        CampoMenuDTOResponse("vinculoId", tipo = "Long", referencia = "membros"),
        CampoMenuDTOResponse("apartamentoId", tipo = "Long", referencia = "apartamentos"),
        CampoMenuDTOResponse("tipo", opcoes = TipoOcupacao.entries.map { it.name }),
        CampoMenuDTOResponse("responsavelFinanceiro", false, opcoes = listOf("true", "false"))
    )

    private val camposDaArea = listOf(
        campoCondominio, CampoMenuDTOResponse("nome"), CampoMenuDTOResponse("tipo"),
        CampoMenuDTOResponse("capacidade", tipo = "Int")
    )

    private val camposDaOcorrencia = listOf(
        campoCondominio, CampoMenuDTOResponse("categoria"), CampoMenuDTOResponse("descricao"),
        CampoMenuDTOResponse("visibilidade", false, opcoes = VisibilidadeOcorrencia.entries.map { it.name })
    )

    private val camposDaEncomenda = listOf(
        CampoMenuDTOResponse("apartamentoId", tipo = "Long", referencia = "apartamentos"),
        CampoMenuDTOResponse("codigo"), CampoMenuDTOResponse("descricao"),
        CampoMenuDTOResponse("recebidaEm", false, "LocalDateTime")
    )

    fun montar(condominioId: Long?, perfil: String?): List<ItemMenuDTOResponse> {
        val papeisDaConta = condominioId?.let(autorizacao::papeis).orEmpty()
        // O perfil escolhido na tela só pode reduzir o que a conta já tem.
        val escolhido = PapelCondominio.entries.find { it.name == perfil }?.takeIf { it in papeisDaConta }
        val papeis = if (escolhido != null) setOf(escolhido) else papeisDaConta

        fun eh(vararg aceitos: PapelCondominio) = aceitos.any { it in papeis }
        val participa = papeis.isNotEmpty()
        val sindico = eh(SINDICO)

        fun cadastro(id: String, titulo: String, icone: String, grava: Boolean) =
            ItemMenuDTOResponse(id, titulo, icone, criar = grava, editar = grava, excluir = grava)

        return listOfNotNull(
            // Qualquer conta pode cadastrar um condomínio e passa a ser o síndico dele.
            ItemMenuDTOResponse("condominios", "Condomínios", "building", true, camposDoCondominio, sindico, sindico),
            ItemMenuDTOResponse(
                "apartamentos", if (eh(PORTARIA, SINDICO)) "Unidades" else "Minha unidade", "home",
                sindico, camposDaUnidade, sindico, sindico
            ).takeIf { participa },
            // A conta é pessoal: o síndico cadastra pessoas, e cada uma altera ou desativa a própria.
            cadastro("usuarios", "Usuários", "person", true).takeIf { sindico },
            ItemMenuDTOResponse("membros", "Membros", "person").takeIf { eh(SINDICO, PORTARIA) },
            ItemMenuDTOResponse("ocupacoes", "Moradores por unidade", "home", true, camposDaOcupacao).takeIf { sindico },
            ItemMenuDTOResponse("vinculos", "Pedidos de acesso", "link", true),
            ItemMenuDTOResponse("areascomuns", "Áreas comuns", "sun", sindico, camposDaArea, sindico, sindico)
                .takeIf { participa },
            cadastro("reservas", "Reservas", "cal", true).takeIf { eh(MORADOR, SINDICO) },
            ItemMenuDTOResponse("ocorrencias", "Ocorrências", "flag", true, camposDaOcorrencia, true, true)
                .takeIf { participa },
            cadastro("visitantes", "Visitantes", "pass", true).takeIf { participa },
            ItemMenuDTOResponse(
                "visitas", if (eh(PORTARIA, SINDICO)) "Visitas e acessos" else "Minhas visitas", "clock", criar = true
            ).takeIf { participa },
            ItemMenuDTOResponse("encomendas", "Encomendas", "box", eh(PORTARIA), camposDaEncomenda, eh(PORTARIA), sindico)
                .takeIf { participa },
            cadastro("cobrancas", "Cobranças", "wallet", sindico).takeIf { eh(MORADOR, SINDICO) },
            cadastro("pagamentos", "Pagamentos registrados", "wallet", sindico).takeIf { eh(MORADOR, SINDICO) },
            cadastro("despesas", "Despesas", "chart", true).takeIf { sindico }
        )
    }
}
