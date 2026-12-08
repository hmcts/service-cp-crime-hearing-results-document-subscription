package uk.gov.hmcts.cp.artemis;

import jakarta.jms.Connection;
import lombok.extern.slf4j.Slf4j;
import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class ArtemisConnectivityChecker {

    private static final int PORT = 61_616;
    private static final String CONNECTION_TIMEOUT_PARAMS = "sslEnabled=true&verifyHost=false&call_timeout=5000&connection_ttl=5000&initial_connect_attempts=1&reconnect_attempts=0";

    @Value("${cp.audit.hosts[0]}")
    private String primaryHost;

    @Scheduled(cron = "0 0 * * * *")
    public void checkConnectivity() {
        final String url = "tcp://" + primaryHost + ":" + PORT + "?" + CONNECTION_TIMEOUT_PARAMS;
        try (ActiveMQConnectionFactory factory = new ActiveMQConnectionFactory(url);
             Connection connection = factory.createConnection("", "")) {
            connection.start();
            log.info("artemis connectivity check host:{} port:{} OK", primaryHost, PORT);
        } catch (Exception e) {
            log.error("artemis connectivity check host:{} port:{} FAILED", primaryHost, PORT, e);
        }
    }
}
