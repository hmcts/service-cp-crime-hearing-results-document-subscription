package uk.gov.hmcts.cp.servicebus.config;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@Getter
public class ServiceBusProperties {
    public static final int ADMIN_CONNECTION_PORT = 5300;
    public static final String HTTPS = "https";

    private String adminConnectionString;
    private String connectionString;
    private int maxTries;
    private String inboundQueue;
    private String outboundQueue;

    public ServiceBusProperties(
            final @Value("${service-bus.admin-connection}") String adminConnectionString,
            final @Value("${service-bus.connection}") String connectionString,
            final @Value("${service-bus.max-tries}") int maxTries,
            final @Value("${service-bus.inbound-queue}") String inboundQueue,
            final @Value("${service-bus.outbound-queue}") String outboundQueue
    ) {
        log.info("ServiceBusProperties initialised with adminConnectionString starting:\"{}\"", adminConnectionString.substring(0, 20));
        log.info("ServiceBusProperties initialised with connectionString starting:\"{}\"", connectionString.substring(0, 20));
        log.info("ServiceBusProperties initialised with maxTries \"{}\"", maxTries);
        log.info("ServiceBusProperties initialised with inboundQueue:{} outboundQueue:{}", inboundQueue, outboundQueue);
        this.adminConnectionString = adminConnectionString;
        this.connectionString = connectionString;
        this.maxTries = maxTries;
        this.inboundQueue = inboundQueue;
        this.outboundQueue = outboundQueue;
    }

    public boolean isEmulator() {
        return !connectionString.contains(HTTPS);
    }

}
