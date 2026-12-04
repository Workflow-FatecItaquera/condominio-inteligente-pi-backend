package com.example.condominio.security

import com.example.condominio.service.UsuarioService
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.beans.factory.ObjectProvider
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.core.userdetails.UsernameNotFoundException
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource
import org.springframework.web.filter.OncePerRequestFilter

class JwtAuthenticationFilter(
    private val jwtUtils: JwtUtils,
    private val usuarioServiceProvider: ObjectProvider<UsuarioService>
) : OncePerRequestFilter() {

    /** Cadastro e login são públicos: um token antigo não pode interferir neles. */
    override fun shouldNotFilter(request: HttpServletRequest): Boolean =
        request.requestURI.removePrefix(request.contextPath).startsWith("/auth/")

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain
    ) {
        val token = extractToken(request)
        if (token != null && jwtUtils.validateToken(token)) {
            val username = jwtUtils.getUsernameFromToken(token)
            val usuarioService = usuarioServiceProvider.getIfAvailable()
            if (usuarioService != null) {
                val userDetails = try {
                    usuarioService.loadUserByUsername(username)
                } catch (_: UsernameNotFoundException) {
                    null // conta inexistente: a requisição segue sem autenticação
                }
                if (userDetails != null && userDetails.isEnabled) {
                    val auth = UsernamePasswordAuthenticationToken(
                        userDetails,
                        null,
                        userDetails.authorities
                    )

                    auth.details =
                        WebAuthenticationDetailsSource().buildDetails(request)

                    SecurityContextHolder.getContext().authentication = auth
                }
            }
        }
        filterChain.doFilter(request, response)
    }

    private fun extractToken(request: HttpServletRequest): String? {
        val header = request.getHeader("Authorization")
        if (header != null && header.startsWith("Bearer ")) {
            return header.substring(7)
        }
        return null
    }
}