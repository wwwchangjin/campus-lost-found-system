package edu.campus.lostfound.identity;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ScopeTest {
    @Test
    void ownerAndPointMustMatchAuthoritativeData() {
        UUID account = UUID.randomUUID(), location = UUID.randomUUID();
        var user = new Principal(account, null, List.of("R3"),"PASSWORD");
        assertThat(user.owns(account)).isTrue();
        assertThat(user.owns(UUID.randomUUID())).isFalse();
        assertThat(user.staffs(location, Set.of(location))).isTrue();
        assertThat(user.staffs(location, Set.of(UUID.randomUUID()))).isFalse();
        assertThat(user.staffs(location, null)).isFalse();
        assertThat(new Principal(account,null,List.of("R4"),"PASSWORD").staffs(location, Set.of(location))).isFalse();
    }

    @Test
    void unavailableCampusSourceNeverUsesDevelopmentPassword() {
        var audit = mock(Audit.class);
        var campus = new CampusIdentity(audit);
        assertThatThrownBy(() -> campus.verify("dev-admin","synthetic-test-only"))
                .isInstanceOfSatisfying(Problem.class, p -> assertThat(p.status).isEqualTo(503));
        verify(audit).append(null,"SYSTEM_AUTH_UNAVAILABLE",null,"FAILURE",java.util.Map.of());
    }
}
