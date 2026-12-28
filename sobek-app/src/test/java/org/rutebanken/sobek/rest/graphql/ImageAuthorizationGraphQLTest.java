package org.rutebanken.sobek.rest.graphql;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.rutebanken.sobek.model.EmbeddableMultilingualString;
import org.rutebanken.sobek.model.ValidBetween;
import org.rutebanken.sobek.model.image.Image;
import org.rutebanken.sobek.model.image.ImageType;
import org.rutebanken.sobek.repository.ImageRepository;
import org.rutebanken.sobek.repository.ImageTypeRepository;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.rutebanken.sobek.auth.AuthorizationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * Who may do what with images and image types, with the real authorization checks of the mutations and queries. An editor
 * is the non-admin user of the tests, who is authorized for AKT only (SingleOrganisationAuthorizationConfiguration, which every
 * test of sobek-app runs with). An admin is that user made an administrator ({@link AdminUser}). The data that the cases read is created through the repositories.
 */
class ImageAuthorizationGraphQLTest {

    private static final String SVG = "<svg xmlns=\"http://www.w3.org/2000/svg\"><rect width=\"1\" height=\"1\"/></svg>";
    /** An organisation of the organisation registry of the tests, other than AKT. */
    private static final String OTHER = "NOG:Authority:23e9gDqTGNg";

    @SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
    @Nested
    @DisplayName("An editor of AKT")
    class AsEditor extends Base {

        @Test
        @DisplayName("can create and update an image of AKT, and deactivate it")
        void canMaintainOwnImages() {
            String imageId = createImage("seat", "AKT").body("errors", nullValue()).extract().path("data.createOrUpdateImage");
            usedImage("seat", "AKT").body("data.usedImage.netexId", equalTo(imageId));
            createImage("seat", "AKT").body("errors", nullValue());
            usedImage("seat", "AKT").body("data.usedImage.version", equalTo("2"));
            graphql("mutation { deactivateImage(input: { netexId: \"" + imageId + "\" version: 2 deactivateAt: \"" + now() + "\" }) { netexId } }")
                    .body("errors", nullValue());
            usedImage("seat", "AKT").body("data.usedImage", nullValue());
        }

        @Test
        @DisplayName("cannot create or deactivate a shared image, and nothing is saved")
        void cannotMaintainSharedImages() {
            createImage("seat", Image.SHARED).body("errors[0].extensions.classification", equalTo("FORBIDDEN"));
            graphql("{ images(filter: { dataOwnerRef: \"SHARED\" }) { totalElements } }")
                    .body("data.images.totalElements", equalTo(0));

            saveImage("TST:Image:1", "seat", Image.SHARED);
            graphql("mutation { deactivateImage(input: { netexId: \"TST:Image:1\" version: 1 deactivateAt: \"" + now() + "\" }) { netexId } }")
                    .body("errors[0].extensions.classification", equalTo("FORBIDDEN"));
            usedImage("seat", "SHARED").body("data.usedImage.netexId", equalTo("TST:Image:1"));
        }

        @Test
        @DisplayName("cannot create an image for another organisation")
        void cannotCreateImageForAnotherOrganisation() {
            createImage("seat", OTHER).body("errors[0].extensions.classification", equalTo("FORBIDDEN"));
            graphql("{ images(filter: { dataOwnerRef: \"" + OTHER + "\" }) { totalElements } }")
                    .body("errors", notNullValue());
        }

        @Test
        @DisplayName("cannot create, update or deactivate an image type")
        void cannotMaintainImageTypes() {
            graphql("mutation { createOrUpdateImageType(input: { code: \"toilet\" }) }")
                    .body("errors[0].extensions.classification", equalTo("FORBIDDEN"));
            graphql("mutation { createOrUpdateImageType(input: { code: \"seat\" name: { value: \"Changed\" lang: \"en\" } }) }")
                    .body("errors[0].extensions.classification", equalTo("FORBIDDEN"));
            graphql("mutation { deactivateImageType(input: { netexId: \"TST:ImageType:1\" version: 1 deactivateAt: \"" + now() + "\" }) { netexId } }")
                    .body("errors[0].extensions.classification", equalTo("FORBIDDEN"));

            graphql("{ imageTypes { totalElements content { code version name { value } } } }")
                    .body("data.imageTypes.totalElements", equalTo(1))
                    .body("data.imageTypes.content[0].version", equalTo("1"))
                    .body("data.imageTypes.content[0].name.value", equalTo("Name seat"));
        }

        @Test
        @DisplayName("reads the image types and the shared images, and its own images, but not the images of another organisation")
        void readsSharedAndOwnButNotOthers() {
            saveImage("TST:Image:1", "seat", Image.SHARED);
            saveImage("TST:Image:2", "seat", OTHER);

            graphql("{ imageTypes { content { code } } }")
                    .body("errors", nullValue())
                    .body("data.imageTypes.content.code", containsInAnyOrder("seat"));
            graphql("{ images(filter: { dataOwnerRef: \"SHARED\" }) { content { netexId } } }")
                    .body("errors", nullValue())
                    .body("data.images.content.netexId", containsInAnyOrder("TST:Image:1"));
            usedImage("seat", "SHARED")
                    .body("errors", nullValue())
                    .body("data.usedImage.netexId", equalTo("TST:Image:1"));

            graphql("{ images(filter: { dataOwnerRef: \"" + OTHER + "\" }) { content { netexId } } }")
                    .body("errors[0].extensions.classification", equalTo("FORBIDDEN"))
                    .body("data", nullValue());
            // usedImage of another organisation fails, and does not give away the shared image
            usedImage("seat", OTHER)
                    .body("errors[0].extensions.classification", equalTo("FORBIDDEN"))
                    .body("data.usedImage", nullValue());
        }
    }

