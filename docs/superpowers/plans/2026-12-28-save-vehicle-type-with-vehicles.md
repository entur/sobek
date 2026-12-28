# Save a vehicle type with its vehicles in one mutation: Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** One GraphQL mutation, `saveVehicleTypeWithVehicles`, that saves a vehicle type plus a list of vehicles and detaches named vehicles, all or nothing.

**Architecture:** The mutation lives in `MutationController`, which is already `@Transactional(rollbackFor = {ValidationException, AccessDeniedException})`, so a thrown exception rolls everything back. The per-entity preparation of `createOrUpdateVehicleType` and `createOrUpdateVehicle` is extracted into private methods that the old and new mutations share. The type is saved first, then the vehicles with `transportType` set to the saved type, then the detaches.

**Tech Stack:** Java 21, Spring Boot 3 / Spring GraphQL, JUnit 5, Rest Assured, Testcontainers.

**Spec:** `docs/superpowers/specs/2026-12-28-save-vehicle-type-with-vehicles-design.md`

**One deviation from the spec:** the spec sketches a single `input` object. Spring GraphQL's `GraphQlArgumentBinder` binds by top-level argument name, and `VehicleTypeInputBinder` needs that to build the right subtype. So the mutation takes three top-level arguments (`vehicleType`, `vehicles`, `removeVehicles`) instead. Behaviour is unchanged.

## Global Constraints

- Existing mutations `createOrUpdateVehicleType` and `createOrUpdateVehicle` keep their API and behaviour.
- Detach means a new version of the vehicle with `transportType = null`, not deactivation.
- Any `ValidationException` or `AccessDeniedException` rolls back everything. Do not catch them.
- Error classification: validation problems are `BAD_REQUEST`, missing rights are `FORBIDDEN` (as in `FleetGraphQLTest`).
- Commit only when the user has asked for commits. Commit steps below apply from that go-ahead.

## Review Focus

- Empty or omitted `vehicles` and `removeVehicles` on an existing type: behaves as a plain type update, and the existing vehicles stay connected (Task 2).
- Update of the type with a detach in the same call: the detach must work although the vehicle rows were just moved to the new type version (stale persistence context) (Task 3).
- `removeVehicles` on a type that is being created: an error, since a new type has no vehicles (Task 3).
- A contractual type with vehicles: rejected, because vehicles can only refer to physical types (Task 2).
- The same vehicle twice in `vehicles`: rejected rather than saved as two versions (Task 3).

## File Structure

- Modify `sobek-app/src/main/java/org/rutebanken/sobek/rest/graphql/VehicleTypeInputBinder.java`: `bind` takes the argument name.
- Modify `sobek-app/src/main/java/org/rutebanken/sobek/rest/graphql/MutationController.java`: shared private methods and the new mutation.
- Modify `sobek-app/src/main/resources/graphql/schema.graphqls`: result type and mutation.
- Create `sobek-app/src/test/java/org/rutebanken/sobek/rest/graphql/VehicleTypeWithVehiclesGraphQLTest.java`: all new tests. Mirror the setup and the `createVehicleType`, `createVehicle` and `graphql` helpers of `FleetGraphQLTest` (`@SpringBootTest(webEnvironment = RANDOM_PORT)`, Rest Assured, data owner `AKT`).

---

### Task 1: Extract shared preparation, with no behaviour change

**Files:**
- Modify: `VehicleTypeInputBinder.java`, `MutationController.java`

**Interfaces:**
- Produces in `VehicleTypeInputBinder`: `public VehicleType bind(DataFetchingEnvironment env, String argumentName)`. The existing `bind(env)` delegates with `"input"`.
- Produces in `MutationController` (private):
  - `VehicleType prepareVehicleType(VehicleType input)`: id conversion, deck plan lookup and range carry-over, exactly the body of `createOrUpdateVehicleType` after the authorisation line and before the save.
  - `Vehicle prepareVehicle(Vehicle input)`: id conversion and `transportType` lookup, exactly the body of `createOrUpdateVehicle` between the authorisation line and the save.

- [ ] **Step 1: Run the existing mutation tests as the baseline**

