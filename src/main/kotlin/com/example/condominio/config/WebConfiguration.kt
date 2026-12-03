package com.example.condominio.config

import com.example.condominio.security.CondominioMembroInterceptor
import org.springframework.context.annotation.Configuration
import org.springframework.web.servlet.config.annotation.InterceptorRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

@Configuration
class WebConfiguration(
    private val membroDoCondominio: CondominioMembroInterceptor
) : WebMvcConfigurer {
    override fun addInterceptors(registry: InterceptorRegistry) {
        registry.addInterceptor(membroDoCondominio).addPathPatterns("/api/condominios/**")
    }
}
