package org.rutebanken.sobek.rest.graphql;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;

/** The custom properties of a vehicle are fields of their own in GraphQL (and key values in NeTEx only). */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class VehicleCustomPropertiesGraphQLTest {

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        RestAssured.port = port;
    }

    @Test
    @DisplayName("The custom properties are written to a vehicle and read back")
    void customPropertiesAreWrittenAndReadBack() {
        String id = createVehicle("lifecycleStatus: DESTROYED mmsi: \"257123450\" phone: \"+4712345678\"");

        read(id)
                .body("errors", nullValue())
                .body("data.vehicles.content[0].lifecycleStatus", equalTo("DESTROYED"))
                .body("data.vehicles.content[0].mmsi", equalTo("257123450"))
                .body("data.vehicles.content[0].phone", equalTo("+4712345678"));
    }

    @Test
    @DisplayName("A new version has only what it is given: what is left out is removed")
    void newVersionKeepsOnlyWhatIsGiven() {
        String id = createVehicle("lifecycleStatus: ACTIVE mmsi: \"257123450\" phone: \"+4712345678\"");

        graphql("mutation { createOrUpdateVehicle(input: { netexId: \"" + id + "\" registrationNumber: \"CPV1\" "
                + "phone: \"+4799999999\" dataOwnerRef: \"AKT\" }) }")
                .body("errors", nullValue());

        read(id)
                .body("data.vehicles.content[0].phone", equalTo("+4799999999"))
                .body("data.vehicles.content[0].lifecycleStatus", nullValue())
                .body("data.vehicles.content[0].mmsi", nullValue());
    }

    @Test
    @DisplayName("A stale key value of a custom property on the previous version is not carried to the new version")
    void staleCustomPropertyKeyValuesAreNotCarriedToANewVersion() {
        String id = createVehicle("phone: \"+4712345678\"");
        insertKeyValue(id, "Phone", "stale");
        insertKeyValue(id, "colour", "red");

        graphql("mutation { createOrUpdateVehicle(input: { netexId: \"" + id + "\" registrationNumber: \"CPV1\" "
                + "phone: \"+4799999999\" dataOwnerRef: \"AKT\" }) }")
                .body("errors", nullValue());

        assertThat(jdbc.queryForList("SELECT kv.key FROM vehicle v"
                + " JOIN vehicle_key_values j ON j.vehicle_id = v.id"
                + " JOIN key_value kv ON kv.id = j.key_values_id WHERE v.netex_id = ? AND v.version = 2", String.class, id))
                .contains("colour")
                .doesNotContain("Phone");
        read(id).body("data.vehicles.content[0].phone", equalTo("+4799999999"));
    }

    private void insertKeyValue(String netexId, String key, String value) {
        Long keyValueId = jdbc.queryForObject("SELECT nextval('key_value_seq')", Long.class);
        jdbc.update("INSERT INTO key_value (id, key, value) VALUES (?, ?, ?)", keyValueId, key, value);
        jdbc.update("INSERT INTO vehicle_key_values (vehicle_id, key_values_id) "
                + "SELECT id, ? FROM vehicle WHERE netex_id = ? AND version = 1", keyValueId, netexId);
    }

    private String createVehicle(String fields) {
        return graphql("mutation { createOrUpdateVehicle(input: { registrationNumber: \"CPV1\" " + fields + " dataOwnerRef: \"AKT\" }) }")
                .body("errors", nullValue())
                .extract().path("data.createOrUpdateVehicle");
    }

    private ValidatableResponse read(String netexId) {
        return graphql("{ vehicles(filter: { netexIds: [\"" + netexId + "\"] dataOwnerRef: \"AKT\" }) "
                + "{ content { lifecycleStatus mmsi phone } } }");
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
