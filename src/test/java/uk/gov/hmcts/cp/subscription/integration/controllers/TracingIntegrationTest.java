package uk.gov.hmcts.cp.subscription.integration.controllers;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.github.tomakehurst.wiremock.WireMockServer;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.wiremock.spring.ConfigureWireMock;
import org.wiremock.spring.EnableWireMock;
import org.wiremock.spring.InjectWireMock;
import uk.gov.hmcts.cp.filters.UUIDService;
import uk.gov.hmcts.cp.subscription.clients.MaterialClient;
import uk.gov.hmcts.cp.subscription.entities.DocumentMappingEntity;
import uk.gov.hmcts.cp.subscription.integration.IntegrationTestBase;

import java.util.List;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.cp.filters.TracingFilter.CORRELATION_ID_KEY;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                "jwt.filter.enabled=false",
                "management.tracing.enabled=true",
                "spring.application.name=cp-crime-hearing-results-document-subscription"
        }
)
@AutoConfigureMockMvc
@EnableWireMock({@ConfigureWireMock(name = "material-client", baseUrlProperties = "material-client.url", port = 0, filesUnderClasspath = "wiremock/material-client")})
class TracingIntegrationTest extends IntegrationTestBase {

    private static final String TEST_CORRELATION_ID = "12345678-1234-1234-1234-123456789012";
    private static final String GENERATED_CORRELATION_ID = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee";
    private static final UUID SUBSCRIPTION_ID = UUID.fromString("3c9e7a52-5d1b-4f0e-8a2c-6b7d9e1f0a34");
    private static final UUID MATERIAL_ID = UUID.fromString("04325082-5203-4eaa-9f62-e153d6308631");
    private static final String MATERIAL_CONTENT_PATH =
            "/material-query-api/query/api/rest/material/material/" + MATERIAL_ID + "/content";
    private static final String BLOB_PATH = "/blob/signed-document.pdf";
    private static final String CALLBACK_URL = "https://callback.example.com";
    private static final String EVENT_TYPE = "PRISON_COURT_REGISTER_GENERATED";
    private static final String DOCUMENT_URI = "/client-subscriptions/{clientSubscriptionId}/documents/{documentId}";

    @MockitoBean
    private UUIDService uuidService;

    @InjectWireMock("material-client")
    private WireMockServer materialService;

    @Value("${spring.application.name}")
    private String springApplicationName;

    @Value("${material-client.cjscppuid}")
    private String materialCjscppuid;

    @Resource
    private MockMvc mockMvc;

    private final ListAppender<ILoggingEvent> materialClientLogs = new MdcCapturingListAppender();
    private final Logger materialClientLogger = (Logger) LoggerFactory.getLogger(MaterialClient.class);

    @BeforeEach
    void attachLogCapture() {
        materialClientLogs.start();
        materialClientLogger.addAppender(materialClientLogs);
    }

    @AfterEach
    void detachLogCapture() {
        materialClientLogger.detachAppender(materialClientLogs);
        materialClientLogs.stop();
    }

