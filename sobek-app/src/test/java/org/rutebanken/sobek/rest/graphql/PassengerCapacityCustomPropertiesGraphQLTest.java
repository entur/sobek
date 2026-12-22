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

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;

/** The custom property of a passenger capacity is a field of its own in GraphQL (and a key value in NeTEx only). */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class PassengerCapacityCustomPropertiesGraphQLTest {

    private static final Pattern IMPORTED_VEHICLE_TYPE_ID = Pattern.compile("<VehicleType\\s[^>]*?\\bid=\"([^\"]+)\"");

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        RestAssured.port = port;
    }

    @Test
    @DisplayName("The maximum capacity is written to a passenger capacity and read back")
    void maximumCapacityIsWrittenAndReadBack() {
        String id = createVehicleType("passengerCapacity: { totalCapacity: 50 maximumCapacity: 80 }");

        read(id)
                .body("errors", nullValue())
                .body("data.vehicleTypes.content[0].passengerCapacity.totalCapacity", equalTo(50))
                .body("data.vehicleTypes.content[0].passengerCapacity.maximumCapacity", equalTo(80));
    }

    @Test
    @DisplayName("A capacity without a maximum capacity reads null")
    void capacityWithoutMaximumCapacityReadsNull() {
        String id = createVehicleType("passengerCapacity: { totalCapacity: 50 }");

        read(id)
                .body("errors", nullValue())
                .body("data.vehicleTypes.content[0].passengerCapacity.totalCapacity", equalTo(50))
                .body("data.vehicleTypes.content[0].passengerCapacity.maximumCapacity", nullValue());
    }

    @Test
    @DisplayName("A new version has only what it is given: a left out maximum capacity is cleared")
    void newVersionWithoutMaximumCapacityClearsIt() {
        String id = createVehicleType("passengerCapacity: { totalCapacity: 50 maximumCapacity: 80 }");

        updateVehicleType(id, "passengerCapacity: { totalCapacity: 60 }");

        read(id)
                .body("data.vehicleTypes.content[0].passengerCapacity.totalCapacity", equalTo(60))
                .body("data.vehicleTypes.content[0].passengerCapacity.maximumCapacity", nullValue());
    }

    @Test
    @DisplayName("An imported maximum capacity key value is the field of the capacity and is not kept as a key value")
    void importedMaximumCapacityKeyValueIsAFieldAndNotAKeyValue() throws Exception {
        String id = importVehicleType("/fixtures/vehicle-type-import-with-maximum-capacity-key-value.xml", "EXT:VehicleType:" + (800_000_000L + System.nanoTime() % 100_000_000L));

        assertThat(jdbc.queryForList("SELECT kv.key FROM vehicle_type vt"
                + " JOIN passenger_capacity pc ON pc.id = vt.passenger_capacity_id"
                + " JOIN passenger_capacity_key_values j ON j.passenger_capacity_id = pc.id"
                + " JOIN key_value kv ON kv.id = j.key_values_id WHERE vt.netex_id = ? AND vt.version = 1", String.class, id))
                .contains("colour")
                .doesNotContain("MaximumCapacity");
        read(id).body("data.vehicleTypes.content[0].passengerCapacity.maximumCapacity", equalTo(80));
    }

    private String importVehicleType(String fixture, String externalId) throws Exception {
        String xml;
        try (InputStream in = getClass().getResourceAsStream(fixture)) {
            xml = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("@ID@", externalId);
        }
        var response = given()
                .contentType("application/xml")
                .body(xml)
                .when()
                .post("/services/vehicles/netex?vehicleTypeKind=PHYSICAL");
        assertThat(response.statusCode()).as("status of the import: %s", response.body().asString()).isEqualTo(200);
        Matcher matcher = IMPORTED_VEHICLE_TYPE_ID.matcher(response.body().asString());
        assertThat(matcher.find()).as("the imported vehicle type in the response").isTrue();
        return matcher.group(1);
    }

    private String createVehicleType(String fields) {
        return graphql("mutation { createOrUpdateVehicleType(input: { name: { value: \"Capacity test\" lang: \"en\" } transportMode: BUS vehicleTypeKind: PHYSICAL "
                + fields + " dataOwnerRef: \"AKT\" }) }")
                .body("errors", nullValue())
                .extract().path("data.createOrUpdateVehicleType");
    }

    private void updateVehicleType(String id, String fields) {
        graphql("mutation { createOrUpdateVehicleType(input: { netexId: \"" + id + "\" name: { value: \"Capacity test\" lang: \"en\" } transportMode: BUS "
                + fields + " dataOwnerRef: \"AKT\" }) }")
                .body("errors", nullValue());
    }

    private ValidatableResponse read(String netexId) {
        return graphql("{ vehicleTypes(filter: { netexIds: [\"" + netexId + "\"] dataOwnerRef: \"AKT\" vehicleTypeKind: PHYSICAL }) "
                + "{ content { passengerCapacity { totalCapacity maximumCapacity } } } }");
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
