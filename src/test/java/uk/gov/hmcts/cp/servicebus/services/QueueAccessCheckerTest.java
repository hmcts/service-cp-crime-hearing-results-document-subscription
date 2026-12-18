package uk.gov.hmcts.cp.servicebus.services;

import com.azure.messaging.servicebus.ServiceBusReceiverClient;
import com.azure.messaging.servicebus.ServiceBusSenderClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.cp.servicebus.config.ServiceBusTestProperties.NOTIFICATIONS_INBOUND_QUEUE;

@ExtendWith(MockitoExtension.class)
class QueueAccessCheckerTest {

    @Mock
    ServiceBusClientFactory clientFactory;
    @Mock
    ServiceBusReceiverClient receiver;
    @Mock
    ServiceBusSenderClient sender;

    @InjectMocks
    QueueAccessChecker queueAccessChecker;

    @Test
    void empty_queue_should_be_readable() {
        when(clientFactory.accessCheckReceiverClient(NOTIFICATIONS_INBOUND_QUEUE)).thenReturn(receiver);
        when(receiver.peekMessage()).thenReturn(null);

        assertThat(queueAccessChecker.canReceive(NOTIFICATIONS_INBOUND_QUEUE)).isTrue();
        verify(receiver).close();
    }

    @Test
    void refused_peek_should_report_queue_not_readable() {
        when(clientFactory.accessCheckReceiverClient(NOTIFICATIONS_INBOUND_QUEUE)).thenReturn(receiver);
        when(receiver.peekMessage()).thenThrow(new IllegalStateException("Unauthorized"));

        assertThat(queueAccessChecker.canReceive(NOTIFICATIONS_INBOUND_QUEUE)).isFalse();
        verify(receiver).close();
    }

    @Test
    void send_check_should_not_send_a_message() {
        when(clientFactory.accessCheckSenderClient(NOTIFICATIONS_INBOUND_QUEUE)).thenReturn(sender);

        assertThat(queueAccessChecker.canSend(NOTIFICATIONS_INBOUND_QUEUE)).isTrue();
        verify(sender, never()).sendMessage(any());
        verify(sender).close();
    }

    @Test
    void refused_send_link_should_report_queue_not_sendable() {
        when(clientFactory.accessCheckSenderClient(NOTIFICATIONS_INBOUND_QUEUE)).thenReturn(sender);
        when(sender.createMessageBatch()).thenThrow(new IllegalStateException("Unauthorized"));

        assertThat(queueAccessChecker.canSend(NOTIFICATIONS_INBOUND_QUEUE)).isFalse();
        verify(sender).close();
    }
}