    @Test
    void root_should_return_ok() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk());
    }

    @Test
    void no_incoming_correlation_id_should_add_one() throws Exception {
        when(uuidService.randomString())
                .thenReturn(GENERATED_CORRELATION_ID)
                .thenThrow(new RuntimeException("Only get single correlationId"));

        MvcResult result = mockMvc.perform(get("/client-subscriptions/{id}", SUBSCRIPTION_ID)
                        .header("Authorization", AUTHORIZATION_HEADER_VALUE))
                .andReturn();

        assertThat(result.getResponse().getHeader(CORRELATION_ID_KEY)).isEqualTo(GENERATED_CORRELATION_ID);
    }

    @Test
    void blank_incoming_correlation_id_should_be_replaced_by_a_generated_one() throws Exception {
        when(uuidService.randomString())
                .thenReturn(GENERATED_CORRELATION_ID)
                .thenThrow(new RuntimeException("Only get single correlationId"));

        MvcResult result = mockMvc.perform(get("/client-subscriptions/{id}", SUBSCRIPTION_ID)
                        .header(CORRELATION_ID_KEY, " ")
                        .header("Authorization", AUTHORIZATION_HEADER_VALUE))
                .andReturn();

        assertThat(result.getResponse().getHeader(CORRELATION_ID_KEY)).isEqualTo(GENERATED_CORRELATION_ID);
    }

    @Test
    void incoming_correlation_id_should_be_used() throws Exception {
        MvcResult result = mockMvc.perform(get("/client-subscriptions/{id}", SUBSCRIPTION_ID)
                        .header(CORRELATION_ID_KEY, TEST_CORRELATION_ID)
                        .header("Authorization", AUTHORIZATION_HEADER_VALUE))
                .andReturn();

        String responseCorrelationId = result.getResponse().getHeader(CORRELATION_ID_KEY);
        assertThat(responseCorrelationId).isEqualTo(TEST_CORRELATION_ID);
        assertThat(springApplicationName).isEqualTo("cp-crime-hearing-results-document-subscription");
    }

    @Test
    void incoming_correlation_id_reaches_response_log_and_backend() throws Exception {
        final UUID subscriptionId = insertSubscription(CALLBACK_URL, List.of(EVENT_TYPE));
        final DocumentMappingEntity document = insertDocument(MATERIAL_ID, EVENT_TYPE);

        final MvcResult result = mockMvc.perform(get(DOCUMENT_URI, subscriptionId, document.getDocumentId())
                        .header(CORRELATION_ID_KEY, TEST_CORRELATION_ID)
                        .header("Authorization", AUTHORIZATION_HEADER_VALUE))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(result.getResponse().getHeader(CORRELATION_ID_KEY)).isEqualTo(TEST_CORRELATION_ID);
        assertThat(materialClientLogs.list).isNotEmpty();
        assertThat(materialClientLogs.list.getFirst().getMDCPropertyMap())
                .containsEntry(CORRELATION_ID_KEY, TEST_CORRELATION_ID);
        materialService.verify(getRequestedFor(urlPathEqualTo(MATERIAL_CONTENT_PATH))
                .withHeader(CORRELATION_ID_KEY, equalTo(TEST_CORRELATION_ID))
                .withHeader(MaterialClient.CJSCPPUID_HEADER, equalTo(materialCjscppuid)));
        materialService.verify(getRequestedFor(urlPathEqualTo(BLOB_PATH))
                .withHeader(CORRELATION_ID_KEY, equalTo(TEST_CORRELATION_ID)));
    }

    @Test
    void generated_correlation_id_reaches_response_log_and_backend() throws Exception {
        when(uuidService.randomString())
                .thenReturn(GENERATED_CORRELATION_ID)
                .thenThrow(new RuntimeException("Only get single correlationId"));

        final UUID subscriptionId = insertSubscription(CALLBACK_URL, List.of(EVENT_TYPE));
        final DocumentMappingEntity document = insertDocument(MATERIAL_ID, EVENT_TYPE);

        final MvcResult result = mockMvc.perform(get(DOCUMENT_URI, subscriptionId, document.getDocumentId())
                        .header("Authorization", AUTHORIZATION_HEADER_VALUE))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(result.getResponse().getHeader(CORRELATION_ID_KEY)).isEqualTo(GENERATED_CORRELATION_ID);
        assertThat(materialClientLogs.list).isNotEmpty();
        assertThat(materialClientLogs.list.getFirst().getMDCPropertyMap())
                .containsEntry(CORRELATION_ID_KEY, GENERATED_CORRELATION_ID);
        materialService.verify(getRequestedFor(urlPathEqualTo(MATERIAL_CONTENT_PATH))
                .withHeader(CORRELATION_ID_KEY, equalTo(GENERATED_CORRELATION_ID)));
        materialService.verify(getRequestedFor(urlPathEqualTo(BLOB_PATH))
                .withHeader(CORRELATION_ID_KEY, equalTo(GENERATED_CORRELATION_ID)));
    }

    private static final class MdcCapturingListAppender extends ListAppender<ILoggingEvent> {
        @Override
        protected void append(final ILoggingEvent event) {
            event.prepareForDeferredProcessing();
            super.append(event);
        }
    }
}
