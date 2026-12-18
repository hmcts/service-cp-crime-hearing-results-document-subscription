package uk.gov.hmcts.cp.servicebus.services;

import com.azure.core.exception.HttpResponseException;
import com.azure.messaging.servicebus.administration.ServiceBusAdministrationClient;
import com.azure.messaging.servicebus.administration.models.QueueRuntimeProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.cp.servicebus.config.ServiceBusProperties;

@Service
@Slf4j
@RequiredArgsConstructor
public class QueueSizeLogger {

    private final ServiceBusAdministrationClient administrationClient;
    private final ServiceBusProperties properties;

    @Scheduled(cron = "${queue-size.log.cron}")
    public void logQueueSizes() {
        logQueueSize(properties.getInboundQueue());
        logQueueSize(properties.getOutboundQueue());
    }

    private void logQueueSize(final String queueName) {
        try {
            final QueueRuntimeProperties props = administrationClient.getQueueRuntimeProperties(queueName);
            log.info("queueSize queue:{} activeMessages:{} scheduledMessages:{} deadLetterMessages:{}",
                queueName,
                props.getActiveMessageCount(),
                props.getScheduledMessageCount(),
                props.getDeadLetterMessageCount());
        } catch (HttpResponseException e) {
            log.warn("queueSize unavailable for queue:{} - {}", queueName, e.getMessage());
        }
    }
}
