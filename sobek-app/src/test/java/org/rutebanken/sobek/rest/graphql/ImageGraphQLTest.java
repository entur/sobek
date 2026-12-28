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

/**
 * The image queries: imageTypes, images and usedImage. The data is created through the repositories, as the mutations
 * are tested elsewhere. The tests run as a user of the organisation AKT.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class ImageGraphQLTest {

    @LocalServerPort
    int port;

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
