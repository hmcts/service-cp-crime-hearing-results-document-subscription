package uk.gov.hmcts.cp.subscription.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpResponse;
import uk.gov.hmcts.cp.filters.UUIDService;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.cp.filters.TracingFilter.CORRELATION_ID_KEY;

@ExtendWith(MockitoExtension.class)
class OutboundTracingInterceptorTest {

    private static final String TOO_SHORT_ID = "abc.123_XYZ-7.abc.123_XYZ-7.abc";
    private static final String GENERATED_ID = "99999999-8888-7777-6666-555555555555";

    @InjectMocks
    OutboundTracingInterceptor interceptor;

    @Mock
    HttpRequest request;

    @Mock
    ClientHttpRequestExecution execution;

    @Mock
    ClientHttpResponse clientHttpResponse;

    @Mock
    UUIDService uuidService;

    @BeforeEach
    void setUp() {
        MDC.clear();
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void intercept_adds_X_Correlation_Id_from_MDC() throws Exception {
        final String correlationId = UUID.randomUUID().toString();
        MDC.put(CORRELATION_ID_KEY, correlationId);

        assertThat(interceptAndReadHeader()).isEqualTo(correlationId);
    }

    @Test
    void intercept_generates_an_id_when_MDC_correlationId_absent() throws Exception {
        when(uuidService.randomString()).thenReturn(GENERATED_ID);

        assertThat(interceptAndReadHeader()).isEqualTo(GENERATED_ID);
    }

    @Test
    void intercept_generates_an_id_when_MDC_correlationId_breaks_the_rule() throws Exception {
        MDC.put(CORRELATION_ID_KEY, TOO_SHORT_ID);
        when(uuidService.randomString()).thenReturn(GENERATED_ID);

        assertThat(interceptAndReadHeader()).isEqualTo(GENERATED_ID);
    }

    @Test
    void intercept_never_sends_a_blank_correlation_id() throws Exception {
        MDC.put(CORRELATION_ID_KEY, " ".repeat(40));
        when(uuidService.randomString()).thenReturn(GENERATED_ID);

        assertThat(interceptAndReadHeader()).isNotBlank();
    }

    private String interceptAndReadHeader() throws Exception {
        final HttpHeaders headers = new HttpHeaders();
        when(request.getHeaders()).thenReturn(headers);
        when(execution.execute(request, new byte[0])).thenReturn(clientHttpResponse);

        interceptor.intercept(request, new byte[0], execution);

        return headers.getFirst(CORRELATION_ID_KEY);
    }
}
