package uk.gov.hmcts.cp.servicebus.services;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.cp.openapi.model.EventPayload;
import uk.gov.hmcts.cp.servicebus.config.ServiceBusProperties;
import uk.gov.hmcts.cp.subscription.clients.CallbackClient;
import uk.gov.hmcts.cp.subscription.managers.NotificationManager;
import uk.gov.hmcts.cp.subscription.model.EventNotificationPayloadWrapper;
import uk.gov.hmcts.cp.subscription.services.JsonMapper;

@Service
@AllArgsConstructor
@Slf4j
public class ServiceBusHandlers {

    private final CallbackClient callbackClient;
    private final NotificationManager notificationManager;
    private final JsonMapper jsonMapper;
    private final ServiceBusProperties properties;

    public void handleMessage(final String queueName, final String target, final String message) {
        if (queueName.equals(properties.getInboundQueue())) {
            final EventPayload eventPayload = jsonMapper.fromJson(message, EventPayload.class);
            log.info("handleMessageType {} eventId:{}", queueName, eventPayload.getEventId());
            notificationManager.processNotification(eventPayload);
        } else if (queueName.equals(properties.getOutboundQueue())) {
            final EventNotificationPayloadWrapper wrapper = jsonMapper.fromJson(message, EventNotificationPayloadWrapper.class);
            log.info("handleMessageType {}", queueName);
            callbackClient.sendNotification(target, wrapper);
        } else {
            throw new RuntimeException("Invalid queue name " + queueName);
        }
        log.info("handleMessageType completed OK");
    }
}
