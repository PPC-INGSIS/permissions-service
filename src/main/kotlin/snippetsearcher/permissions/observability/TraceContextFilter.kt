package snippetsearcher.permissions.observability

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.MDC
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter

// Pone el trace id de New Relic en el MDC para que salga en cada log.
// Va primero para cubrir también lo que logueen los otros filtros.
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class TraceContextFilter(
    private val traceContext: TraceContext,
) : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        try {
            traceContext.traceId().putIfNotBlank(TRACE_ID)
            traceContext.spanId().putIfNotBlank(SPAN_ID)
            filterChain.doFilter(request, response)
        } finally {
            // Tomcat reutiliza los threads: sin esto, el próximo pedido heredaría el trace id
            MDC.remove(TRACE_ID)
            MDC.remove(SPAN_ID)
        }
    }

    private fun String?.putIfNotBlank(key: String) {
        if (!this.isNullOrBlank()) MDC.put(key, this)
    }

    companion object {
        // Los nombres que usa New Relic para enlazar un log con su traza
        const val TRACE_ID = "trace.id"
        const val SPAN_ID = "span.id"
    }
}
