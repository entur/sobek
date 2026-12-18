package org.rutebanken.sobek.rest.graphql;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;

/** The custom properties of a vehicle type are fields of their own in GraphQL (and key values in NeTEx only). */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class VehicleTypeCustomPropertiesGraphQLTest {

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        RestAssured.port = port;
    }

    @Test
    @DisplayName("The custom properties are written to a vehicle type and read back")
    void customPropertiesAreWrittenAndReadBack() {
        String id = createVehicleType("draft: 2.5 navigationAreaClass: \"C\" truckCapacity: 12 smallVehicleCapacity: 40 "
                + "busClass: CLASS_3 maxAxleLoad: 11.5 maxCargoWeight: 3000");

        read(id)
                .body("errors", nullValue())
                .body("data.vehicleTypes.content[0].draft", equalTo(2.5f))
                .body("data.vehicleTypes.content[0].navigationAreaClass", equalTo("C"))
                .body("data.vehicleTypes.content[0].truckCapacity", equalTo(12))
                .body("data.vehicleTypes.content[0].smallVehicleCapacity", equalTo(40))
                .body("data.vehicleTypes.content[0].busClass", equalTo("CLASS_3"))
                .body("data.vehicleTypes.content[0].maxAxleLoad", equalTo(11.5f))
                .body("data.vehicleTypes.content[0].maxCargoWeight", equalTo(3000f));
    }

    @Test
    @DisplayName("A new version has only what it is given: what is left out is removed")
    void newVersionKeepsOnlyWhatIsGiven() {
        String id = createVehicleType("draft: 2.5 navigationAreaClass: \"C\" truckCapacity: 12 busClass: CLASS_A");

        graphql("mutation { createOrUpdateVehicleType(input: { netexId: \"" + id + "\" name: { value: \"Custom test\" lang: \"en\" } transportMode: BUS "
                + "draft: 3 dataOwnerRef: \"AKT\" }) }")
                .body("errors", nullValue());

        read(id)
                .body("data.vehicleTypes.content[0].draft", equalTo(3f))
                .body("data.vehicleTypes.content[0].navigationAreaClass", nullValue())
                .body("data.vehicleTypes.content[0].truckCapacity", nullValue())
                .body("data.vehicleTypes.content[0].smallVehicleCapacity", nullValue())
                .body("data.vehicleTypes.content[0].busClass", nullValue())
                .body("data.vehicleTypes.content[0].maxAxleLoad", nullValue())
                .body("data.vehicleTypes.content[0].maxCargoWeight", nullValue());
    }

    @Test
    @DisplayName("A stale key value of a custom property on the previous version is not carried to the new version")
    void staleCustomPropertyKeyValuesAreNotCarriedToANewVersion() {
        String id = createVehicleType("draft: 2.5");
        insertKeyValue(id, "Draft", "9");
        insertKeyValue(id, "colour", "red");

        graphql("mutation { createOrUpdateVehicleType(input: { netexId: \"" + id + "\" name: { value: \"Custom test\" lang: \"en\" } transportMode: BUS "
                + "draft: 3 dataOwnerRef: \"AKT\" }) }")
                .body("errors", nullValue());

        assertThat(jdbc.queryForList("SELECT kv.key FROM vehicle_type vt"
                + " JOIN vehicle_type_key_values j ON j.vehicle_type_id = vt.id"
                + " JOIN key_value kv ON kv.id = j.key_values_id WHERE vt.netex_id = ? AND vt.version = 2", String.class, id))
                .contains("colour")
                .doesNotContain("Draft");
        read(id).body("data.vehicleTypes.content[0].draft", equalTo(3f));
    }

    private void insertKeyValue(String netexId, String key, String value) {
        Long keyValueId = jdbc.queryForObject("SELECT nextval('key_value_seq')", Long.class);
        jdbc.update("INSERT INTO key_value (id, key, value) VALUES (?, ?, ?)", keyValueId, key, value);
        jdbc.update("INSERT INTO vehicle_type_key_values (vehicle_type_id, key_values_id) "
                + "SELECT id, ? FROM vehicle_type WHERE netex_id = ? AND version = 1", keyValueId, netexId);
    }

    private String createVehicleType(String fields) {
        return graphql("mutation { createOrUpdateVehicleType(input: { name: { value: \"Custom test\" lang: \"en\" } transportMode: BUS vehicleTypeKind: PHYSICAL "
                + fields + " dataOwnerRef: \"AKT\" }) }")
                .body("errors", nullValue())
                .extract().path("data.createOrUpdateVehicleType");
    }

    private ValidatableResponse read(String netexId) {
        return graphql("{ vehicleTypes(filter: { netexIds: [\"" + netexId + "\"] dataOwnerRef: \"AKT\" vehicleTypeKind: PHYSICAL }) "
                + "{ content { draft navigationAreaClass truckCapacity smallVehicleCapacity busClass maxAxleLoad maxCargoWeight } } }");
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
