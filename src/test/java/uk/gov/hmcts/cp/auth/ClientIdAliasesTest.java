package uk.gov.hmcts.cp.auth;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClientIdAliasesTest {

    private static final UUID CNP = UUID.fromString("bbbbbbbb-2222-2222-2222-bbbbbbbbbbbb");
    private static final UUID CP = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final UUID OTHER = UUID.fromString("cccccccc-3333-3333-3333-cccccccccccc");

    @Test
    void configured_alias_should_resolve_to_the_existing_client_id() {
        ClientIdAliases aliases = new ClientIdAliases(CNP + "=" + CP);

        assertThat(aliases.applyTo(caller(CNP)).clientId()).isEqualTo(CP);
    }

    @Test
    void caller_with_no_alias_should_be_returned_unchanged() {
        ClientIdAliases aliases = new ClientIdAliases(CNP + "=" + CP);
        ValidatedCaller caller = caller(OTHER);

        assertThat(aliases.applyTo(caller)).isSameAs(caller);
    }

    @Test
    void roles_and_verified_flag_should_survive_the_alias() {
        ClientIdAliases aliases = new ClientIdAliases(CNP + "=" + CP);

        ValidatedCaller aliased = aliases.applyTo(new ValidatedCaller(CNP, List.of("app.read"), true));

        assertThat(aliased.roles()).containsExactly("app.read");
        assertThat(aliased.verified()).isTrue();
    }

    @Test
    void blank_configuration_should_alias_nothing() {
        ClientIdAliases aliases = new ClientIdAliases("");

        assertThat(aliases.applyTo(caller(CNP)).clientId()).isEqualTo(CNP);
    }

    @Test
    void several_aliases_should_each_resolve() {
        ClientIdAliases aliases = new ClientIdAliases(CNP + "=" + CP + ", " + OTHER + "=" + CP);

        assertThat(aliases.applyTo(caller(CNP)).clientId()).isEqualTo(CP);
        assertThat(aliases.applyTo(caller(OTHER)).clientId()).isEqualTo(CP);
    }

    @Test
    void entry_that_is_not_a_pair_should_fail_startup() {
        assertThatThrownBy(() -> new ClientIdAliases(CNP.toString()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("is not <from>=<to>");
    }

    @Test
    void entry_that_is_not_a_uuid_should_fail_startup() {
        assertThatThrownBy(() -> new ClientIdAliases("not-a-uuid=" + CP))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not a uuid");
    }

    @Test
    void alias_to_itself_should_fail_startup() {
        assertThatThrownBy(() -> new ClientIdAliases(CNP + "=" + CNP))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("maps a client id to itself");
    }

    @Test
    void same_client_id_aliased_twice_should_fail_startup() {
        assertThatThrownBy(() -> new ClientIdAliases(CNP + "=" + CP + "," + CNP + "=" + OTHER))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("more than once");
    }

    @Test
    void alias_whose_target_is_itself_aliased_should_fail_startup() {
        assertThatThrownBy(() -> new ClientIdAliases(CNP + "=" + CP + "," + CP + "=" + OTHER))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("which is itself aliased");
    }

    private static ValidatedCaller caller(final UUID clientId) {
        return new ValidatedCaller(clientId, List.of("app.read"), true);
    }
}
