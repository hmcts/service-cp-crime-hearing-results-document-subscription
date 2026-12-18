package uk.gov.hmcts.cp.servicebus.services;

import com.azure.messaging.servicebus.ServiceBusReceiverClient;
import com.azure.messaging.servicebus.ServiceBusSenderClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class QueueAccessChecker {

    private final ServiceBusClientFactory clientFactory;

    public boolean canReceive(final String queueName) {
        try (ServiceBusReceiverClient receiver = clientFactory.accessCheckReceiverClient(queueName)) {
            receiver.peekMessage();
            log.info("Service Bus queue {} can be read", queueName);
            return true;
        } catch (Exception e) {
            log.error("Service Bus queue {} cannot be read. {}", queueName, e.getMessage());
            return false;
        }
    }

    public boolean canSend(final String queueName) {
        try (ServiceBusSenderClient sender = clientFactory.accessCheckSenderClient(queueName)) {
            sender.createMessageBatch();
            log.info("Service Bus queue {} can be sent to", queueName);
            return true;
        } catch (Exception e) {
            log.error("Service Bus queue {} cannot be sent to. {}", queueName, e.getMessage());
            return false;
        }
    }
}
