package uk.gov.hmcts.cp.subscription.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.cp.filters.UUIDService;

import java.io.IOException;

import static uk.gov.hmcts.cp.filters.TracingFilter.CORRELATION_ID_KEY;

@Component
@Slf4j
@RequiredArgsConstructor
public class OutboundTracingInterceptor implements ClientHttpRequestInterceptor {

    private final UUIDService uuidService;

    @Override
    public ClientHttpResponse intercept(final HttpRequest request,
                                        final byte[] body,
                                        final ClientHttpRequestExecution execution) throws IOException {
        String correlationId = MDC.get(CORRELATION_ID_KEY);
        if (correlationId == null || correlationId.isBlank()) {
            correlationId = uuidService.randomString();
            MDC.put(CORRELATION_ID_KEY, correlationId);
            log.info("No correlationId in MDC for request:{}. Generated correlationId:{}", request.getURI(), correlationId);
        }
        request.getHeaders().set(CORRELATION_ID_KEY, correlationId);
        log.info("intercepted request:{} with correlationId:{}", request.getURI(), correlationId);
        return execution.execute(request, body);
    }
}