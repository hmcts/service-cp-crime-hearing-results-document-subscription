package uk.gov.hmcts.cp.servicebus.config;

public final class ServiceBusTestProperties {

    public static final String NOTIFICATIONS_INBOUND_QUEUE = "hrds.notifications.inbound";
    public static final String NOTIFICATIONS_OUTBOUND_QUEUE = "hrds.notifications.outbound";
    public static final String EMULATOR_ADMIN_CONNECTION = "Endpoint=sb://localhost:5300;SharedAccessKeyName=x;SharedAccessKey=x;UseDevelopmentEmulator=true;";
    public static final String EMULATOR_CONNECTION = "Endpoint=sb://localhost;SharedAccessKeyName=x;SharedAccessKey=x;UseDevelopmentEmulator=true;";
    public static final String AZURE_CONNECTION = "https://test.servicebus.windows.net";

    private ServiceBusTestProperties() {
    }

    public static ServiceBusProperties emulatorProperties() {
        return propertiesFor(EMULATOR_CONNECTION);
    }

    public static ServiceBusProperties azureProperties() {
        return propertiesFor(AZURE_CONNECTION);
    }

    private static ServiceBusProperties propertiesFor(final String connection) {
        return new ServiceBusProperties(EMULATOR_ADMIN_CONNECTION, connection, 5,
                NOTIFICATIONS_INBOUND_QUEUE, NOTIFICATIONS_OUTBOUND_QUEUE);
    }
}