    @SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
    @Nested
    @DisplayName("An admin")
    class AsAdmin extends Base {

        @MockitoSpyBean
        AuthorizationService authorizationService;

        @BeforeEach
        void actAsAdmin() {
            AdminUser.actAsAdmin(authorizationService);
        }

        @Test
        @DisplayName("can create, update and deactivate image types")
        void canMaintainImageTypes() {
            String id = graphql("mutation { createOrUpdateImageType(input: { code: \"toilet\" name: { value: \"Toilet\" lang: \"en\" } }) }")
                    .body("errors", nullValue()).extract().path("data.createOrUpdateImageType");
            graphql("mutation { createOrUpdateImageType(input: { code: \"toilet\" name: { value: \"WC\" lang: \"en\" } }) }")
                    .body("data.createOrUpdateImageType", equalTo(id));
            graphql("{ imageTypes(filter: { code: \"toilet\" }) { content { version name { value } } } }")
                    .body("data.imageTypes.content[0].version", equalTo("2"))
                    .body("data.imageTypes.content[0].name.value", equalTo("WC"));
            graphql("mutation { deactivateImageType(input: { netexId: \"" + id + "\" version: 2 deactivateAt: \"" + now() + "\" }) { netexId } }")
                    .body("errors", nullValue());
        }

        @Test
        @DisplayName("can create shared images and images of any organisation, and read them")
        void canMaintainAllImages() {
            String sharedId = createImage("seat", Image.SHARED).body("errors", nullValue()).extract().path("data.createOrUpdateImage");
            String otherId = createImage("seat", OTHER).body("errors", nullValue()).extract().path("data.createOrUpdateImage");

            usedImage("seat", Image.SHARED).body("data.usedImage.netexId", equalTo(sharedId));
            usedImage("seat", OTHER).body("data.usedImage.netexId", equalTo(otherId));
            usedImage("seat", "AKT").body("data.usedImage.netexId", equalTo(sharedId));
            graphql("{ images(filter: { dataOwnerRef: \"" + OTHER + "\" }) { content { netexId } } }")
                    .body("errors", nullValue())
                    .body("data.images.content.netexId", containsInAnyOrder(otherId));

            graphql("mutation { deactivateImage(input: { netexId: \"" + sharedId + "\" version: 1 deactivateAt: \"" + now() + "\" }) { netexId } }")
                    .body("errors", nullValue());
            usedImage("seat", Image.SHARED).body("data.usedImage", nullValue());
        }
    }

    /** The image type "seat" exists before each case, and there are no images. */
    abstract static class Base {

        @LocalServerPort
        int port;

        @Autowired
        ImageTypeRepository imageTypeRepository;

        @Autowired
        ImageRepository imageRepository;

        @BeforeEach
        void setUp() {
            RestAssured.port = port;
            imageRepository.deleteAll();
            imageTypeRepository.deleteAll();
            ImageType type = new ImageType();
            type.setNetexId("TST:ImageType:1");
            type.setVersion(1);
            type.setValidBetween(new ValidBetween(Instant.now().minusSeconds(60)));
            type.setCode("seat");
            type.setName(new EmbeddableMultilingualString("Name seat"));
            imageTypeRepository.save(type);
        }

        void saveImage(String netexId, String imageTypeRef, String dataOwnerRef) {
            Image image = new Image();
            image.setNetexId(netexId);
            image.setVersion(1);
            image.setValidBetween(new ValidBetween(Instant.now().minusSeconds(60)));
            image.setImageTypeRef(imageTypeRef);
            image.setDataOwnerRef(dataOwnerRef);
            image.setSvg(SVG);
            imageRepository.save(image);
        }

        ValidatableResponse createImage(String imageTypeRef, String dataOwnerRef) {
            return graphql("mutation { createOrUpdateImage(input: { imageTypeRef: \"" + imageTypeRef + "\" dataOwnerRef: \"" + dataOwnerRef
                    + "\" svg: \"" + SVG.replace("\"", "\\\"") + "\" }) }");
        }

        ValidatableResponse usedImage(String imageTypeRef, String dataOwnerRef) {
            return graphql("{ usedImage(imageTypeRef: \"" + imageTypeRef + "\" dataOwnerRef: \"" + dataOwnerRef + "\") { netexId dataOwnerRef version } }");
        }

        static String now() {
            return java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSZ").withZone(java.time.ZoneOffset.UTC).format(Instant.now());
        }

        ValidatableResponse graphql(String query) {
            return given()
                    .contentType(ContentType.JSON)
                    .body("{\"query\": \"" + query.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"}")
                    .when()
                    .post("/services/vehicles/graphql")
                    .then()
                    .log().ifValidationFails()
                    .statusCode(200);
        }
    }
}
