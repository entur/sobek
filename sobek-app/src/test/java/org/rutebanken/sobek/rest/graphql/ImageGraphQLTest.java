package org.rutebanken.sobek.rest.graphql;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.rutebanken.sobek.auth.AuthorizationService;
import org.rutebanken.sobek.model.EmbeddableMultilingualString;
import org.rutebanken.sobek.model.ValidBetween;
import org.rutebanken.sobek.model.image.Image;
import org.rutebanken.sobek.model.image.ImageType;
import org.rutebanken.sobek.repository.ImageRepository;
import org.rutebanken.sobek.repository.ImageTypeRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * The image queries: imageTypes, images and usedImage. The queries are tested with data made through the repositories, the
 * mutations through GraphQL. The tests run as the user of the tests (AKT, no admin), and as an
 * administrator (see {@link AdminUser}) where they use the mutations. What the users may do is tested in {@link ImageAuthorizationGraphQLTest}.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class ImageGraphQLTest {

    private static final String SVG = "<svg xmlns=\"http://www.w3.org/2000/svg\"><rect width=\"1\" height=\"1\"/></svg>";
    private static final String OTHER_SVG = "<svg xmlns=\"http://www.w3.org/2000/svg\"><circle r=\"1\"/></svg>";

    @LocalServerPort
    int port;

    @MockitoSpyBean
    private AuthorizationService authorizationService;

    @Autowired
    private ImageTypeRepository imageTypeRepository;

    @Autowired
    private ImageRepository imageRepository;

    @BeforeEach
    void setUp() {
        RestAssured.port = port;
        imageRepository.deleteAll();
        imageTypeRepository.deleteAll();
    }

    @Test
    @DisplayName("Image types are listed with code, name and description, and found by code")
    void imageTypesAreListedAndFiltered() {
        imageType("TST:ImageType:1", "seat");
        imageType("TST:ImageType:2", "toilet");

        graphql("{ imageTypes { totalElements page size content { netexId code name { value } description { value } version } } }")
                .body("errors", nullValue())
                .body("data.imageTypes.totalElements", equalTo(2))
                .body("data.imageTypes.page", equalTo(0))
                .body("data.imageTypes.size", equalTo(20))
                .body("data.imageTypes.content.code", containsInAnyOrder("seat", "toilet"))
                .body("data.imageTypes.content.find { it.code == 'seat' }.name.value", equalTo("Name seat"))
                .body("data.imageTypes.content.find { it.code == 'seat' }.description.value", equalTo("Description seat"))
                .body("data.imageTypes.content.find { it.code == 'seat' }.version", equalTo("1"));

        graphql("{ imageTypes(filter: { code: \"seat\" }) { totalElements content { netexId code } } }")
                .body("errors", nullValue())
                .body("data.imageTypes.totalElements", equalTo(1))
                .body("data.imageTypes.content[0].netexId", equalTo("TST:ImageType:1"));
    }

    @Test
    @DisplayName("Images are listed for a data owner, and a data owner without access is refused")
    void imagesAreFilteredByDataOwner() {
        image("TST:Image:1", "seat", Image.SHARED, "<svg id=\"shared\"/>");
        image("TST:Image:2", "seat", "AKT", "<svg id=\"akt\"/>");
        image("TST:Image:3", "toilet", "AKT", "<svg id=\"akt-toilet\"/>");

        graphql("{ images(filter: { dataOwnerRef: \"AKT\" }) { totalElements page size content { netexId imageTypeRef dataOwnerRef svg } } }")
                .body("errors", nullValue())
                .body("data.images.totalElements", equalTo(2))
                .body("data.images.page", equalTo(0))
                .body("data.images.size", equalTo(20))
                .body("data.images.content.netexId", containsInAnyOrder("TST:Image:2", "TST:Image:3"))
                .body("data.images.content.find { it.imageTypeRef == 'seat' }.svg", equalTo("<svg id=\"akt\"/>"));

        graphql("{ images(filter: { dataOwnerRef: \"AKT\" imageTypeRef: \"toilet\" }) { content { netexId } } }")
                .body("data.images.content", hasSize(1))
                .body("data.images.content[0].netexId", equalTo("TST:Image:3"));

        graphql("{ images(filter: { dataOwnerRef: \"SHARED\" }) { content { netexId dataOwnerRef } } }")
                .body("errors", nullValue())
                .body("data.images.content", hasSize(1))
                .body("data.images.content[0].dataOwnerRef", equalTo("SHARED"));

        graphql("{ images(filter: { dataOwnerRef: \"NOT_MINE\" }) { content { netexId } } }")
                .body("errors", org.hamcrest.Matchers.notNullValue());
    }

    @Test
    @DisplayName("The used image is the organisation's own image if it has one, else the shared one, else null")
    void usedImageIsOwnOrShared() {
        image("TST:Image:1", "seat", Image.SHARED, "<svg id=\"shared\"/>");

        usedImage("seat", "AKT")
                .body("errors", nullValue())
                .body("data.usedImage.dataOwnerRef", equalTo("SHARED"))
                .body("data.usedImage.svg", equalTo("<svg id=\"shared\"/>"));
        usedImage("toilet", "AKT")
                .body("errors", nullValue())
                .body("data.usedImage", nullValue());

        image("TST:Image:2", "seat", "AKT", "<svg id=\"akt\"/>");

        usedImage("seat", "AKT")
                .body("data.usedImage.dataOwnerRef", equalTo("AKT"))
                .body("data.usedImage.svg", equalTo("<svg id=\"akt\"/>"))
                .body("data.usedImage.netexId", equalTo("TST:Image:2"));
        usedImage("seat", "SHARED")
                .body("errors", nullValue())
                .body("data.usedImage.dataOwnerRef", equalTo("SHARED"))
                .body("data.usedImage.netexId", equalTo("TST:Image:1"));
    }

    @Test
    @DisplayName("Image types are found by a part of their name, in any case")
    void imageTypesAreFilteredByName() {
        imageType("TST:ImageType:1", "seat");
        imageType("TST:ImageType:2", "toilet");

        graphql("{ imageTypes(filter: { name: \"AME SE\" }) { totalElements content { code } } }")
                .body("errors", nullValue())
                .body("data.imageTypes.totalElements", equalTo(1))
                .body("data.imageTypes.content[0].code", equalTo("seat"));
        graphql("{ imageTypes(filter: { name: \"nothing like it\" }) { totalElements } }")
                .body("data.imageTypes.totalElements", equalTo(0));
    }

    @Test
    @DisplayName("An image type is created, and saved again with the same code and no id it is updated to version 2")
    void imageTypeIsCreatedAndUpdatedByCode() {
        AdminUser.actAsAdmin(authorizationService);
        String id = createImageType("seat", "Seat", "A seat");
        graphql("{ imageTypes(filter: { code: \"seat\" }) { content { netexId version name { value lang } description { value lang } } } }")
                .body("errors", nullValue())
                .body("data.imageTypes.content[0].netexId", equalTo(id))
                .body("data.imageTypes.content[0].version", equalTo("1"))
                .body("data.imageTypes.content[0].description.value", equalTo("A seat"))
                .body("data.imageTypes.content[0].description.lang", equalTo("en"));

        String updatedId = createImageType("seat", "Seat", "A seat with a new description");
        org.assertj.core.api.Assertions.assertThat(updatedId).isEqualTo(id);
        graphql("{ imageTypes(filter: { code: \"seat\" }) { totalElements content { version description { value } } } }")
                .body("data.imageTypes.totalElements", equalTo(1))
                .body("data.imageTypes.content[0].version", equalTo("2"))
                .body("data.imageTypes.content[0].description.value", equalTo("A seat with a new description"));

        // A key value is saved, and the code of an existing image type cannot be changed
        graphql("mutation { createOrUpdateImageType(input: { netexId: \"" + id + "\" code: \"seat\" keyValues: [{ key: \"colour\" value: \"red\" }] }) }")
                .body("errors", nullValue());
        graphql("{ imageTypes(filter: { code: \"seat\" }) { content { version keyValues { key value } } } }")
                .body("data.imageTypes.content[0].version", equalTo("3"))
                .body("data.imageTypes.content[0].keyValues.key", containsInAnyOrder("colour"));
        graphql("mutation { createOrUpdateImageType(input: { netexId: \"" + id + "\" code: \"chair\" }) }")
                .body("errors", org.hamcrest.Matchers.notNullValue());
    }

    @Test
    @DisplayName("The shared image is used until an organisation makes its own, and again after the own one is deactivated")
    void usedImageFollowsTheMutations() {
        AdminUser.actAsAdmin(authorizationService);
        createImageType("seat", "Seat", "A seat");

        String sharedId = createImage("seat", Image.SHARED, SVG);
        String ownId = createImage("seat", "AKT", OTHER_SVG);
        org.assertj.core.api.Assertions.assertThat(ownId).isNotEqualTo(sharedId);
        usedImage("seat", "AKT")
                .body("data.usedImage.netexId", equalTo(ownId))
                .body("data.usedImage.svg", equalTo(OTHER_SVG));
        usedImage("seat", "SHARED")
                .body("data.usedImage.netexId", equalTo(sharedId));

        // Saving again updates the same image
        org.assertj.core.api.Assertions.assertThat(createImage("seat", "AKT", SVG)).isEqualTo(ownId);
        usedImage("seat", "AKT")
                .body("data.usedImage.netexId", equalTo(ownId))
                .body("data.usedImage.version", equalTo("2"))
                .body("data.usedImage.svg", equalTo(SVG));

        graphql("mutation { deactivateImage(input: { netexId: \"" + ownId + "\" version: 2 deactivateAt: \"" + now() + "\" }) { netexId } }")
                .body("errors", nullValue());
        usedImage("seat", "AKT")
                .body("errors", nullValue())
                .body("data.usedImage.netexId", equalTo(sharedId))
                .body("data.usedImage.dataOwnerRef", equalTo("SHARED"));
    }

    @Test
    @DisplayName("An image of an unknown image type, or with an unsafe SVG, is refused and nothing is saved")
    void invalidImagesAreRefused() {
        AdminUser.actAsAdmin(authorizationService);
        createImageType("seat", "Seat", "A seat");

        graphql("mutation { createOrUpdateImage(input: { imageTypeRef: \"nothing\" dataOwnerRef: \"SHARED\" svg: \"" + SVG.replace("\"", "\\\"") + "\" }) }")
                .body("errors", org.hamcrest.Matchers.notNullValue());
        String unsafe = "<svg xmlns=\\\"http://www.w3.org/2000/svg\\\"><script>alert(1)</script></svg>";
        graphql("mutation { createOrUpdateImage(input: { imageTypeRef: \"seat\" dataOwnerRef: \"SHARED\" svg: \"" + unsafe + "\" }) }")
                .body("errors", org.hamcrest.Matchers.notNullValue());

        graphql("{ images(filter: { dataOwnerRef: \"SHARED\" }) { totalElements } }")
                .body("data.images.totalElements", equalTo(0));
    }

    @Test
    @DisplayName("An image type that has images in use cannot be deactivated, and can when they are deactivated")
    void imageTypeInUseCannotBeDeactivated() {
        AdminUser.actAsAdmin(authorizationService);
        String typeId = createImageType("seat", "Seat", "A seat");
        String imageId = createImage("seat", Image.SHARED, SVG);

        graphql("mutation { deactivateImageType(input: { netexId: \"" + typeId + "\" version: 1 deactivateAt: \"" + now() + "\" }) { netexId } }")
                .body("errors", org.hamcrest.Matchers.notNullValue());
        graphql("{ imageTypes(filter: { code: \"seat\" }) { totalElements content { version } } }")
                .body("data.imageTypes.totalElements", equalTo(1))
                .body("data.imageTypes.content[0].version", equalTo("1"));

        graphql("mutation { deactivateImage(input: { netexId: \"" + imageId + "\" version: 1 deactivateAt: \"" + now() + "\" }) { netexId } }")
                .body("errors", nullValue());
        graphql("mutation { deactivateImageType(input: { netexId: \"" + typeId + "\" version: 1 deactivateAt: \"" + now() + "\" }) { netexId version } }")
                .body("errors", nullValue())
                .body("data.deactivateImageType.netexId", equalTo(typeId));
    }

    private String createImageType(String code, String name, String description) {
        return graphql("mutation { createOrUpdateImageType(input: { code: \"" + code + "\" name: { value: \"" + name + "\" lang: \"en\" } "
                + "description: { value: \"" + description + "\" lang: \"en\" } }) }")
                .body("errors", nullValue()).extract().path("data.createOrUpdateImageType");
    }

    private String createImage(String imageTypeRef, String dataOwnerRef, String svg) {
        return graphql("mutation { createOrUpdateImage(input: { imageTypeRef: \"" + imageTypeRef + "\" dataOwnerRef: \"" + dataOwnerRef
                + "\" svg: \"" + svg.replace("\"", "\\\"") + "\" }) }")
                .body("errors", nullValue()).extract().path("data.createOrUpdateImage");
    }

    private static String now() {
        return java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSZ").withZone(java.time.ZoneOffset.UTC).format(Instant.now());
    }

    private ValidatableResponse usedImage(String imageTypeRef, String dataOwnerRef) {
        return graphql("{ usedImage(imageTypeRef: \"" + imageTypeRef + "\" dataOwnerRef: \"" + dataOwnerRef + "\") "
                + "{ netexId imageTypeRef dataOwnerRef svg version } }");
    }

    private void imageType(String netexId, String code) {
        ImageType type = new ImageType();
        type.setNetexId(netexId);
        type.setVersion(1);
        type.setValidBetween(new ValidBetween(Instant.now().minusSeconds(60)));
        type.setCode(code);
        type.setName(new EmbeddableMultilingualString("Name " + code));
        type.setDescription(new EmbeddableMultilingualString("Description " + code));
        imageTypeRepository.save(type);
    }

    private void image(String netexId, String imageTypeRef, String dataOwnerRef, String svg) {
        Image image = new Image();
        image.setNetexId(netexId);
        image.setVersion(1);
        image.setValidBetween(new ValidBetween(Instant.now().minusSeconds(60)));
        image.setImageTypeRef(imageTypeRef);
        image.setDataOwnerRef(dataOwnerRef);
        image.setSvg(svg);
        imageRepository.save(image);
    }

    private ValidatableResponse graphql(String query) {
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
