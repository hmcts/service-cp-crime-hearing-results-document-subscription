package uk.gov.hmcts.cp.servicebus.services;

import com.azure.core.amqp.AmqpRetryOptions;
import com.azure.identity.DefaultAzureCredentialBuilder;
import com.azure.messaging.servicebus.ServiceBusClientBuilder;
import com.azure.messaging.servicebus.ServiceBusReceiverClient;
import com.azure.messaging.servicebus.ServiceBusSenderClient;
import com.azure.messaging.servicebus.models.ServiceBusReceiveMode;
import com.azure.messaging.servicebus.models.SubQueue;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.cp.servicebus.config.ServiceBusProperties;
import uk.gov.hmcts.cp.vault.VaultServiceProperties;

import java.net.URI;
import java.time.Duration;

@Component
@AllArgsConstructor
public class ServiceBusClientFactory {

    private static final Duration ACCESS_CHECK_TIMEOUT = Duration.ofSeconds(10);
    private static final int ACCESS_CHECK_RETRIES = 1;

    private final ServiceBusProperties properties;
    private final VaultServiceProperties vaultServiceProperties;

    public ServiceBusSenderClient senderClient(final String queueName) {
        return clientBuilder().sender().queueName(queueName).buildClient();
    }

    public ServiceBusClientBuilder.ServiceBusProcessorClientBuilder processorClientBuilder(final String queueName) {
        return clientBuilder().processor().queueName(queueName);
    }

    public ServiceBusReceiverClient deadLetterReceiverClient(final String queueName) {
        return clientBuilder()
                .receiver()
                .queueName(queueName)
                .subQueue(SubQueue.DEAD_LETTER_QUEUE)
                .receiveMode(ServiceBusReceiveMode.PEEK_LOCK)
                .buildClient();
    }

    public ServiceBusReceiverClient accessCheckReceiverClient(final String queueName) {
        return accessCheckClientBuilder().receiver().queueName(queueName).buildClient();
    }

    public ServiceBusSenderClient accessCheckSenderClient(final String queueName) {
        return accessCheckClientBuilder().sender().queueName(queueName).buildClient();
    }

    private ServiceBusClientBuilder accessCheckClientBuilder() {
        return clientBuilder().retryOptions(new AmqpRetryOptions()
                .setTryTimeout(ACCESS_CHECK_TIMEOUT)
                .setMaxRetries(ACCESS_CHECK_RETRIES));
    }

    private ServiceBusClientBuilder clientBuilder() {
        if (properties.isEmulator()) {
            return new ServiceBusClientBuilder().connectionString(properties.getConnectionString());
        }
        final String namespace = URI.create(properties.getConnectionString()).getHost();
        return new ServiceBusClientBuilder()
                .fullyQualifiedNamespace(namespace)
                .credential(new DefaultAzureCredentialBuilder()
                        .managedIdentityClientId(vaultServiceProperties.getVaultClientId().toString())
                        .build());
    }
}