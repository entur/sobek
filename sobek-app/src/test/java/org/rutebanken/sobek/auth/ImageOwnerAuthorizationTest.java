package org.rutebanken.sobek.auth;

import org.entur.oauth2.JwtRoleAssignmentExtractor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.rutebanken.helper.organisation.RoleAssignmentExtractor;
import org.rutebanken.sobek.auth.check.SobekOriganisationChecker;
import org.rutebanken.sobek.config.AuthorizationServiceConfig;
import org.rutebanken.sobek.model.image.Image;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Who may edit an image, decided by the authorization service that the application is configured with and the role
 * assignments of a JWT. Nothing is mocked: the other tests of sobek-app run with an authorization service of their own.
 */
class ImageOwnerAuthorizationTest {

    private static final String ADMIN = "{\"r\":\"adminAllVehicleData\",\"o\":\"ENT\",\"e\":{\"EntityType\":[\"*\"]}}";
    private static final String AKT_EDITOR = "{\"r\":\"editVehicleData\",\"o\":\"AKT\",\"e\":{\"EntityType\":[\"*\"]}}";

    private final AuthorizationService authorizationService = authorizationService();

    private static AuthorizationService authorizationService() {
        AuthorizationServiceConfig config = new AuthorizationServiceConfig();
        RoleAssignmentExtractor extractor = new JwtRoleAssignmentExtractor();
        return config.authorizationService(
                config.dataScopedAuthorizationService(extractor, true, new SobekOriganisationChecker(), new SobekEntityResolver()),
                true, extractor);
    }

    @AfterEach
    void logOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("An administrator may edit the shared images and those of any organisation")
    void adminMayEditAll() {
        logInWith(ADMIN);

        assertAllowed(Image.SHARED);
        assertAllowed("AKT");
        assertAllowed("NOT_MINE");
    }

    @Test
    @DisplayName("An editor may edit the images of the own organisation only, not the shared ones")
    void editorMayEditOwnOrganisationOnly() {
        logInWith(AKT_EDITOR);

        assertAllowed("AKT");
        assertDenied(Image.SHARED);
        assertDenied("NOT_MINE");
    }

    @Test
    @DisplayName("Lowercase 'shared' is not the shared owner, but an organisation that must be registered and that the editor is not of")
    void lowercaseSharedIsNotShared() {
        logInWith(AKT_EDITOR);

        assertDenied("shared");
        assertThat(image("shared").hasRegisteredDataOwner()).isTrue();
        assertThat(image(Image.SHARED).hasRegisteredDataOwner()).isFalse();
    }

    @Test
    @DisplayName("An image cannot be taken over from another owner, as both the previous and the new version are checked")
    void bothVersionsAreChecked() {
        logInWith(AKT_EDITOR);

        assertThatThrownBy(() -> authorizationService.verifyCanEditEntities(List.of(image(Image.SHARED), image("AKT"))))
                .isInstanceOf(AccessDeniedException.class);
        // A new image has no previous version
        assertThatCode(() -> authorizationService.verifyCanEditEntities(Arrays.asList(null, image("AKT")))).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("A user without roles may edit nothing")
    void withoutRolesNothingIsAllowed() {
        logInWith();
        assertDenied("AKT");
        assertDenied(Image.SHARED);
    }

    private void assertAllowed(String dataOwnerRef) {
        assertThatCode(() -> authorizationService.verifyCanEditEntities(List.of(image(dataOwnerRef)))).doesNotThrowAnyException();
    }

    private void assertDenied(String dataOwnerRef) {
        assertThatThrownBy(() -> authorizationService.verifyCanEditEntities(List.of(image(dataOwnerRef))))
                .isInstanceOf(AccessDeniedException.class);
    }

    private static Image image(String dataOwnerRef) {
        Image image = new Image();
        image.setImageTypeRef("seat");
        image.setDataOwnerRef(dataOwnerRef);
        return image;
    }

    private static void logInWith(String... roleAssignments) {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "none").subject("user")
                .claim("role_assignments", List.of(roleAssignments)).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }
}