Run: `mvn -pl sobek-app -am test -Dtest=GraphQLMutationsTest,VehicleTypeModelGraphQLTest,FleetGraphQLTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: PASS (Docker must be running).

- [ ] **Step 2: Add `bind(env, argumentName)` to `VehicleTypeInputBinder`**

Replace the use of the `INPUT` constant inside `bind` (both `env.getArgument` and `argumentBinder.bind`) with the parameter. Keep `bind(env)` as a one-line delegate.

- [ ] **Step 3: Extract `prepareVehicleType` and `prepareVehicle` in `MutationController`**

Move the code as it is, and call the new methods from the two existing mutations. The `verifyCanEditEntities` calls stay in the mutations, before the prepare calls.

- [ ] **Step 4: Run the baseline tests again**

Same command as Step 1. Expected: PASS, with the same results as before.

- [ ] **Step 5: Commit** `refactor: share vehicle and vehicle type preparation in MutationController`

---

### Task 2: Create or update a type with vehicles

**Files:**
- Modify: `schema.graphqls`, `MutationController.java`
- Create: `VehicleTypeWithVehiclesGraphQLTest.java`

**Interfaces:**
- Consumes: `prepareVehicleType`, `prepareVehicle`, `VehicleTypeInputBinder.bind(env, "vehicleType")` from Task 1.
- Produces in the schema:
  ```graphql
  type VehicleTypeWithVehiclesResult { vehicleTypeNetexId: String! vehicleNetexIds: [String!]! }
  saveVehicleTypeWithVehicles(vehicleType: VehicleTypeInput!, vehicles: [VehicleInput!], removeVehicles: [String!]): VehicleTypeWithVehiclesResult
  ```
- Produces in `MutationController`: `public Map<String, Object> saveVehicleTypeWithVehicles(@Argument List<Vehicle> vehicles, @Argument List<String> removeVehicles, DataFetchingEnvironment env)`. Return a map with the keys `vehicleTypeNetexId` and `vehicleNetexIds`, or a small record if that fits the codebase better. `vehicleNetexIds` are the saved vehicles in input order.

- [ ] **Step 1: Write the failing tests** in `VehicleTypeWithVehiclesGraphQLTest`
  - `createsNewTypeWithNewVehicles`: no `netexId` on the type, two vehicles without ids. Assert no errors; the returned `vehicleTypeNetexId` is not empty; querying `vehicles` by the returned ids shows both with `transportType.netexId` equal to the returned type id.
  - `updatesTypeAndKeepsVehiclesNotSent`: create a type with two vehicles through the new mutation. Then call it again with the type's `netexId` and a changed name and no `vehicles`. Assert the type is at version 2 and both vehicles still show `transportType.netexId` equal to the type.
  - `updatesTypeAndAddsAndUpdatesVehicles`: the existing type, one existing vehicle (with `netexId` and a new `registrationNumber`) and one new vehicle. Assert all connected.
  - `vehicleNamingAnotherTransportTypeIsRejected`: a vehicle input with a `transportType` reference. Assert `BAD_REQUEST`.
  - `contractualTypeWithVehiclesIsRejectedAndNothingSaved`: `vehicleTypeKind: CONTRACTUAL` plus a vehicle. Assert `BAD_REQUEST`, and that the type does not exist afterwards (query `vehicleTypes` by a unique name: `totalElements` is 0).
  - `invalidVehicleRollsBackTheType`: a vehicle with a bad `dataOwnerRef` (see `vehicle_mutationDummyVehicle_ShouldFail_FakeOrganisation`) in the same call as a new type with a unique name. Assert an error and that the type is not found.
  - `vehicleWithoutRightsRollsBackEverything`: a valid `AKT` type plus a vehicle with `dataOwnerRef: "RUT"`. Assert `FORBIDDEN` and that the type is not found.

- [ ] **Step 2: Run them to verify they fail**

Run: `mvn -pl sobek-app -am test -Dtest=VehicleTypeWithVehiclesGraphQLTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: FAIL (the mutation is not in the schema).

- [ ] **Step 3: Add the schema entries** next to `createOrUpdateVehicleType`, with a description string that says: saves the type and vehicles in one operation, vehicles already on the type are kept, `removeVehicles` detaches, nothing is saved if anything is refused.

