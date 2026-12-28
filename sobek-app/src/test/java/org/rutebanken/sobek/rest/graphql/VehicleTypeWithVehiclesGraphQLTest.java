package org.rutebanken.sobek.rest.graphql;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.rutebanken.sobek.auth.AuthorizationService;
import org.rutebanken.sobek.model.authorization.OwnedEntity;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * saveVehicleTypeWithVehicles: a vehicle type and vehicles connected to it are saved in one operation, or not at all.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class VehicleTypeWithVehiclesGraphQLTest {

    private static final String OWNER = "AKT";

    @LocalServerPort
    int port;

    @MockitoSpyBean
    AuthorizationService authorizationService;

    @BeforeEach
    void setUp() {
        RestAssured.port = port;
    }

    @AfterEach
    void resetAuthorization() {
        org.mockito.Mockito.reset(authorizationService);
    }

    @Test
    @DisplayName("A new type is created together with new vehicles, which are connected to it")
    void createsNewTypeWithNewVehicles() {
        String name = unique("New type");

        ValidatableResponse response = save(typeInput(null, name, "PHYSICAL", OWNER),
                "[" + vehicleInput(null, "Bus one", OWNER) + " " + vehicleInput(null, "Bus two", OWNER) + "]", null);
        response.body("errors", nullValue()).body("data.saveVehicleTypeWithVehicles.vehicleTypeNetexId", not(emptyOrNullString()));

        String typeId = response.extract().path("data.saveVehicleTypeWithVehicles.vehicleTypeNetexId");
        List<String> vehicleIds = response.extract().path("data.saveVehicleTypeWithVehicles.vehicleNetexIds");
        readVehicles(vehicleIds)
                .body("errors", nullValue())
                .body("data.vehicles.totalElements", equalTo(2))
                .body("data.vehicles.content.transportType.netexId", containsInAnyOrder(typeId, typeId));
    }

    @Test
    @DisplayName("Updating a type without sending vehicles keeps the vehicles that are connected to it")
    void updatesTypeAndKeepsVehiclesNotSent() {
        Created created = createTypeWith("Kept one", "Kept two");

        save(typeInput(created.typeId, created.typeName + " renamed", "PHYSICAL", OWNER), null, null)
                .body("errors", nullValue())
                .body("data.saveVehicleTypeWithVehicles.vehicleNetexIds", equalTo(List.of()));

        readType(created.typeId).body("data.vehicleTypes.content[0].version", equalTo("2"));
        readVehicles(created.vehicleIds)
                .body("data.vehicles.content.transportType.netexId", containsInAnyOrder(created.typeId, created.typeId));
    }

    @Test
    @DisplayName("Updating a type can add a new vehicle and update an existing one")
    void updatesTypeAndAddsAndUpdatesVehicles() {
        Created created = createTypeWith("Existing");
        String existing = created.vehicleIds.get(0);

        List<String> ids = save(typeInput(created.typeId, created.typeName, "PHYSICAL", OWNER),
                "[" + vehicleInput(existing, "Existing", OWNER, "registrationNumber: \"AB12345\"") + " " + vehicleInput(null, "Added", OWNER) + "]", null)
                .body("errors", nullValue())
                .extract().path("data.saveVehicleTypeWithVehicles.vehicleNetexIds");

        readVehicles(ids)
                .body("data.vehicles.totalElements", equalTo(2))
                .body("data.vehicles.content.transportType.netexId", containsInAnyOrder(created.typeId, created.typeId))
                .body("data.vehicles.content.registrationNumber", containsInAnyOrder("AB12345", null));
    }

    @Test
    @DisplayName("A vehicle that names a transport type of its own is rejected")
    void vehicleNamingAnotherTransportTypeIsRejected() {
        String other = createType();

        save(typeInput(null, unique("Strict type"), "PHYSICAL", OWNER),
                "[" + vehicleInput(null, "Confused", OWNER, "transportType: { netexId: \"" + other + "\" }") + "]", null)
                .body("errors[0].extensions.classification", equalTo("BAD_REQUEST"));
    }

    @Test
    @DisplayName("A contractual type with vehicles is rejected, and the type is not saved")
    void contractualTypeWithVehiclesIsRejectedAndNothingSaved() {
        String name = unique("Contractual");

        save(typeInput(null, name, "CONTRACTUAL", OWNER), "[" + vehicleInput(null, "Cannot", OWNER) + "]", null)
                .body("errors[0].extensions.classification", equalTo("BAD_REQUEST"));

        typeCount(name, "CONTRACTUAL").body("data.vehicleTypes.totalElements", equalTo(0));
    }

    @Test
    @DisplayName("A vehicle that is refused rolls back the new type")
    void invalidVehicleRollsBackTheType() {
        String name = unique("Rolled back");

        save(typeInput(null, name, "PHYSICAL", OWNER), "[" + vehicleInput(null, "Bad owner", "NOT-AN-OWNER") + "]", null)
                .body("errors[0].message", not(emptyOrNullString()));

        typeCount(name, "PHYSICAL").body("data.vehicleTypes.totalElements", equalTo(0));
    }

    @Test
    @DisplayName("A vehicle of a data owner the user cannot edit rolls everything back")
    void vehicleWithoutRightsRollsBackEverything() {
        String name = unique("Not allowed");
        actAsOwnerOnly();

        save(typeInput(null, name, "PHYSICAL", OWNER), "[" + vehicleInput(null, "Foreign", "RUT") + "]", null)
                .body("errors[0].extensions.classification", equalTo("FORBIDDEN"));

        typeCount(name, "PHYSICAL").body("data.vehicleTypes.totalElements", equalTo(0));
    }

    @Test
    @DisplayName("A vehicle of another data owner than the type is rejected, and nothing is saved")
    void vehicleOfAnotherDataOwnerThanTheTypeIsRejected() {
        String name = unique("Mixed owners");
        doNothing().when(authorizationService).verifyCanEditEntities(any());

        save(typeInput(null, name, "PHYSICAL", OWNER), "[" + vehicleInput(null, "Other owner", "RUT") + "]", null)
                .body("errors[0].extensions.classification", equalTo("BAD_REQUEST"))
                .body("errors[0].message", containsString("data owner"));

        typeCount(name, "PHYSICAL").body("data.vehicleTypes.totalElements", equalTo(0));
    }

    @Test
    @DisplayName("A vehicle in removeVehicles is detached: it gets a new version without a transport type, and the others stay")
    void detachesNamedVehicle() {
        Created created = createTypeWith("Stays", "Leaves");
        String leaves = created.vehicleIds.get(1);

        save(typeInput(created.typeId, created.typeName, "PHYSICAL", OWNER), null, "[\"" + leaves + "\"]")
                .body("errors", nullValue());

        readVehicles(List.of(leaves))
                .body("data.vehicles.content[0].version", equalTo("2"))
                .body("data.vehicles.content[0].transportType", nullValue());
        readVehicles(List.of(created.vehicleIds.get(0)))
                .body("data.vehicles.content[0].transportType.netexId", equalTo(created.typeId));
    }

    @Test
    @DisplayName("The type can be updated, a vehicle added and a vehicle detached in one call")
    void updateAddAndDetachInOneCall() {
        Created created = createTypeWith("Kept", "Detached");
        String kept = created.vehicleIds.get(0);
        String detached = created.vehicleIds.get(1);

        String added = save(typeInput(created.typeId, created.typeName + " renamed", "PHYSICAL", OWNER), "[" + vehicleInput(null, "Added", OWNER) + "]",
                "[\"" + detached + "\"]")
                .body("errors", nullValue())
                .extract().<List<String>>path("data.saveVehicleTypeWithVehicles.vehicleNetexIds").get(0);

        readType(created.typeId).body("data.vehicleTypes.content[0].version", equalTo("2"));
        readVehicles(List.of(detached))
                .body("data.vehicles.totalElements", equalTo(1))
                .body("data.vehicles.content[0].version", equalTo("2"))
                .body("data.vehicles.content[0].transportType", nullValue());
        readVehicles(List.of(kept, added))
                .body("data.vehicles.content.transportType.netexId", containsInAnyOrder(created.typeId, created.typeId));
    }

    @Test
    @DisplayName("A detached vehicle stays a member of its fleet")
    void detachedVehicleKeepsItsFleet() {
        Created created = createTypeWith("In a fleet");
        String vehicle = created.vehicleIds.get(0);
        String fleet = graphql("mutation { createOrUpdateFleet(input: { fleetKind: PHYSICAL name: { value: \"" + unique("Fleet") + "\" lang: \"en\" } "
                + "members: [ { netexId: \"" + vehicle + "\" } ] dataOwnerRef: \"" + OWNER + "\" }) }")
                .body("errors", nullValue()).extract().path("data.createOrUpdateFleet");

        save(typeInput(created.typeId, created.typeName, "PHYSICAL", OWNER), null, "[\"" + vehicle + "\"]").body("errors", nullValue());

        graphql("{ fleets(filter: { netexIds: [\"" + fleet + "\"] dataOwnerRef: \"" + OWNER + "\" }) { content { members { netexId version } } } }")
                .body("data.fleets.content[0].members.netexId", equalTo(List.of(vehicle)))
                .body("data.fleets.content[0].members.version", equalTo(List.of("2")));
    }

    @Test
    @DisplayName("Removing a vehicle that is not on the type is rejected, and nothing in the call is saved")
    void removingVehicleThatIsNotOnTheTypeIsRejected() {
        Created created = createTypeWith("Mine");
        Created other = createTypeWith("Not mine");

        save(typeInput(created.typeId, created.typeName + " renamed", "PHYSICAL", OWNER), null, "[\"" + other.vehicleIds.get(0) + "\"]")
                .body("errors[0].extensions.classification", equalTo("BAD_REQUEST"));

        readType(created.typeId).body("data.vehicleTypes.content[0].version", equalTo("1"));
    }

    @Test
    @DisplayName("Removing a vehicle that does not exist is rejected")
    void removingUnknownVehicleIsRejected() {
        Created created = createTypeWith("Mine");

        save(typeInput(created.typeId, created.typeName, "PHYSICAL", OWNER), null, "[\"AKT:Vehicle:does-not-exist\"]")
                .body("errors[0].extensions.classification", equalTo("BAD_REQUEST"))
                .body("errors[0].message", containsString("not found"));
    }

    @Test
    @DisplayName("A vehicle that is both saved and removed in one call is rejected")
    void vehicleInBothListsIsRejected() {
        Created created = createTypeWith("Both");
        String vehicle = created.vehicleIds.get(0);

        save(typeInput(created.typeId, created.typeName, "PHYSICAL", OWNER), "[" + vehicleInput(vehicle, "Both", OWNER) + "]", "[\"" + vehicle + "\"]")
                .body("errors[0].extensions.classification", equalTo("BAD_REQUEST"));

        readType(created.typeId).body("data.vehicleTypes.content[0].version", equalTo("1"));
    }

    @Test
    @DisplayName("The same vehicle twice in vehicles is rejected")
    void sameVehicleTwiceInVehiclesIsRejected() {
        Created created = createTypeWith("Twice");
        String vehicle = created.vehicleIds.get(0);

        save(typeInput(created.typeId, created.typeName, "PHYSICAL", OWNER),
                "[" + vehicleInput(vehicle, "Twice", OWNER) + " " + vehicleInput(vehicle, "Twice again", OWNER) + "]", null)
                .body("errors[0].extensions.classification", equalTo("BAD_REQUEST"));

        readVehicles(List.of(vehicle)).body("data.vehicles.content[0].version", equalTo("1"));
    }

    @Test
    @DisplayName("removeVehicles on a type that is being created is rejected")
    void removeVehiclesWhenCreatingTypeIsRejected() {
        Created other = createTypeWith("Elsewhere");
        String name = unique("Creating");

        save(typeInput(null, name, "PHYSICAL", OWNER), null, "[\"" + other.vehicleIds.get(0) + "\"]")
                .body("errors[0].extensions.classification", equalTo("BAD_REQUEST"));

        typeCount(name, "PHYSICAL").body("data.vehicleTypes.totalElements", equalTo(0));
    }

    @Test
    @DisplayName("Detaching a vehicle of a data owner the user cannot edit rolls back the whole call")
    void detachingVehicleWithoutRightsRollsBackEverything() {
        Created created = createTypeWith("Mine to detach");
        // The vehicle is detached by a user who may edit the type, so the refusal has to come from the vehicle's own data owner
        doAnswer(invocation -> {
            ((Collection<?>) invocation.getArgument(0)).forEach(entity -> {
                if (entity instanceof org.rutebanken.sobek.model.vehicle.Vehicle) {
                    throw new AccessDeniedException("Not authorized to edit this vehicle");
                }
            });
            return null;
        }).when(authorizationService).verifyCanEditEntities(any());

        save(typeInput(created.typeId, created.typeName + " renamed", "PHYSICAL", OWNER), null, "[\"" + created.vehicleIds.get(0) + "\"]")
                .body("errors[0].extensions.classification", equalTo("FORBIDDEN"));

        org.mockito.Mockito.reset(authorizationService);
        readType(created.typeId).body("data.vehicleTypes.content[0].version", equalTo("1"));
        readVehicles(created.vehicleIds).body("data.vehicles.content[0].version", equalTo("1"));
    }

    @Test
    @DisplayName("The same vehicle given by its imported id and by its own id in vehicles is rejected")
    void sameVehicleByTwoIdsInVehiclesIsRejected() {
        Created created = createTypeWith("Placeholder");
        String alias = "EXT:Vehicle:" + UUID.randomUUID().toString().substring(0, 8);
        String own = createVehicleWithAlias(alias, created.typeId);

        save(typeInput(created.typeId, created.typeName, "PHYSICAL", OWNER),
                "[" + vehicleInput(alias, "By alias", OWNER) + " " + vehicleInput(own, "By own id", OWNER) + "]", null)
                .body("errors[0].extensions.classification", equalTo("BAD_REQUEST"))
                .body("errors[0].message", containsString("more than once"));
    }

    @Test
    @DisplayName("A vehicle saved by its own id and detached by its imported id is rejected")
    void vehicleSavedAndDetachedByTwoIdsIsRejected() {
        Created created = createTypeWith("Placeholder");
        String alias = "EXT:Vehicle:" + UUID.randomUUID().toString().substring(0, 8);
        String own = createVehicleWithAlias(alias, created.typeId);

        save(typeInput(created.typeId, created.typeName, "PHYSICAL", OWNER), "[" + vehicleInput(own, "Saved", OWNER) + "]", "[\"" + alias + "\"]")
                .body("errors[0].extensions.classification", equalTo("BAD_REQUEST"))
                .body("errors[0].message", containsString("both"));
    }

    @Test
    @DisplayName("A vehicle that is deactivated is not on the type any more, so it cannot be detached")
    void detachingDeactivatedVehicleIsRejected() {
        Created created = createTypeWith("Short lived");
        String vehicle = created.vehicleIds.get(0);
        graphql("mutation { deactivateVehicle(input: { netexId: \"" + vehicle + "\" version: 1 deactivateAt: \"" + java.time.Instant.now() + "\" }) { netexId } }")
                .body("errors", nullValue());

        save(typeInput(created.typeId, created.typeName, "PHYSICAL", OWNER), null, "[\"" + vehicle + "\"]")
                .body("errors[0].extensions.classification", equalTo("BAD_REQUEST"))
                .body("errors[0].message", containsString("deactivated"));
    }

    @Test
    @DisplayName("When an update is refused after the type is saved, the type and its vehicles are as they were")
    void refusedUpdateLeavesTypeAndVehiclesAsTheyWere() {
        Created created = createTypeWith("Stays put");
        String other = createType();

        save(typeInput(created.typeId, created.typeName + " renamed", "PHYSICAL", OWNER),
                "[" + vehicleInput(null, "Confused", OWNER, "transportType: { netexId: \"" + other + "\" }") + "]", null)
                .body("errors[0].extensions.classification", equalTo("BAD_REQUEST"))
                .body("errors[0].message", containsString("transport type"));

        readType(created.typeId).body("data.vehicleTypes.content[0].version", equalTo("1"));
        readVehicles(created.vehicleIds)
                .body("data.vehicles.content[0].version", equalTo("1"))
                .body("data.vehicles.content[0].transportType.netexId", equalTo(created.typeId));
    }

    // --- helpers ---

    /** Creates a vehicle on the type with an id from a codespace that is not Sobek's: Sobek gives it an id of its own and keeps this one as imported id. */
    private String createVehicleWithAlias(String alias, String typeId) {
        return graphql("mutation { createOrUpdateVehicle(input: { netexId: \"" + alias + "\" name: { value: \"Aliased\" lang: \"en\" } "
                + "transportType: { netexId: \"" + typeId + "\" } dataOwnerRef: \"" + OWNER + "\" }) }")
                .body("errors", nullValue())
                .extract().path("data.createOrUpdateVehicle");
    }

    private record Created(String typeId, String typeName, List<String> vehicleIds) {}

    private Created createTypeWith(String... vehicleNames) {
        String name = unique("Type");
        StringBuilder vehicles = new StringBuilder("[");
        for (String vehicleName : vehicleNames) {
            vehicles.append(vehicleInput(null, vehicleName, OWNER)).append(' ');
        }
        vehicles.append(']');
        ValidatableResponse response = save(typeInput(null, name, "PHYSICAL", OWNER), vehicles.toString(), null)
                .body("errors", nullValue());
        return new Created(response.extract().path("data.saveVehicleTypeWithVehicles.vehicleTypeNetexId"), name,
                response.extract().path("data.saveVehicleTypeWithVehicles.vehicleNetexIds"));
    }

    private String createType() {
        return graphql("mutation { createOrUpdateVehicleType(input: { name: { value: \"" + unique("Other type") + "\" lang: \"en\" } transportMode: BUS "
                + "vehicleTypeKind: PHYSICAL dataOwnerRef: \"" + OWNER + "\" }) }")
                .body("errors", nullValue())
                .extract().path("data.createOrUpdateVehicleType");
    }

    /** The fields of a VehicleTypeInput, without the braces. */
    private static String typeInput(String netexId, String name, String kind, String dataOwner) {
        return (netexId == null ? "" : "netexId: \"" + netexId + "\" ") + "name: { value: \"" + name + "\" lang: \"en\" } transportMode: BUS "
                + "vehicleTypeKind: " + kind + " dataOwnerRef: \"" + dataOwner + "\"";
    }

    /** One VehicleInput object. {@code extra} is added as it is. */
    private static String vehicleInput(String netexId, String name, String dataOwner, String... extra) {
        return "{ " + (netexId == null ? "" : "netexId: \"" + netexId + "\" ") + "name: { value: \"" + name + "\" lang: \"en\" } "
                + String.join(" ", extra) + " dataOwnerRef: \"" + dataOwner + "\" }";
    }

    private ValidatableResponse save(String typeFields, String vehiclesLiteral, String removeLiteral) {
        String query = "mutation { saveVehicleTypeWithVehicles(vehicleType: { " + typeFields + " }"
                + (vehiclesLiteral == null ? "" : " vehicles: " + vehiclesLiteral)
                + (removeLiteral == null ? "" : " removeVehicles: " + removeLiteral)
                + ") { vehicleTypeNetexId vehicleNetexIds } }";
        return graphql(query);
    }

    private ValidatableResponse readVehicles(List<String> ids) {
        String quoted = String.join(", ", ids.stream().map(id -> "\"" + id + "\"").toList());
        return graphql("{ vehicles(filter: { netexIds: [" + quoted + "] dataOwnerRef: \"" + OWNER + "\" }) "
                + "{ totalElements content { netexId version registrationNumber transportType { netexId } } } }");
    }

    private ValidatableResponse readType(String id) {
        return graphql("{ vehicleTypes(filter: { netexIds: [\"" + id + "\"] vehicleTypeKind: PHYSICAL dataOwnerRef: \"" + OWNER + "\" }) "
                + "{ totalElements content { netexId version } } }");
    }

    private ValidatableResponse typeCount(String name, String kind) {
        return graphql("{ vehicleTypes(filter: { name: \"" + name + "\" vehicleTypeKind: " + kind + " dataOwnerRef: \"" + OWNER + "\" }) { totalElements } }");
    }

    private void actAsOwnerOnly() {
        doAnswer(invocation -> {
            ((Collection<?>) invocation.getArgument(0)).forEach(entity -> {
                if (entity instanceof OwnedEntity owned && !OWNER.equals(owned.getDataOwnerRef())) {
                    throw new AccessDeniedException("Not authorized to edit data owned by '" + owned.getDataOwnerRef() + "'");
                }
            });
            return null;
        }).when(authorizationService).verifyCanEditEntities(any());
    }

    private static String unique(String prefix) {
        return prefix + " " + UUID.randomUUID().toString().substring(0, 8);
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
