package uk.gov.hmcts.cp.subscription.integration.e2e;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.test.context.ContextConfiguration;
import org.wiremock.spring.ConfigureWireMock;
import org.wiremock.spring.EnableWireMock;
import org.slf4j.LoggerFactory;
import uk.gov.hmcts.cp.filters.ClientIdResolutionFilter;
import uk.gov.hmcts.cp.subscription.controllers.NotificationController;
import uk.gov.hmcts.cp.subscription.integration.helpers.JwtHelper;
import uk.gov.hmcts.cp.subscription.integration.IntegrationTestBase;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.cp.subscription.integration.stubs.MaterialStub.stubMaterialBinary;
import static uk.gov.hmcts.cp.subscription.integration.stubs.MaterialStub.stubMaterialContent;
import static uk.gov.hmcts.cp.subscription.integration.stubs.MaterialStub.stubMaterialMetadata;

/**
 * The migration case: a subscriber onboarded before CNP keeps one subscription while two different
 * client ids reach it — its original CP client id, and the CP-access app id that CNP APIM's token
 * swap puts in {@code azp}.
 *
 * <p>The alias is supplied as the {@code AUTH_CLIENT_ALIASES} environment variable rather than as a
 * Spring property, because that is how cp-vp-aks-deploy sets it. Binding an environment variable to
 * {@code auth.client-aliases} relies on Spring's relaxed naming, so a test that set the property
 * directly would pass even if the variable name were wrong.
 */
@EnableWireMock({
        @ConfigureWireMock(name = "material-client", baseUrlProperties = "material-client.url", port = 0)
})
@ContextConfiguration(initializers = ClientIdAliasE2EIntegrationTest.AliasEnvironment.class)
@Slf4j
class ClientIdAliasE2EIntegrationTest extends IntegrationTestBase {

    private static final UUID CP_CLIENT_ID = TEST_CLIENT_ID;
    private static final UUID CNP_CLIENT_ID = UUID.fromString("bbbbbbbb-2222-2222-2222-bbbbbbbbbbbb");
    private static final UUID UNMAPPED_CLIENT_ID = UUID.fromString("cccccccc-3333-3333-3333-cccccccccccc");
    private static final UUID MATERIAL_ID = UUID.fromString("6c198796-08bb-4803-b456-fa0c29ca6021");

    private static final String DOCUMENT_URI = CLIENT_SUBSCRIPTIONS_URI + "/{clientSubscriptionId}/documents/{documentId}";
    private static final String EVENT_TYPE = "PRISON_COURT_REGISTER_GENERATED";

    private UUID subscriptionId;
    private UUID documentId;

    /**
     * Adds the variable as a {@link SystemEnvironmentPropertySource}, which is the type Spring uses
     * for the real environment, so the same relaxed-name translation applies.
     */
    static class AliasEnvironment implements ApplicationContextInitializer<ConfigurableApplicationContext> {

        @Override
        public void initialize(final ConfigurableApplicationContext applicationContext) {
            applicationContext.getEnvironment().getPropertySources().addFirst(
                    new SystemEnvironmentPropertySource("alias-e2e-environment",
                            Map.of("AUTH_CLIENT_ALIASES", CNP_CLIENT_ID + "=" + CP_CLIENT_ID)));
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        clearAllTables();
        given_a_subscription_created_under_the_cp_client_id();
        given_a_document_the_subscription_is_entitled_to();
        given_the_material_service_returns_the_document();
    }

    @Test
    void cnp_client_id_should_retrieve_the_document_of_the_subscription_it_is_aliased_to() throws Exception {
        then_the_document_is_returned_for(CNP_CLIENT_ID);
    }

    @Test
    void cp_client_id_should_still_retrieve_the_document_unchanged() throws Exception {
        then_the_document_is_returned_for(CP_CLIENT_ID);
    }

    @Test
    void retrieving_through_the_cnp_client_id_should_not_create_a_second_client_row() throws Exception {
        then_the_document_is_returned_for(CNP_CLIENT_ID);

        assertThat(clientRepository.findAll())
                .singleElement()
                .satisfies(client -> {
                    assertThat(client.getClientId()).isEqualTo(CP_CLIENT_ID);
                    assertThat(client.getSubscriptionId()).isEqualTo(subscriptionId);
                });
    }

    @Test
    void route_should_be_logged_as_cnp_when_the_alias_fires_and_cp_when_it_does_not() throws Exception {
        assertThat(routeRecordedFor(CNP_CLIENT_ID)).isEqualTo("CNP");
        assertThat(routeRecordedFor(CP_CLIENT_ID)).isEqualTo("CP");
    }

    /** 403 rather than 404 is this service's existing behaviour for a subscription you do not own. */
    @Test
    void unmapped_client_id_should_not_reach_the_subscription() throws Exception {
        mockMvc.perform(get(DOCUMENT_URI, subscriptionId, documentId)
                        .header("Authorization", JwtHelper.bearerTokenWithAzp(UNMAPPED_CLIENT_ID.toString())))
                .andExpect(status().isForbidden());
    }

    private void given_a_subscription_created_under_the_cp_client_id() {
        subscriptionId = insertSubscription(CP_CLIENT_ID, List.of(EVENT_TYPE), "https://callback");
    }

    private void given_a_document_the_subscription_is_entitled_to() {
        documentId = insertDocument(MATERIAL_ID, EVENT_TYPE).getDocumentId();
    }

    private void given_the_material_service_returns_the_document() throws Exception {
        stubMaterialMetadata(MATERIAL_ID);
        stubMaterialContent(MATERIAL_ID);
        stubMaterialBinary(MATERIAL_ID);
    }

    /**
     * Takes the route from a real log event, since that is the claim being made. MDC is cleared on
     * the way out of the filter, so it cannot be read once the call has returned.
     */
    private String routeRecordedFor(final UUID clientId) throws Exception {
        final Logger logger = (Logger) LoggerFactory.getLogger(NotificationController.class);
        final ListAppender<ILoggingEvent> logged = new ListAppender<>();
        logged.start();
        logger.addAppender(logged);
        try {
            mockMvc.perform(get(DOCUMENT_URI, subscriptionId, documentId)
                            .header("Authorization", JwtHelper.bearerTokenWithAzp(clientId.toString())))
                    .andExpect(status().isOk());
            return logged.list.stream()
                    .map(event -> event.getMDCPropertyMap().get(ClientIdResolutionFilter.MDC_CLIENT_ROUTE))
                    .filter(Objects::nonNull)
                    .findFirst()
                    .orElse(null);
        } finally {
            logger.detachAppender(logged);
        }
    }

    private void then_the_document_is_returned_for(final UUID clientId) throws Exception {
        mockMvc.perform(get(DOCUMENT_URI, subscriptionId, documentId)
                        .header("Authorization", JwtHelper.bearerTokenWithAzp(clientId.toString())))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", org.hamcrest.Matchers.containsString("application/pdf")));
    }
}
