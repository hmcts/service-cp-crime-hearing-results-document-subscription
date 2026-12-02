package uk.gov.hmcts.cp.servicebus.services;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.azure.core.util.BinaryData;
import com.azure.messaging.servicebus.ServiceBusReceivedMessage;
import com.azure.messaging.servicebus.ServiceBusReceivedMessageContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import uk.gov.hmcts.cp.openapi.model.EventNotificationPayload;
import uk.gov.hmcts.cp.filters.UUIDService;
import uk.gov.hmcts.cp.servicebus.config.ServiceBusProperties;
import uk.gov.hmcts.cp.servicebus.mapper.ServiceBusMapper;
import uk.gov.hmcts.cp.servicebus.model.ServiceBusWrappedMessage;
import uk.gov.hmcts.cp.subscription.services.JsonMapper;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.cp.filters.TracingFilter.CORRELATION_ID_KEY;
import static uk.gov.hmcts.cp.servicebus.config.ServiceBusProperties.NOTIFICATIONS_OUTBOUND_QUEUE;

@ExtendWith(MockitoExtension.class)
class ServiceBusProcessorServiceTest {

    private static final String CORRELATION_ID = "5f0c2a1e-7b3d-4c8e-9a61-2d4f8b0e3c17";
    private static final String NON_UUID_CORRELATION_ID = "caller-correlation-id-0001";
    private static final String GENERATED_CORRELATION_ID = "11111111-2222-3333-4444-555555555555";
    private static final String CURRENT_FORMAT_MESSAGE = "{\"correlationId\":\"" + CORRELATION_ID + "\","
            + "\"failureCount\":1,\"targetUrl\":\"http://callback\",\"message\":\"{\\\"eventId\\\":\\\"e1\\\"}\"}";

    @Mock
    JsonMapper jsonMapper = new JsonMapper();
    @Mock
    ServiceBusAdminService adminService;
    @Mock
    ServiceBusMapper serviceBusMapper;
    @Mock
    ServiceBusProperties properties;
    @Mock
    ServiceBusClientFactory clientFactory;
    @Mock
    ServiceBusClientService serviceBusClientService;
    @Mock
    ServiceBusHandlers serviceBusHandlers;
    @Mock
    UUIDService uuidService;

    @InjectMocks
    ServiceBusProcessorService serviceBusProcessorService;

    @Mock
    BinaryData binaryData;
    @Mock
    ServiceBusReceivedMessage serviceBusReceivedMessage;

    @Mock
    ServiceBusReceivedMessageContext context;
    @Mock
    ServiceBusWrappedMessage wrappedMessage;

    private String callbackUrl = "http://callback";

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void initialise_should_wait_60_secs_for_service_bus() {
        // its tricky to mock the buildProcessClient so we need to rely on our integrations tests here
        // And actually we only use stop for int tests so that we can cleanup so we dont need unit test
        // i.e. struggle with when(clientBuilder.processMessage(any(Consumer.class))).thenReturn(clientBuilder);
    }

    @Test
    void stop_and_start_should_work_ok() {
        // its tricky to mock the buildProcessClient so we need to rely on our integrations tests here
        // And actually we only use stop for int tests so that we can cleanup so we dont need unit test
    }

    @Test
    void handle_message_should_pass_to_callback_client_with_success() {
        when(wrappedMessage.getCorrelationId()).thenReturn(CORRELATION_ID);
        when(context.getMessage()).thenReturn(serviceBusReceivedMessage);
        when(serviceBusReceivedMessage.getBody()).thenReturn(binaryData);
        when(jsonMapper.fromJson("binaryData", ServiceBusWrappedMessage.class)).thenReturn(wrappedMessage);
        when(wrappedMessage.getMessage()).thenReturn("message");
        when(wrappedMessage.getTargetUrl()).thenReturn(callbackUrl);

        serviceBusProcessorService.handleMessage(NOTIFICATIONS_OUTBOUND_QUEUE, context);

        verify(serviceBusHandlers).handleMessage(NOTIFICATIONS_OUTBOUND_QUEUE, callbackUrl, "message");
    }

    @Test
    void handle_message_should_requeue_if_handler_errors() {
        EventNotificationPayload notificationPayload = EventNotificationPayload.builder().build();
        when(wrappedMessage.getCorrelationId()).thenReturn(CORRELATION_ID);
        when(context.getMessage()).thenReturn(serviceBusReceivedMessage);
        when(serviceBusReceivedMessage.getBody()).thenReturn(binaryData);
        when(jsonMapper.fromJson("binaryData", ServiceBusWrappedMessage.class)).thenReturn(wrappedMessage);
        when(wrappedMessage.getMessage()).thenReturn("wrapped-message");
        when(jsonMapper.fromJson("wrapped-message", EventNotificationPayload.class)).thenReturn(notificationPayload);
        when(wrappedMessage.getTargetUrl()).thenReturn(callbackUrl);
        doThrow(new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR)).when(serviceBusHandlers)
                .handleMessage(NOTIFICATIONS_OUTBOUND_QUEUE, callbackUrl, "message");

