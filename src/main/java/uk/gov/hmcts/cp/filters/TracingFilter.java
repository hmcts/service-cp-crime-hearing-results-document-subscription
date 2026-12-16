package uk.gov.hmcts.cp.filters;

import jakarta.annotation.Nonnull;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.AllArgsConstructor;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@Slf4j
@AllArgsConstructor
public class TracingFilter extends OncePerRequestFilter {

    public static final String CORRELATION_ID_KEY = CorrelationId.HEADER;

    private UUIDService uuidService;

    @SneakyThrows
    @Override
    protected boolean shouldNotFilter(@Nonnull final HttpServletRequest request) {
        final String pathRoot = new URI(request.getRequestURI()).getPath();
        return "/".equals(pathRoot) || pathRoot.startsWith("/actuator");
    }

    @Override
    protected void doFilterInternal(@Nonnull final HttpServletRequest request,
                                    @Nonnull final HttpServletResponse response,
                                    @Nonnull final FilterChain filterChain) throws ServletException, IOException {
        try {
            final String correlationId = getCorrelationId(request);
            MDC.put(CORRELATION_ID_KEY, correlationId);
            response.setHeader(CORRELATION_ID_KEY, correlationId);
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(CORRELATION_ID_KEY);
        }
    }

    private String getCorrelationId(final HttpServletRequest request) {
        String correlationId = request.getHeader(CORRELATION_ID_KEY);
        if (!CorrelationId.isValid(correlationId)) {
            correlationId = request.getHeader(CorrelationId.COMMON_PLATFORM_HEADER);
        }
        if (!CorrelationId.isValid(correlationId)) {
            correlationId = uuidService.randomString();
            log.info("No usable correlation ID header. Generated correlationId:{}", correlationId);
        }
        return correlationId;
    }
}
