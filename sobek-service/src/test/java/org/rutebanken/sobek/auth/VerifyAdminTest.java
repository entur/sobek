package org.rutebanken.sobek.auth;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.util.Collection;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.rutebanken.helper.organisation.DataScopedAuthorizationService;
import org.rutebanken.helper.organisation.RoleAssignmentExtractor;
import org.rutebanken.sobek.model.EntityStructure;
import org.springframework.security.access.AccessDeniedException;

class VerifyAdminTest {

    @Test
    @DisplayName("A user who is not an administrator is denied")
    void nonAdminIsDenied() {
        assertThatThrownBy(() -> user(false, false).verifyIsAdmin())
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("Only an administrator can do this");
    }

    @Test
    @DisplayName("An administrator passes")
    void adminPasses() {
        assertThatCode(() -> user(true, false).verifyIsAdmin()).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Being allowed to edit all entities is not being an administrator: the user is denied")
    void canEditAllEntitiesIsNotEnough() {
        assertThatThrownBy(() -> user(false, true).verifyIsAdmin())
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("When authorization is disabled, anyone passes")
    void disabledAuthorizationPasses() {
        DefaultAuthorizationService disabled = new DefaultAuthorizationService(
                mock(DataScopedAuthorizationService.class), false, mock(RoleAssignmentExtractor.class));

        assertThatCode(disabled::verifyIsAdmin).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("When authorization is enabled but there is no authenticated user, the user is denied")
    void enabledWithoutAuthenticationIsDenied() {
        DefaultAuthorizationService enabled = new DefaultAuthorizationService(
                mock(DataScopedAuthorizationService.class), true, mock(RoleAssignmentExtractor.class));

        assertThatThrownBy(enabled::verifyIsAdmin).isInstanceOf(AccessDeniedException.class);
    }

    private static AuthorizationService user(boolean admin, boolean canEditAll) {
        return new AuthorizationService() {
            @Override
            public boolean canEditAllEntities() {
                return canEditAll;
            }

            @Override
            public void verifyCanEditEntities(Collection<? extends EntityStructure> entities) {
            }

            @Override
            public boolean isGuest() {
                return false;
            }

            @Override
            public boolean isAdmin() {
                return admin;
            }

            @Override
            public List<String> getOrganisationRefsUserIsAuthorizedFor() {
                return List.of();
            }

            @Override
            public void verifyCanViewDataOwner(String dataOwnerRef) {
            }
        };
    }
}
