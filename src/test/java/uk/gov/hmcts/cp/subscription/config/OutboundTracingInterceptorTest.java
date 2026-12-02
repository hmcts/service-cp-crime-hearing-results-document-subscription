package uk.gov.hmcts.cp.subscription.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.mock.http.client.MockClientHttpRequest;
import uk.gov.hmcts.cp.filters.UUIDService;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.cp.filters.TracingFilter.CORRELATION_ID_KEY;

@ExtendWith(MockitoExtension.class)
class OutboundTracingInterceptorTest {

    private static final String MDC_CORRELATION_ID = "5f0c2a1e-7b3d-4c8e-9a61-2d4f8b0e3c17";
    private static final String GENERATED_CORRELATION_ID = "11111111-2222-3333-4444-555555555555";
    private static final URI BACKEND_URI = URI.create("http://backend.invalid/material/1");

    @Mock
    UUIDService uuidService;

    @InjectMocks
    OutboundTracingInterceptor interceptor;

    @Mock
    ClientHttpRequestExecution execution;

    @Mock
    ClientHttpResponse clientHttpResponse;

    private MockClientHttpRequest request;

    @BeforeEach
    void setUp() throws Exception {
        MDC.clear();
        request = new MockClientHttpRequest(HttpMethod.GET, BACKEND_URI);
        when(execution.execute(any(), any())).thenReturn(clientHttpResponse);
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void intercept_adds_X_Correlation_Id_from_MDC() throws Exception {
        MDC.put(CORRELATION_ID_KEY, MDC_CORRELATION_ID);

        interceptor.intercept(request, new byte[0], execution);

        assertThat(request.getHeaders().get(CORRELATION_ID_KEY)).containsExactly(MDC_CORRELATION_ID);
        verify(uuidService, never()).randomString();
    }

    @Test
    void intercept_generates_and_keeps_correlation_id_when_MDC_empty() throws Exception {
        when(uuidService.randomString()).thenReturn(GENERATED_CORRELATION_ID);

        interceptor.intercept(request, new byte[0], execution);

        assertThat(request.getHeaders().get(CORRELATION_ID_KEY)).containsExactly(GENERATED_CORRELATION_ID);
        assertThat(MDC.get(CORRELATION_ID_KEY)).isEqualTo(GENERATED_CORRELATION_ID);
    }

    @Test
    void intercept_generates_correlation_id_when_MDC_blank() throws Exception {
        MDC.put(CORRELATION_ID_KEY, " ");
        when(uuidService.randomString()).thenReturn(GENERATED_CORRELATION_ID);

        interceptor.intercept(request, new byte[0], execution);

        assertThat(request.getHeaders().get(CORRELATION_ID_KEY)).containsExactly(GENERATED_CORRELATION_ID);
        assertThat(MDC.get(CORRELATION_ID_KEY)).isEqualTo(GENERATED_CORRELATION_ID);
    }

    @Test
    void intercept_replaces_an_existing_header_rather_than_adding_a_second() throws Exception {
        MDC.put(CORRELATION_ID_KEY, MDC_CORRELATION_ID);
        request.getHeaders().add(CORRELATION_ID_KEY, "stale-value");

        interceptor.intercept(request, new byte[0], execution);

        assertThat(request.getHeaders().get(CORRELATION_ID_KEY)).containsExactly(MDC_CORRELATION_ID);
    }
}