        when(properties.getMaxTries()).thenReturn(2);
        final AtomicReference<String> mdcWhenRequeued = new AtomicReference<>();
        doAnswer(invocation -> {
            mdcWhenRequeued.set(MDC.get(CORRELATION_ID_KEY));
            return null;
        }).when(serviceBusClientService).queueMessage(NOTIFICATIONS_OUTBOUND_QUEUE, callbackUrl, "wrapped-message", 1);

        serviceBusProcessorService.handleMessage(NOTIFICATIONS_OUTBOUND_QUEUE, context);

        verify(serviceBusClientService).queueMessage(NOTIFICATIONS_OUTBOUND_QUEUE, callbackUrl, "wrapped-message", 1);
        assertThat(mdcWhenRequeued.get()).isEqualTo(CORRELATION_ID);
        assertThat(MDC.get(CORRELATION_ID_KEY)).isNull();
    }

    @Test
    void handling_message_with_404_should_requeue_message() {
        when(wrappedMessage.getCorrelationId()).thenReturn(CORRELATION_ID);
        when(context.getMessage()).thenReturn(serviceBusReceivedMessage);
        when(serviceBusReceivedMessage.getBody()).thenReturn(binaryData);
        when(jsonMapper.fromJson("binaryData", ServiceBusWrappedMessage.class)).thenReturn(wrappedMessage);
        when(wrappedMessage.getMessage()).thenReturn("wrapped-message");
        when(wrappedMessage.getTargetUrl()).thenReturn(callbackUrl);
        doThrow(new HttpClientErrorException(HttpStatus.NOT_FOUND)).when(serviceBusHandlers)
                .handleMessage(NOTIFICATIONS_OUTBOUND_QUEUE, callbackUrl, "message");
        when(properties.getMaxTries()).thenReturn(2);

        serviceBusProcessorService.handleMessage(NOTIFICATIONS_OUTBOUND_QUEUE, context);

        verify(serviceBusClientService).queueMessage(NOTIFICATIONS_OUTBOUND_QUEUE, callbackUrl, "wrapped-message", 1);
    }

    @Test
    void handling_message_with_404_should_throw_when_max_tries_reached() {
        when(wrappedMessage.getCorrelationId()).thenReturn(CORRELATION_ID);
        when(context.getMessage()).thenReturn(serviceBusReceivedMessage);
        when(serviceBusReceivedMessage.getBody()).thenReturn(binaryData);
        when(jsonMapper.fromJson("binaryData", ServiceBusWrappedMessage.class)).thenReturn(wrappedMessage);
        when(wrappedMessage.getMessage()).thenReturn("message");
        when(wrappedMessage.getTargetUrl()).thenReturn(callbackUrl);
        doThrow(new HttpClientErrorException(HttpStatus.NOT_FOUND)).when(serviceBusHandlers)
                .handleMessage(NOTIFICATIONS_OUTBOUND_QUEUE, callbackUrl, "message");
        when(properties.getMaxTries()).thenReturn(1);

        assertThrows(HttpClientErrorException.class, () -> serviceBusProcessorService.handleMessage(NOTIFICATIONS_OUTBOUND_QUEUE, context));
        verify(serviceBusClientService, never()).queueMessage(any(), any(), any(), anyInt());
    }

    @Test
    void handle_message_should_error_if_callback_client_errors_finally() {
        when(wrappedMessage.getCorrelationId()).thenReturn(CORRELATION_ID);
        when(context.getMessage()).thenReturn(serviceBusReceivedMessage);
        when(serviceBusReceivedMessage.getBody()).thenReturn(binaryData);
        when(jsonMapper.fromJson("binaryData", ServiceBusWrappedMessage.class)).thenReturn(wrappedMessage);
        when(wrappedMessage.getMessage()).thenReturn("message");
        when(wrappedMessage.getTargetUrl()).thenReturn(callbackUrl);
        doThrow(new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR)).when(serviceBusHandlers)
                .handleMessage(NOTIFICATIONS_OUTBOUND_QUEUE, callbackUrl, "message");
        when(properties.getMaxTries()).thenReturn(1);

        assertThrows(HttpServerErrorException.class, () -> serviceBusProcessorService.handleMessage(NOTIFICATIONS_OUTBOUND_QUEUE, context));
    }

    @Test
    void handle_message_should_restore_correlation_id_before_logging_and_remove_it_after() {
        when(wrappedMessage.getCorrelationId()).thenReturn(NON_UUID_CORRELATION_ID);
        stubReceivedMessage("message");
        final AtomicReference<String> mdcInHandler = captureMdcInHandler("message");
        final ListAppender<ILoggingEvent> logs = attachLogCapture();

        try {
            serviceBusProcessorService.handleMessage(NOTIFICATIONS_OUTBOUND_QUEUE, context);
        } finally {
            detachLogCapture(logs);
        }

        assertThat(mdcInHandler.get()).isEqualTo(NON_UUID_CORRELATION_ID);
        assertThat(logs.list).isNotEmpty();
        assertThat(logs.list.getFirst().getMDCPropertyMap()).containsEntry(CORRELATION_ID_KEY, NON_UUID_CORRELATION_ID);
        assertThat(MDC.get(CORRELATION_ID_KEY)).isNull();
    }

    @Test
    void handle_message_should_generate_correlation_id_when_message_has_none() {
        when(wrappedMessage.getCorrelationId()).thenReturn(null);
        when(uuidService.randomString()).thenReturn(GENERATED_CORRELATION_ID);
        stubReceivedMessage("message");
        final AtomicReference<String> mdcInHandler = captureMdcInHandler("message");

        serviceBusProcessorService.handleMessage(NOTIFICATIONS_OUTBOUND_QUEUE, context);

        assertThat(mdcInHandler.get()).isEqualTo(GENERATED_CORRELATION_ID);
        assertThat(MDC.get(CORRELATION_ID_KEY)).isNull();
    }

    @Test
    void handle_message_should_generate_correlation_id_when_message_has_blank_one() {
        when(wrappedMessage.getCorrelationId()).thenReturn("  ");
        when(uuidService.randomString()).thenReturn(GENERATED_CORRELATION_ID);
        stubReceivedMessage("message");
        final AtomicReference<String> mdcInHandler = captureMdcInHandler("message");

        serviceBusProcessorService.handleMessage(NOTIFICATIONS_OUTBOUND_QUEUE, context);

        assertThat(mdcInHandler.get()).isEqualTo(GENERATED_CORRELATION_ID);
        assertThat(MDC.get(CORRELATION_ID_KEY)).isNull();
    }

    @Test
    void handle_message_should_read_a_message_in_the_format_already_on_the_queue() {
        final ServiceBusProcessorService processorWithRealJson = new ServiceBusProcessorService(
                adminService, properties, clientFactory, serviceBusClientService, new JsonMapper(), serviceBusHandlers, uuidService);
        when(context.getMessage()).thenReturn(serviceBusReceivedMessage);
        when(serviceBusReceivedMessage.getBody()).thenReturn(BinaryData.fromString(CURRENT_FORMAT_MESSAGE));
        final AtomicReference<String> mdcInHandler = new AtomicReference<>();
        doAnswer(invocation -> {
            mdcInHandler.set(MDC.get(CORRELATION_ID_KEY));
            return null;
        }).when(serviceBusHandlers).handleMessage(NOTIFICATIONS_OUTBOUND_QUEUE, callbackUrl, "{\"eventId\":\"e1\"}");

        processorWithRealJson.handleMessage(NOTIFICATIONS_OUTBOUND_QUEUE, context);

        assertThat(mdcInHandler.get()).isEqualTo(CORRELATION_ID);
        verify(uuidService, never()).randomString();
    }

    @Test
    void wrapped_message_should_round_trip_a_correlation_id_that_is_not_a_uuid() {
        final JsonMapper realJsonMapper = new JsonMapper();
        final ServiceBusWrappedMessage sent = ServiceBusWrappedMessage.builder()
                .correlationId(NON_UUID_CORRELATION_ID).failureCount(0).targetUrl(callbackUrl).message("message").build();

        final ServiceBusWrappedMessage received = realJsonMapper.fromJson(realJsonMapper.toJson(sent), ServiceBusWrappedMessage.class);

        assertThat(received.getCorrelationId()).isEqualTo(NON_UUID_CORRELATION_ID);
    }

    private void stubReceivedMessage(final String message) {
        when(context.getMessage()).thenReturn(serviceBusReceivedMessage);
        when(serviceBusReceivedMessage.getBody()).thenReturn(binaryData);
        when(jsonMapper.fromJson("binaryData", ServiceBusWrappedMessage.class)).thenReturn(wrappedMessage);
        when(wrappedMessage.getMessage()).thenReturn(message);
        when(wrappedMessage.getTargetUrl()).thenReturn(callbackUrl);
    }

    private AtomicReference<String> captureMdcInHandler(final String message) {
        final AtomicReference<String> mdcInHandler = new AtomicReference<>();
        doAnswer(invocation -> {
            mdcInHandler.set(MDC.get(CORRELATION_ID_KEY));
            return null;
        }).when(serviceBusHandlers).handleMessage(NOTIFICATIONS_OUTBOUND_QUEUE, callbackUrl, message);
        return mdcInHandler;
    }

    private ListAppender<ILoggingEvent> attachLogCapture() {
        final ListAppender<ILoggingEvent> appender = new MdcCapturingListAppender();
        appender.start();
        ((Logger) LoggerFactory.getLogger(ServiceBusProcessorService.class)).addAppender(appender);
        return appender;
    }

    private void detachLogCapture(final ListAppender<ILoggingEvent> appender) {
        ((Logger) LoggerFactory.getLogger(ServiceBusProcessorService.class)).detachAppender(appender);
        appender.stop();
    }

    private static final class MdcCapturingListAppender extends ListAppender<ILoggingEvent> {
        @Override
        protected void append(final ILoggingEvent event) {
            event.prepareForDeferredProcessing();
            super.append(event);
        }
    }
}
