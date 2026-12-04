package org.rutebanken.sobek.rest.graphql;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * An object that was created with an id from another codespace has that id as the key value imported-id. Every new
 * version of the object, whatever GraphQL mutation made it, must still have it (and any other key value the previous
 * version had that the mutation does not set itself).
 * <p>
 * The key values are read with SQL: the GraphQL schema does not expose them for all types, and for those that do the
 * collection cannot be resolved after the session is gone.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class KeyValuesKeptOnMutationsIT {

    private static final String IMPORTED_ID = "imported-id";
    private static final String DEACTIVATE_AT = "2099-01-01T00:00:00.000+0000";
    private static final Pattern IMPORTED_OBJECT_ID = Pattern.compile("<(?:VehicleType|DeckPlan)\\s[^>]*?\\bid=\"([^\"]+)\"");

    @LocalServerPort int port;

    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        RestAssured.port = port;
    }

    // --- vehicle type ---

    @Test
    @DisplayName("A vehicle type keeps its imported-id when updated by Sobek's id, updated by the external id, and deactivated")
    void vehicleType() {
        String externalId = "EXT:VehicleType:" + unique();
        String id = createVehicleType(externalId, "First name");
        assertThat(keyValues("vehicle_type", id, 1)).containsEntry(IMPORTED_ID, externalId);

        createVehicleType(id, "Updated by Sobek's id");
        assertThat(keyValues("vehicle_type", id, 2)).containsEntry(IMPORTED_ID, externalId);

        assertThat(createVehicleType(externalId, "Updated by the external id")).isEqualTo(id);
        assertThat(keyValues("vehicle_type", id, 3)).containsEntry(IMPORTED_ID, externalId);

        deactivate("deactivateVehicleType", id, 3);
        assertThat(keyValues("vehicle_type", id, 4)).containsEntry(IMPORTED_ID, externalId);
    }

    @Test
    @DisplayName("A vehicle type given a key value by GraphQL keeps the other key values of the previous version")
    void vehicleType_otherKeyValuesAreKept() {
        String externalId = "EXT:VehicleType:" + unique();
        String id = createVehicleType(externalId, "First name");
        jdbcInsertKeyValue("vehicle_type", id, 1, "colour", "red");

        createVehicleType(id, "Second name");

        assertThat(keyValues("vehicle_type", id, 2)).containsEntry(IMPORTED_ID, externalId).containsEntry("colour", "red");
    }

    @Test
    @DisplayName("A vehicle type that was imported keeps its imported-id when updated through GraphQL")
    void vehicleType_importedThenUpdated() throws Exception {
        String externalId = "EXT:VehicleType:" + unique();
        String id = importObject("/fixtures/vehicle-type-import-with-id.xml", externalId, "?vehicleTypeKind=PHYSICAL");
        assertThat(keyValues("vehicle_type", id, 1)).containsEntry(IMPORTED_ID, externalId);

        createVehicleType(id, "Updated through GraphQL");

        assertThat(keyValues("vehicle_type", id, 2)).containsEntry(IMPORTED_ID, externalId);
    }

    // --- vehicle ---

    @Test
    @DisplayName("A vehicle keeps its imported-id when updated by Sobek's id, updated by the external id, and deactivated")
    void vehicle() {
        String type = createVehicleType(null, "Type of the vehicle");
        String externalId = "EXT:Vehicle:" + unique();
        String id = createVehicle(externalId, type, "First name");
        assertThat(keyValues("vehicle", id, 1)).containsEntry(IMPORTED_ID, externalId);

        createVehicle(id, type, "Updated by Sobek's id");
        assertThat(keyValues("vehicle", id, 2)).containsEntry(IMPORTED_ID, externalId);

        assertThat(createVehicle(externalId, type, "Updated by the external id")).isEqualTo(id);
        assertThat(keyValues("vehicle", id, 3)).containsEntry(IMPORTED_ID, externalId);

        deactivate("deactivateVehicle", id, 3);
        assertThat(keyValues("vehicle", id, 4)).containsEntry(IMPORTED_ID, externalId);
    }

    // --- deck plan ---

    @Test
    @DisplayName("A deck plan keeps its imported-id when updated by Sobek's id, updated by the external id, and deactivated")
    void deckPlan() {
        String externalId = "EXT:DeckPlan:" + unique();
        String id = createDeckPlan(externalId, "First name");
        assertThat(keyValues("deck_plan", id, 1)).containsEntry(IMPORTED_ID, externalId);

        createDeckPlan(id, "Updated by Sobek's id");
        assertThat(keyValues("deck_plan", id, 2)).containsEntry(IMPORTED_ID, externalId);

        assertThat(createDeckPlan(externalId, "Updated by the external id")).isEqualTo(id);
        assertThat(keyValues("deck_plan", id, 3)).containsEntry(IMPORTED_ID, externalId);

        deactivate("deactivateDeckPlan", id, 3);
        assertThat(keyValues("deck_plan", id, 4)).containsEntry(IMPORTED_ID, externalId);
    }

    @Test
    @DisplayName("A deck plan that was imported keeps its imported-id when updated through GraphQL")
    void deckPlan_importedThenUpdated() throws Exception {
        String externalId = "EXT:DeckPlan:" + unique();
        String id = importObject("/fixtures/deck-plan-import-with-id.xml", externalId, "?vehicleTypeKind=PHYSICAL");
        assertThat(keyValues("deck_plan", id, 1)).containsEntry(IMPORTED_ID, externalId);

        createDeckPlan(id, "Updated through GraphQL");

        assertThat(keyValues("deck_plan", id, 2)).containsEntry(IMPORTED_ID, externalId);
    }

    // --- vehicle type subtypes: copied through the subclass mappings of VersionCopyMapper ---

    @Test
    @DisplayName("A train element keeps its imported-id when updated and deactivated")
    void trainElement() {
        String externalId = "EXT:TrainElement:" + unique();
        String id = createRailType(externalId, "subtype: TRAIN_ELEMENT trainElementType: CARRIAGE");
        assertThat(id).startsWith("NMR:TrainElement:");
        assertThat(keyValues("vehicle_type", id, 1)).containsEntry(IMPORTED_ID, externalId);

        createRailType(id, "subtype: TRAIN_ELEMENT trainElementType: BUFFET_CAR");
        assertThat(keyValues("vehicle_type", id, 2)).containsEntry(IMPORTED_ID, externalId);

        deactivate("deactivateVehicleType", id, 2);
        assertThat(keyValues("vehicle_type", id, 3)).containsEntry(IMPORTED_ID, externalId);
    }

    @Test
    @DisplayName("A train keeps its imported-id when updated by Sobek's id, updated by the external id, and deactivated")
    void train() {
        String element = createRailType(null, "subtype: TRAIN_ELEMENT trainElementType: CARRIAGE");
        String components = "trainComponents: [ { trainElement: { netexId: \"" + element + "\" } } ]";
        String externalId = "EXT:Train:" + unique();
        String id = createRailType(externalId, "subtype: TRAIN numberOfCars: 1 trainSizeType: SHORT " + components);
        assertThat(id).startsWith("NMR:Train:");
        assertThat(keyValues("vehicle_type", id, 1)).containsEntry(IMPORTED_ID, externalId);

        createRailType(id, "subtype: TRAIN numberOfCars: 1 trainSizeType: SHORT " + components);
        assertThat(keyValues("vehicle_type", id, 2)).containsEntry(IMPORTED_ID, externalId);

        assertThat(createRailType(externalId, "subtype: TRAIN numberOfCars: 1 trainSizeType: SHORT " + components)).isEqualTo(id);
        assertThat(keyValues("vehicle_type", id, 3)).containsEntry(IMPORTED_ID, externalId);

        deactivate("deactivateVehicleType", id, 3);
        assertThat(keyValues("vehicle_type", id, 4)).containsEntry(IMPORTED_ID, externalId);
    }

    @Test
    @DisplayName("A compound train keeps its imported-id when updated by Sobek's id, updated by the external id, and deactivated")
    void compoundTrain() {
        String train = createRailType(null, "subtype: TRAIN numberOfCars: 1 trainSizeType: SHORT");
        String components = "compoundTrainComponents: [ { train: { netexId: \"" + train + "\" } } ]";
        String externalId = "EXT:CompoundTrain:" + unique();
        String id = createRailType(externalId, "subtype: COMPOUND_TRAIN " + components);
        assertThat(id).startsWith("NMR:CompoundTrain:");
        assertThat(keyValues("vehicle_type", id, 1)).containsEntry(IMPORTED_ID, externalId);

        createRailType(id, "subtype: COMPOUND_TRAIN " + components);
        assertThat(keyValues("vehicle_type", id, 2)).containsEntry(IMPORTED_ID, externalId);

        assertThat(createRailType(externalId, "subtype: COMPOUND_TRAIN " + components)).isEqualTo(id);
        assertThat(keyValues("vehicle_type", id, 3)).containsEntry(IMPORTED_ID, externalId);

        deactivate("deactivateVehicleType", id, 3);
        assertThat(keyValues("vehicle_type", id, 4)).containsEntry(IMPORTED_ID, externalId);
    }

    @Test
    @DisplayName("The passenger capacity of a vehicle type keeps its imported-id, in rows of its own for every version of the type")
    void passengerCapacity() throws Exception {
        String externalId = "EXT:VehicleType:" + unique();
        String id = importObject("/fixtures/vehicle-type-import-with-external-capacity-id.xml", externalId, "?vehicleTypeKind=PHYSICAL");
        String capacityImportedId = "EXT:PassengerCapacity:" + externalId;
        assertThat(capacitiesWithImportedId(capacityImportedId)).isEqualTo(1);

        deactivate("deactivateVehicleType", id, 1);

        assertThat(keyValues("vehicle_type", id, 2)).containsEntry(IMPORTED_ID, externalId);
        assertThat(capacitiesWithImportedId(capacityImportedId)).as("one capacity row with the imported-id per version").isEqualTo(2);
    }

    // --- fleet ---

    @Test
    @DisplayName("A fleet keeps its imported-id through every mutation, and the key values the update gives replace only the same keys")
    void fleet() {
        String type = createVehicleType(null, "Type of the fleet");
        String vehicle = createVehicle(null, type, "Vehicle of the fleet");
        String externalId = "EXT:Fleet:" + unique();
        String id = graphql("mutation { createOrUpdateFleet(input: { fleetKind: PHYSICAL netexId: \"" + externalId + "\" name: { value: \"First name\" lang: \"en\" } "
                + "keyValues: [ { key: \"garage\" value: \"North\" } { key: \"depot\" value: \"D1\" } ] dataOwnerRef: \"AKT\" }) }")
                .body("errors", nullValue())
                .extract().path("data.createOrUpdateFleet");
        assertThat(keyValues("fleet", id, 1)).containsEntry(IMPORTED_ID, externalId).containsEntry("garage", "North").containsEntry("depot", "D1");

        // The update sets the garage only: imported-id and depot are the previous version's, kept
        graphql("mutation { createOrUpdateFleet(input: { netexId: \"" + id + "\" name: { value: \"Second name\" lang: \"en\" } "
                + "keyValues: [ { key: \"garage\" value: \"South\" } ] dataOwnerRef: \"AKT\" }) }")
                .body("errors", nullValue());
        assertThat(keyValues("fleet", id, 2)).containsEntry(IMPORTED_ID, externalId).containsEntry("garage", "South").containsEntry("depot", "D1");

        // An update that gives no key values keeps all of them
        graphql("mutation { createOrUpdateFleet(input: { netexId: \"" + externalId + "\" name: { value: \"Third name\" lang: \"en\" } dataOwnerRef: \"AKT\" }) }")
                .body("errors", nullValue());
        assertThat(keyValues("fleet", id, 3)).containsEntry(IMPORTED_ID, externalId).containsEntry("garage", "South").containsEntry("depot", "D1");

        graphql("mutation { addToFleet(input: { fleetNetexId: \"" + id + "\" vehicles: [ { netexId: \"" + vehicle + "\" } ] }) }")
                .body("errors", nullValue());
        assertThat(keyValues("fleet", id, 4)).containsEntry(IMPORTED_ID, externalId).containsEntry("garage", "South");

        graphql("mutation { removeFromFleet(input: { fleetNetexId: \"" + id + "\" vehicles: [ { netexId: \"" + vehicle + "\" } ] }) }")
                .body("errors", nullValue());
        assertThat(keyValues("fleet", id, 5)).containsEntry(IMPORTED_ID, externalId).containsEntry("garage", "South");

        graphql("mutation { shareFleet(input: { fleetNetexId: \"" + id + "\" everyone: true }) }")
                .body("errors", nullValue());
        assertThat(keyValues("fleet", id, 6)).containsEntry(IMPORTED_ID, externalId).containsEntry("garage", "South");

        graphql("mutation { unshareFleet(input: { fleetNetexId: \"" + id + "\" everyone: true }) }")
                .body("errors", nullValue());
        assertThat(keyValues("fleet", id, 7)).containsEntry(IMPORTED_ID, externalId).containsEntry("garage", "South");

        deactivate("deactivateFleet", id, 7);
        assertThat(keyValues("fleet", id, 8)).containsEntry(IMPORTED_ID, externalId).containsEntry("garage", "South").containsEntry("depot", "D1");
    }

    // --- helpers ---

    private static long unique() {
        return 800_000_000L + (System.nanoTime() % 100_000_000L);
    }

    private String createVehicleType(String netexId, String name) {
        return graphql("mutation { createOrUpdateVehicleType(input: { " + idField(netexId)
                + "name: { value: \"" + name + "\" lang: \"en\" } transportMode: BUS vehicleTypeKind: PHYSICAL dataOwnerRef: \"AKT\" }) }")
                .body("errors", nullValue())
                .extract().path("data.createOrUpdateVehicleType");
    }

    /** A physical vehicle type of one of the train subtypes, with the subtype and the fields that go with it. */
    private String createRailType(String netexId, String subtypeFields) {
        return graphql("mutation { createOrUpdateVehicleType(input: { " + idField(netexId)
                + "name: { value: \"Rail type\" lang: \"en\" } transportMode: RAIL vehicleTypeKind: PHYSICAL " + subtypeFields + " dataOwnerRef: \"AKT\" }) }")
                .body("errors", nullValue())
                .extract().path("data.createOrUpdateVehicleType");
    }

    private long capacitiesWithImportedId(String importedId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM passenger_capacity pc"
                + " JOIN passenger_capacity_key_values j ON j.passenger_capacity_id = pc.id"
                + " JOIN key_value kv ON kv.id = j.key_values_id"
                + " WHERE kv.key = 'imported-id' AND kv.value = ?", Long.class, importedId);
    }

    private String createVehicle(String netexId, String vehicleType, String name) {
        return graphql("mutation { createOrUpdateVehicle(input: { " + idField(netexId)
                + "name: { value: \"" + name + "\" lang: \"en\" } transportType: { netexId: \"" + vehicleType + "\" } dataOwnerRef: \"AKT\" }) }")
                .body("errors", nullValue())
                .extract().path("data.createOrUpdateVehicle");
    }

    private String createDeckPlan(String netexId, String name) {
        return graphql("mutation { createOrUpdateDeckPlan(input: { " + idField(netexId)
                + "name: { value: \"" + name + "\" lang: \"en\" } dataOwnerRef: \"AKT\" }) }")
                .body("errors", nullValue())
                .extract().path("data.createOrUpdateDeckPlan");
    }

    private static String idField(String netexId) {
        return netexId == null ? "" : "netexId: \"" + netexId + "\" ";
    }

    private void deactivate(String mutation, String netexId, long expectedVersion) {
        graphql("mutation { " + mutation + "(input: { netexId: \"" + netexId + "\" version: " + expectedVersion
                + " deactivateAt: \"" + DEACTIVATE_AT + "\" }) { netexId } }")
                .body("errors", nullValue());
    }

    /** Imports the fixture with the id, and gives the id Sobek assigned to the object. */
    private String importObject(String fixture, String id, String query) throws Exception {
        String xml;
        try (InputStream in = getClass().getResourceAsStream(fixture)) {
            xml = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("@ID@", id).replace("@RUN@", id.replaceAll("[^0-9]", ""));
        }
        io.restassured.response.Response response = given()
                .contentType("application/xml")
                .body(xml)
                .when()
                .post("/services/vehicles/netex" + query);
        assertThat(response.statusCode()).as("status of importing %s: %s", id, response.body().asString()).isEqualTo(200);
        Matcher matcher = IMPORTED_OBJECT_ID.matcher(response.body().asString());
        assertThat(matcher.find()).as("the imported object in the response").isTrue();
        assertThat(matcher.group(1)).startsWith("NMR:");
        return matcher.group(1);
    }

    /** The key values of one version of the object. The version must exist: a missing one is a failure, not an empty map. */
    private Map<String, String> keyValues(String table, String netexId, long version) {
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE netex_id = ? AND version = ?", Long.class, netexId, version))
                .as("version %s of %s %s", version, table, netexId)
                .isEqualTo(1);
        Map<String, String> result = new HashMap<>();
        jdbcTemplate.query(
                "SELECT kv.key, kv.value FROM " + table + " o"
                        + " JOIN " + table + "_key_values j ON j." + table + "_id = o.id"
                        + " JOIN key_value kv ON kv.id = j.key_values_id"
                        + " WHERE o.netex_id = ? AND o.version = ?",
                rs -> {
                    result.put(rs.getString(1), rs.getString(2));
                },
                netexId, version);
        return result;
    }

    /** Gives a version of an object a key value, as a client of another API (an import) would have. */
    private void jdbcInsertKeyValue(String table, String netexId, long version, String key, String value) {
        Long keyValueId = jdbcTemplate.queryForObject("SELECT nextval('key_value_seq')", Long.class);
        jdbcTemplate.update("INSERT INTO key_value (id, key, value) VALUES (?, ?, ?)", keyValueId, key, value);
        jdbcTemplate.update("INSERT INTO " + table + "_key_values (" + table + "_id, key_values_id) "
                + "SELECT id, ? FROM " + table + " WHERE netex_id = ? AND version = ?", keyValueId, netexId, version);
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
