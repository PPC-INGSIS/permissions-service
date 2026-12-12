package snippetsearcher.permissions.security

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.security.config.Customizer.withDefaults
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.SecurityFilterChain

@Configuration
class SecurityConfiguration {
    @Bean
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        http
            .authorizeHttpRequests {
                it
                    // Va primero: el healthcheck pega sin token y Spring usa la primera regla que coincide
                    .requestMatchers("/actuator/health/**")
                    .permitAll()
                    .requestMatchers(HttpMethod.GET, "/**")
                    .hasAuthority("SCOPE_read:snippets")
                    .anyRequest()
                    .hasAuthority("SCOPE_write:snippets")
            }.oauth2ResourceServer { it.jwt(withDefaults()) }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            // Sin cookies no hay CSRF: el token va en el header Authorization
            .csrf { it.disable() }
        return http.build()
    }
}
