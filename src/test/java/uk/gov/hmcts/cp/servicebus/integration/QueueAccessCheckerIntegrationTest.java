package uk.gov.hmcts.cp.servicebus.integration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ContextConfiguration;
import uk.gov.hmcts.cp.servicebus.integration.config.ServiceBusAvailabilityCheck;
import uk.gov.hmcts.cp.servicebus.services.QueueAccessChecker;
import uk.gov.hmcts.cp.subscription.integration.config.PostgresInitialise;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.cp.servicebus.config.ServiceBusTestProperties.NOTIFICATIONS_INBOUND_QUEUE;

@ContextConfiguration(initializers = {PostgresInitialise.class, ServiceBusAvailabilityCheck.class})
class QueueAccessCheckerIntegrationTest extends ServiceBusIntegrationTestBase {

    private static final String MISSING_QUEUE = "hrds.notifications.missing";

    @Autowired
    QueueAccessChecker queueAccessChecker;

    @BeforeEach
    void setUp() {
        processorService.stopMessageProcessor(NOTIFICATIONS_INBOUND_QUEUE);
        testService.dropQueueIfExists(NOTIFICATIONS_INBOUND_QUEUE);
        adminService.createQueue(NOTIFICATIONS_INBOUND_QUEUE);
    }

    @AfterEach
    void tearDown() {
        testService.dropQueueIfExists(NOTIFICATIONS_INBOUND_QUEUE);
    }

    @Test
    void existing_queue_should_be_accessible() {
        assertThat(queueAccessChecker.canReceive(NOTIFICATIONS_INBOUND_QUEUE)).isTrue();
        assertThat(queueAccessChecker.canSend(NOTIFICATIONS_INBOUND_QUEUE)).isTrue();
    }

    @Test
    void missing_queue_should_not_be_accessible() {
        assertThat(queueAccessChecker.canReceive(MISSING_QUEUE)).isFalse();
        assertThat(queueAccessChecker.canSend(MISSING_QUEUE)).isFalse();
    }
}
