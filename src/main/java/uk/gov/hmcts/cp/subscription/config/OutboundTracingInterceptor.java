package uk.gov.hmcts.cp.subscription.config;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.cp.filters.CorrelationId;
import uk.gov.hmcts.cp.filters.UUIDService;

import java.io.IOException;

import static uk.gov.hmcts.cp.filters.TracingFilter.CORRELATION_ID_KEY;

@Component
@Slf4j
@AllArgsConstructor
public class OutboundTracingInterceptor implements ClientHttpRequestInterceptor {

    private final UUIDService uuidService;

    @Override
    public ClientHttpResponse intercept(final HttpRequest request,
                                        final byte[] body,
                                        final ClientHttpRequestExecution execution) throws IOException {
        final String correlationId = resolveCorrelationId();
        request.getHeaders().set(CORRELATION_ID_KEY, correlationId);
        log.info("intercepted request:{} with correlationId:{}", request.getURI(), correlationId);
        return execution.execute(request, body);
    }

    private String resolveCorrelationId() {
        String correlationId = MDC.get(CORRELATION_ID_KEY);
        if (!CorrelationId.isValid(correlationId)) {
            correlationId = uuidService.randomString();
            log.info("No usable correlation ID in MDC. Generated correlationId:{} for the outbound call.", correlationId);
        }
        return correlationId;
    }
}
