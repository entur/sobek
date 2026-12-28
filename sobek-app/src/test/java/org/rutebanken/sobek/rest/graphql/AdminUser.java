package org.rutebanken.sobek.rest.graphql;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;

import java.util.List;
import org.rutebanken.sobek.auth.AuthorizationService;

/**
 * The authorization of the tests of sobek-app is a non-admin who is authorized for AKT only (the test configuration
 * SingleOrganisationAuthorizationConfiguration is picked up by the component scan of every test). This makes the user of a
 * test an administrator, on a {@code @MockitoSpyBean} of the authorization service: who may edit and view everything.
 */
final class AdminUser {

    private AdminUser() {
    }

    static void actAsAdmin(AuthorizationService authorizationService) {
        doReturn(true).when(authorizationService).isAdmin();
        doReturn(true).when(authorizationService).canEditAllEntities();
        doReturn(List.of("AKT")).when(authorizationService).getOrganisationRefsUserIsAuthorizedFor();
        doNothing().when(authorizationService).verifyCanEditEntities(any());
        doNothing().when(authorizationService).verifyCanViewDataOwner(any());
    }
}
