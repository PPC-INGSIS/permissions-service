package snippetsearcher.permissions

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtDecoder
import java.time.Instant

// Para los tests por HTTP real. El sub lo elige FakeJwtSubject y no el token:
// trae "|", que no es válido en un bearer token.
@TestConfiguration(proxyBeanMethods = false)
class FakeJwtConfiguration {
    @Bean
    fun fakeJwtSubject() = FakeJwtSubject()

    @Bean
    fun jwtDecoder(subject: FakeJwtSubject): JwtDecoder =
        JwtDecoder { token ->
            Jwt
                .withTokenValue(token)
                .header("alg", "none")
                .claim("sub", subject.value)
                .claim("scope", "read:snippets write:snippets")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(TOKEN_DURATION_SECONDS))
                .build()
        }

    companion object {
        const val TOKEN = "token-de-prueba"
        private const val TOKEN_DURATION_SECONDS = 3600L
    }
}

class FakeJwtSubject {
    @Volatile
    var value: String = "auth0|test"
}
