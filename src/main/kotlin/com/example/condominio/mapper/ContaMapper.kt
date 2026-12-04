package com.example.condominio.mapper

import com.example.condominio.dto.CAMINHO_FOTO_DO_PERFIL
import com.example.condominio.dto.CondominioAcessivelDTOResponse
import com.example.condominio.dto.ContaDTOResponse
import com.example.condominio.dto.VinculoContaDTOResponse
import com.example.condominio.dto.caminhoFotoCondominio
import com.example.condominio.model.Apartamento
import com.example.condominio.model.Condominio
import com.example.condominio.model.ImagemArmazenada
import com.example.condominio.model.PapelCondominio
import com.example.condominio.model.Usuario
import com.example.condominio.model.VinculoCondominio
import org.springframework.stereotype.Component

@Component
class ContaMapper {

    fun toResponse(
        usuario: Usuario, fotografia: ImagemArmazenada?, condominios: List<CondominioAcessivelDTOResponse>,
        vinculos: List<VinculoContaDTOResponse>
    ) = ContaDTOResponse(
        temFoto = fotografia != null,
        fotoUrl = fotografia?.let { CAMINHO_FOTO_DO_PERFIL },
        fotoVersao = fotografia?.sha256,
        id = requireNotNull(usuario.id),
        nome = usuario.nome,
        email = usuario.email,
        telefone = usuario.telefone,
        foto = usuario.foto,
        avisosAtivos = usuario.avisosAtivos.toString(),
        condominioId = condominios.firstOrNull()?.id,
        condominios = condominios,
        vinculos = vinculos
    )

    fun toCondominioResponse(
        vinculo: VinculoCondominio, papeis: List<PapelCondominio>, fotoVersao: String?
    ) = CondominioAcessivelDTOResponse(
        id = vinculo.condominio.id,
        nome = vinculo.condominio.nome,
        papeis = papeis.map { it.name },
        statusVerificacao = vinculo.condominio.statusVerificacao.name,
        bairro = vinculo.condominio.bairro,
        cidade = vinculo.condominio.cidade,
        uf = vinculo.condominio.uf,
        fotoUrl = fotoVersao?.let { caminhoFotoCondominio(requireNotNull(vinculo.condominio.id)) },
        fotoVersao = fotoVersao
    )

    fun toVinculoResponse(
        vinculoId: Long?, condominio: Condominio, unidade: Apartamento?, papeis: List<PapelCondominio>, status: String
    ) = VinculoContaDTOResponse(
        vinculoId = vinculoId,
        condominioId = condominio.id,
        condominio = condominio.nome,
        apartamentoId = unidade?.id,
        unidade = unidade?.nomeDaUnidade() ?: descricaoSemUnidade(papeis),
        papeis = papeis.map { it.name },
        status = status
    )

    private fun descricaoSemUnidade(papeis: List<PapelCondominio>) = when {
        PapelCondominio.SINDICO in papeis -> "Síndico"
        PapelCondominio.PORTARIA in papeis -> "Portaria"
        else -> "Sem unidade"
    }
}