- [ ] **Step 4: Implement the mutation, without `removeVehicles` yet**
  1. `VehicleType type = vehicleTypeInputBinder.bind(env, "vehicleType")`.
  2. Authorise up front: `authorizationService.verifyCanEditEntities` for the type and all vehicles. Check the method's parameter type and use one call with a combined list, or two calls.
  3. `type = prepareVehicleType(type)`, then `saved = vehicleTypeVersionedSaverService.saveNewVersion(type)`.
  4. For each vehicle: `vehicleIdConverter.convertIncomingId(v)`. If it names a `transportType` whose converted `netexId` differs from `saved.getNetexId()`, throw `ValidationException`. Then `v.setTransportType(saved)` and `vehicleVersionedSaverService.saveNewVersion(v)`. Do not use `prepareVehicle` here, as its lookup would find the old version.
  5. Return the ids.

- [ ] **Step 5: Run the tests**

Same command. Expected: PASS. The `removeVehicles` argument is accepted but ignored at this point.

- [ ] **Step 6: Commit** `feat: saveVehicleTypeWithVehicles mutation`

---

### Task 3: Detach vehicles and validate the lists

**Files:**
- Modify: `MutationController.java`
- Test: `VehicleTypeWithVehiclesGraphQLTest.java`

**Interfaces:**
- Consumes: the mutation from Task 2.
- Produces in `MutationController` (private): `Vehicle detachFromType(String vehicleNetexId, VehicleType type)`.

- [ ] **Step 1: Write the failing tests**
  - `detachesNamedVehicle`: a type with vehicles A and B. Call with the type's `netexId` and `removeVehicles: [A]`. Assert A has `transportType` null, version 2, and that B is still on the type.
  - `updateAndDetachInOneCall`: change the type's name, send a new vehicle C, and detach A. Assert the type is at version 2, A is detached, B and C are on the type. (Review Focus: stale references after the vehicles are moved to the new type version.)
  - `detachedVehicleKeepsItsFleet`: put A in a fleet (use the fleet helpers from `FleetGraphQLTest`), then detach it. Assert the fleet still has A as a member.
  - `removingVehicleThatIsNotOnTheTypeIsRejected`: `BAD_REQUEST`, and nothing in the same call was saved (the type's version is unchanged).
  - `removingUnknownVehicleIsRejected`: `BAD_REQUEST`, message contains `not found`.
  - `vehicleInBothListsIsRejected`: `BAD_REQUEST`.
  - `sameVehicleTwiceInVehiclesIsRejected`: `BAD_REQUEST`.
  - `removeVehiclesWhenCreatingTypeIsRejected`: no `netexId` on the type and a non-empty `removeVehicles`. Assert `BAD_REQUEST`.
  - `detachingVehicleWithoutRightsRollsBackEverything`: create a vehicle with data owner `RUT` outside this mutation if the test setup allows, otherwise skip it and say so in the commit message. Assert `FORBIDDEN` and that the type update is rolled back.

- [ ] **Step 2: Run them to verify they fail**

Same command. Expected: the new tests FAIL, and the Task 2 tests still pass.

- [ ] **Step 3: Implement `detachFromType` and the list validation in the mutation**
  - Validate before saving: no netexId appears twice in `vehicles`; none of `vehicles` is in `removeVehicles`; `removeVehicles` is non-empty only when the type input has a `netexId` (an update).
  - For each id in `removeVehicles`: convert it with `vehicleIdConverter`, load the latest version with `vehicleRepository.findFirstByNetexIdOrderByVersionDesc`, throw `ValidationException` containing `not found` if missing, and throw one if its `transportType` is null or its `transportType.getNetexId()` differs from `saved.getNetexId()` (compare netexIds, not row ids: the type was just given a new version). Then `authorizationService.verifyCanEditEntities(List.of(vehicle))`.
  - Produce the new version with `transportType = null` the same way `VehicleDeactivator` builds its new versions (read it first, and reuse its copying approach rather than mutating the managed entity). Save through `vehicleVersionedSaverService.saveNewVersion(existing, newVersion, Instant.now())` or the single-argument overload, so the fleets follow via `moveMember`.
  - Run the detaches after the vehicles in `vehicles`.

- [ ] **Step 4: Run the new tests, then the baseline from Task 1**

Run: `mvn -pl sobek-app -am test -Dtest=VehicleTypeWithVehiclesGraphQLTest,GraphQLMutationsTest,FleetGraphQLTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: PASS.

- [ ] **Step 5: Run the whole `sobek-app` test suite**

Run: `mvn -pl sobek-app -am test`
Expected: PASS.

- [ ] **Step 6: Commit** `feat: detach vehicles from a type in saveVehicleTypeWithVehicles`
