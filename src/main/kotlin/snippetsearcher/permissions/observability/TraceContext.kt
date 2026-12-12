package snippetsearcher.permissions.observability

import com.newrelic.api.agent.NewRelic
import org.springframework.stereotype.Component

// Interfaz para poder reemplazarla en los tests: NewRelic.getAgent() es estático
interface TraceContext {
    fun traceId(): String?

    fun spanId(): String?
}

@Component
class NewRelicTraceContext : TraceContext {
    override fun traceId(): String? = NewRelic.getAgent().traceMetadata.traceId

    override fun spanId(): String? = NewRelic.getAgent().traceMetadata.spanId
}
