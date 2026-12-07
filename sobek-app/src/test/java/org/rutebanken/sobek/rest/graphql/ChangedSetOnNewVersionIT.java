package org.rutebanken.sobek.rest.graphql;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * "changed" says when an object was last changed, so every version has it set: a first version has it equal to when it was created.
 * It is read with SQL, per version, to see which version has it and which does not.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class ChangedSetOnNewVersionIT {

    private static final String DEACTIVATE_AT = "2099-01-01T00:00:00.000+0000";

    @LocalServerPort int port;

    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        RestAssured.port = port;
    }

    @Test
    @DisplayName("A deck plan has changed set on every version")
    void deckPlan() {
        String id = graphqlOk("mutation { createOrUpdateDeckPlan(input: { name: { value: \"One\" lang: \"en\" } dataOwnerRef: \"AKT\" }) }")
                .extract().path("data.createOrUpdateDeckPlan");
        assertThat(changed("deck_plan", id, 1)).as("first version").isNotNull();

        graphqlOk("mutation { createOrUpdateDeckPlan(input: { netexId: \"" + id + "\" name: { value: \"Two\" lang: \"en\" } dataOwnerRef: \"AKT\" }) }");
        assertThat(changed("deck_plan", id, 1)).as("old version").isNotNull();
        assertThat(changed("deck_plan", id, 2)).as("new version").isNotNull();

        graphqlOk("mutation { deactivateDeckPlan(input: { netexId: \"" + id + "\" version: 2 deactivateAt: \"" + DEACTIVATE_AT + "\" }) { netexId } }");
        assertThat(changed("deck_plan", id, 3)).as("deactivated version").isNotNull();
    }

    @Test
    @DisplayName("A vehicle type has changed set on every version")
    void vehicleType() {
        String id = createVehicleType(null, "One");
        assertThat(changed("vehicle_type", id, 1)).as("first version").isNotNull();

        createVehicleType(id, "Two");
        assertThat(changed("vehicle_type", id, 1)).as("old version").isNotNull();
        assertThat(changed("vehicle_type", id, 2)).as("new version").isNotNull();
    }

    @Test
    @DisplayName("A vehicle and a fleet have changed set on every version, and the list queries return it")
    void vehicleFleetAndLists() {
        String type = createVehicleType(null, "Type");
        String vehicle = graphqlOk("mutation { createOrUpdateVehicle(input: { name: { value: \"One\" lang: \"en\" } transportType: { netexId: \"" + type + "\" } dataOwnerRef: \"AKT\" }) }")
                .extract().path("data.createOrUpdateVehicle");
        graphqlOk("mutation { createOrUpdateVehicle(input: { netexId: \"" + vehicle + "\" name: { value: \"Two\" lang: \"en\" } transportType: { netexId: \"" + type + "\" } dataOwnerRef: \"AKT\" }) }");
        assertThat(changed("vehicle", vehicle, 1)).as("old vehicle").isNotNull();
        assertThat(changed("vehicle", vehicle, 2)).as("new vehicle").isNotNull();

        String fleet = graphqlOk("mutation { createOrUpdateFleet(input: { fleetKind: PHYSICAL name: { value: \"One\" lang: \"en\" } dataOwnerRef: \"AKT\" }) }")
                .extract().path("data.createOrUpdateFleet");
        graphqlOk("mutation { createOrUpdateFleet(input: { netexId: \"" + fleet + "\" name: { value: \"Two\" lang: \"en\" } dataOwnerRef: \"AKT\" }) }");
        assertThat(changed("fleet", fleet, 1)).as("old fleet").isNotNull();
        assertThat(changed("fleet", fleet, 2)).as("new fleet").isNotNull();

        // The list queries return the current version
        List<Map<String, Object>> vehicles = graphqlOk("{ vehicles(filter: { dataOwnerRef: \"AKT\" } size: 1000) { content { netexId version changed } } }")
                .extract().path("data.vehicles.content");
        assertThat(vehicles).filteredOn(v -> vehicle.equals(v.get("netexId"))).singleElement()
                .satisfies(v -> assertThat(v.get("changed")).as("changed in vehicles list").isNotNull());
        List<Map<String, Object>> fleets = graphqlOk("{ fleets(filter: { dataOwnerRef: \"AKT\" } size: 1000) { content { netexId version changed } } }")
                .extract().path("data.fleets.content");
        assertThat(fleets).filteredOn(f -> fleet.equals(f.get("netexId"))).singleElement()
                .satisfies(f -> assertThat(f.get("changed")).as("changed in fleets list").isNotNull());
    }

    @Test
    @DisplayName("The backfill migration gives a first version saved without changed the time it was created")
    void backfill() throws Exception {
        String id = graphqlOk("mutation { createOrUpdateDeckPlan(input: { name: { value: \"One\" lang: \"en\" } dataOwnerRef: \"AKT\" }) }")
                .extract().path("data.createOrUpdateDeckPlan");
        jdbcTemplate.update("UPDATE deck_plan SET changed = NULL WHERE netex_id = ?", id);
        assertThat(changed("deck_plan", id, 1)).isNull();

        String script;
        try (var in = getClass().getResourceAsStream("/db/migration/V25__Backfill_changed_on_first_version.sql")) {
            script = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        jdbcTemplate.execute(script);

        assertThat(jdbcTemplate.queryForObject("SELECT changed = created FROM deck_plan WHERE netex_id = ?", Boolean.class, id)).isTrue();
    }

    private String createVehicleType(String netexId, String name) {
        return graphqlOk("mutation { createOrUpdateVehicleType(input: { " + (netexId == null ? "" : "netexId: \"" + netexId + "\" ")
                + "name: { value: \"" + name + "\" lang: \"en\" } transportMode: BUS vehicleTypeKind: PHYSICAL dataOwnerRef: \"AKT\" }) }")
                .extract().path("data.createOrUpdateVehicleType");
    }

    private Object changed(String table, String netexId, long version) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT changed FROM " + table + " WHERE netex_id = ? AND version = ?", netexId, version);
        assertThat(rows).as("version " + version + " of " + netexId).hasSize(1);
        return rows.get(0).get("changed");
    }

    private ValidatableResponse graphqlOk(String query) {
        return given()
                .contentType(ContentType.JSON)
                .body("{\"query\": \"" + query.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"}")
                .when()
                .post("/services/vehicles/graphql")
                .then()
                .statusCode(200)
                .body("errors", nullValue());
    }
}
