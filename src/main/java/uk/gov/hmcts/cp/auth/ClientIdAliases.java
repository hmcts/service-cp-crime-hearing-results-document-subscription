package uk.gov.hmcts.cp.auth;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Maps a federated client id issued through CNP onto the CP client id the subscriber already has.
 *
 * <p>A subscriber reaching this service through CNP APIM arrives with a token minted for its
 * CP-access app, whose {@code azp} is not the one its subscription was created under. Resolving
 * the alias here, before anything reads the database, means the request finds the existing client
 * row and keeps its subscription, callback URL and HMAC key. Recording a second client row instead
 * would split the subscription, because {@code client.subscription_id} is unique.
 *
 * <p>Only subscribers that pre-date CNP need an entry. A subscriber onboarded through CNP has no
 * earlier row, so its CP-access app id is simply stored as its client id and no alias exists. The
 * map therefore only ever shrinks, and this class goes once the last subscriber has cut over.
 */
@Component
@Slf4j
public class ClientIdAliases {

    private static final String PAIR_SEPARATOR = ",";
    private static final String KEY_VALUE_SEPARATOR = "=";
    private static final int SIDES_OF_A_PAIR = 2;

    private final Map<UUID, UUID> aliases;

    public ClientIdAliases(@Value("${auth.client-aliases:}") final String configured) {
        this.aliases = parse(configured);
        if (aliases.isEmpty()) {
            log.info("No client id aliases configured");
        } else {
            log.info("Client id aliases configured: {}", aliases);
        }
    }

    /**
     * The caller as the rest of the application should see it. Unaliased callers are returned
     * unchanged, so a subscriber still arriving through CP APIM is unaffected.
     */
    public ValidatedCaller applyTo(final ValidatedCaller caller) {
        final UUID aliased = aliases.get(caller.clientId());
        if (aliased == null) {
            return caller;
        }
        log.info("Resolved client id {} to {} by alias", caller.clientId(), aliased);
        return new ValidatedCaller(aliased, caller.roles(), caller.verified());
    }

    /**
     * A malformed entry fails startup rather than being skipped: an alias that silently does not
     * load looks identical to a subscriber whose subscription has vanished.
     */
    private static Map<UUID, UUID> parse(final String configured) {
        if (configured == null || configured.isBlank()) {
            return Map.of();
        }
        final Map<UUID, UUID> parsed = new LinkedHashMap<>();
        for (final String pair : configured.split(PAIR_SEPARATOR)) {
            if (pair.isBlank()) {
                continue;
            }
            final String[] sides = pair.split(KEY_VALUE_SEPARATOR, -1);
            if (sides.length != SIDES_OF_A_PAIR) {
                throw new IllegalStateException(
                        "auth.client-aliases entry '" + pair.trim() + "' is not <from>=<to>");
            }
            final UUID from = uuid(sides[0], pair);
            final UUID to = uuid(sides[1], pair);
            if (from.equals(to)) {
                throw new IllegalStateException(
                        "auth.client-aliases entry '" + pair.trim() + "' maps a client id to itself");
            }
            if (parsed.put(from, to) != null) {
                throw new IllegalStateException(
                        "auth.client-aliases maps " + from + " more than once");
            }
        }
        rejectChains(parsed);
        return Collections.unmodifiableMap(parsed);
    }

    /**
     * Resolution is a single hop, so an alias whose target is itself aliased would resolve to the
     * middle of the chain and reach the wrong subscription.
     */
    private static void rejectChains(final Map<UUID, UUID> parsed) {
        parsed.values().stream()
                .filter(parsed::containsKey)
                .findFirst()
                .ifPresent(chained -> {
                    throw new IllegalStateException(
                            "auth.client-aliases maps to " + chained + ", which is itself aliased");
                });
    }

    private static UUID uuid(final String value, final String pair) {
        try {
            return UUID.fromString(value.trim());
        } catch (final IllegalArgumentException notAUuid) {
            throw new IllegalStateException(
                    "auth.client-aliases entry '" + pair.trim() + "' contains a value that is not a uuid",
                    notAUuid);
        }
    }
}
