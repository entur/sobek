# Passenger capacity custom properties Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** `PassengerCapacity` gets `maximumCapacity`: a column and GraphQL field in Sobek, a `MaximumCapacity` key value in NeTEx, never a key value in Sobek.

**Architecture:** The `Vehicle` pattern: a `PassengerCapacityCustomProperties` registry, an `isManagedKeyValue` override, and `@AfterMapping` loops in `PassengerCapacityMapper`. One addition: `VehicleType` also strips the managed key values of its nested capacity on save.

**Tech Stack:** Java 21, Spring Boot, JPA/Hibernate, MapStruct, Flyway, graphql-java, JUnit 5, Rest Assured, Testcontainers.

**Spec:** `docs/superpowers/specs/2026-12-22-passenger-capacity-custom-properties-design.md`. Model on `VehicleCustomProperties`, `VehicleMapper` (`afterMapToSobek`, `afterMapToNetex`), `VehicleCustomPropertiesMapperTest` and `VehicleTypeCustomPropertiesGraphQLTest`.

## Global Constraints

- Property: `maximumCapacity`, `BigInteger`; NeTEx key `MaximumCapacity`.
- Migration `V30__Add_custom_properties_to_passenger_capacity.sql`: one nullable column on table `passenger_capacity`.
- GraphQL: `maximumCapacity: Int` on `PassengerCapacity` and `PassengerCapacityInput`.
- Line endings: keep each touched file's ending as on `origin/main` (`git show origin/main:<path> | file -`). New files are LF. `PassengerCapacityMapper.java` is CRLF. After editing, `git diff --stat` must show only the real change.
- Before running `sobek-service` or `sobek-app` tests after a `sobek-model` change: `mvn -q -B install -DskipTests -o`.

## Review Focus

- An imported `MaximumCapacity` key value on a capacity nested in a `VehicleType` is not kept as a key value after save (Task 1, Task 3).
- A stale stored `MaximumCapacity` key value is not exported twice (Task 2).
- A non-numeric `MaximumCapacity` on import fails with an exception naming the key, the value and the capacity (Task 2).
- A new version of the vehicle type without `maximumCapacity` clears it (Task 3).
- Existing capacities have `maximumCapacity` null in GraphQL and export no `MaximumCapacity` key (Task 2, Task 3).

---

### Task 1: Model, registry, migration, nested strip

**Files:**
- Modify: `sobek-model/src/main/java/org/rutebanken/sobek/model/vehicle/PassengerCapacityStructure.java`
- Create: `sobek-model/src/main/java/org/rutebanken/sobek/model/vehicle/PassengerCapacityCustomProperties.java`
- Modify: `sobek-model/src/main/java/org/rutebanken/sobek/model/vehicle/VehicleType.java`
- Create: `sobek-app/src/main/resources/db/migration/V30__Add_custom_properties_to_passenger_capacity.sql`
- Test: `sobek-service/src/test/java/org/rutebanken/sobek/versioning/VersionCopyMapperCustomPropertiesTest.java` (add a test) and `sobek-service/src/test/java/org/rutebanken/sobek/versioning/PassengerCapacityManagedKeyValuesTest.java` (create)

**Interfaces:**
- Produces: `PassengerCapacityStructure.getMaximumCapacity(): BigInteger` and `setMaximumCapacity(BigInteger)` (Lombok); `PassengerCapacityCustomProperties.Property(String key, Function<PassengerCapacityStructure,String> toKeyValue, BiConsumer<PassengerCapacityStructure,String> fromKeyValue)`; `PassengerCapacityCustomProperties.ALL: List<Property>`; `PassengerCapacityCustomProperties.keys(): Set<String>`.

- [ ] **Step 1: Write the failing tests**
  - In `VersionCopyMapperCustomPropertiesTest`: `copyKeepsMaximumCapacityOfPassengerCapacity`: set `maximumCapacity = BigInteger.valueOf(80)` and key value `colour` on a `PassengerCapacity`; `mapper.copy(source)` keeps both.
  - `PassengerCapacityManagedKeyValuesTest` (plain JUnit, no Spring), `capacityKeepsOnlyUnmanagedKeyValues`: a `PassengerCapacity` with key values `MaximumCapacity=9` and `colour=red`; after `removeManagedKeyValues()` only `colour` remains.
  - Same class, `vehicleTypeStripsManagedKeyValuesOfItsCapacity`: a `VehicleType` with a `passengerCapacity` as above and its own key values `Draft=9` and `colour=red`; after `vehicleType.removeManagedKeyValues()` neither has a managed key, both keep `colour`. Also a `VehicleType` with a null `passengerCapacity` does not throw.
- [ ] **Step 2: Run them, expect compile failure** (`setMaximumCapacity` undefined): `mvn -q -B install -DskipTests -o` then `mvn -B -pl sobek-service test -Dtest='VersionCopyMapperCustomPropertiesTest,PassengerCapacityManagedKeyValuesTest' -Dsurefire.failIfNoSpecifiedTests=false -o`.
- [ ] **Step 3: Implement**
  - Add `private BigInteger maximumCapacity;` after `bicycleRackCapacity` in `PassengerCapacityStructure`, and `@Override public boolean isManagedKeyValue(String key)` returning `PassengerCapacityCustomProperties.keys().contains(key)` at the bottom of the class.
  - `PassengerCapacityCustomProperties`: copy of `VehicleCustomProperties` with owner type `PassengerCapacityStructure`, one entry `new Property("MaximumCapacity", c -> c.getMaximumCapacity() == null ? null : c.getMaximumCapacity().toString(), (c, value) -> c.setMaximumCapacity(value == null ? null : new BigInteger(value)))`. Use imports, no fully qualified names.
  - `VehicleType`: override `removeManagedKeyValues()` to call `super.removeManagedKeyValues()` and then, if `passengerCapacity != null`, `passengerCapacity.removeManagedKeyValues()`.
  - `V30`: `ALTER TABLE passenger_capacity ADD maximum_capacity NUMERIC(38,0);` (confirm the `BigInteger` column type Hibernate uses for the sibling columns, e.g. `total_capacity`, in the existing schema, and use the same).
- [ ] **Step 4: Run the tests from Step 2.** Expected: PASS.
- [ ] **Step 5: Commit** `Add maximumCapacity to passenger capacity` (the files above).

### Task 2: Mapper import and export

**Files:**
- Modify: `sobek-service/src/main/java/org/rutebanken/sobek/netex/mapping/mapstruct/PassengerCapacityMapper.java`
- Test: `sobek-service/src/test/java/org/rutebanken/sobek/netex/mapping/mapstruct/PassengerCapacityCustomPropertiesMapperTest.java` (create)

**Interfaces:**
- Consumes: `PassengerCapacityCustomProperties.ALL` and `Property` from Task 1.
- Produces: `PassengerCapacityMapper` default methods `afterMapToSobek(org.entur.netex2.model.PassengerCapacityStructure source, @MappingTarget PassengerCapacity target, @Context MappingContext context)` and `afterMapToNetex(PassengerCapacity source, @MappingTarget org.entur.netex2.model.PassengerCapacityStructure target, @Context MappingContext context)`, both `@AfterMapping`.

- [ ] **Step 1: Write the failing tests** in the style of `VehicleCustomPropertiesMapperTest` (same `@SpringBootTest` setup and context restore; autowire `PassengerCapacityMapper`; use `mapPassengerCapacityToSobek` and `mapPassengerCapacityToNetex`; a `keyValues` helper that fails on a repeated key):
  - `importReadsMaximumCapacity`: NeTEx key list with `MaximumCapacity=80` and `colour=red` gives `getMaximumCapacity() == 80`.
  - `exportWritesMaximumCapacityAsKeyValue`: capacity with 80 gives key `MaximumCapacity` = `"80"`.
  - `exportWithoutMaximumCapacityHasNoKey`.
  - `staleKeyValueIsNotExportedTwice`: capacity with `maximumCapacity=80` and stored key values `MaximumCapacity=stale`, `colour=red`: the key appears once, value `"80"`, `colour` kept.
  - `invalidMaximumCapacityFailsAndNamesTheKeyAndValue`: `MaximumCapacity=abc` throws `NetexMappingException` whose message contains `MaximumCapacity`, `'abc'` and the capacity id.
- [ ] **Step 2: Run** `mvn -B -pl sobek-service test -Dtest=PassengerCapacityCustomPropertiesMapperTest -Dsurefire.failIfNoSpecifiedTests=false -o`. Expected: FAIL (import and invalid-value tests; export tests fail too).
- [ ] **Step 3: Implement** the two `@AfterMapping` default methods with the loops from `VehicleMapper`, over `PassengerCapacityCustomProperties.ALL`, importing `KeyValuesHelper`, `NetexMappingException` and `Function`. Message: `"The key value " + key + " of passenger capacity " + source.getId() + " is not valid: '" + value + "'"`. The file is CRLF: keep it.
- [ ] **Step 4: Run Step 2's command, and `PassengerCapacityMapperTest`.** Expected: PASS.
- [ ] **Step 5: Commit** `Map maximum capacity as a key value in NeTEx`.

### Task 3: GraphQL

**Files:**
- Modify: `sobek-app/src/main/resources/graphql/schema.graphqls`
- Test: `sobek-app/src/test/java/org/rutebanken/sobek/rest/graphql/PassengerCapacityCustomPropertiesGraphQLTest.java` (create)

**Interfaces:**
- Consumes: the column from Task 1. A capacity is reached through `createOrUpdateVehicleType(input: { ... passengerCapacity: { ... } })` and `vehicleTypes { content { passengerCapacity { ... } } }`.

- [ ] **Step 1: Write the failing tests** in the style of `VehicleTypeCustomPropertiesGraphQLTest` (copy its `createVehicleType`, `read`, `graphql` and `insertKeyValue` helpers; `read` selects `passengerCapacity { totalCapacity maximumCapacity }`):
  - `maximumCapacityIsWrittenAndReadBack`: create with `passengerCapacity: { totalCapacity: 50 maximumCapacity: 80 }`; read gives 80.
  - `newVersionWithoutMaximumCapacityClearsIt`: update the type with `passengerCapacity: { totalCapacity: 60 }`; `maximumCapacity` is null, `totalCapacity` 60.
  - `capacityWithoutMaximumCapacityReadsNull`.
  - `staleMaximumCapacityKeyValueIsNotCarriedToANewVersion`: insert a `MaximumCapacity` key value (and `colour`) on the capacity's key value table (`passenger_capacity_key_values`; check its columns in the migrations) of the first version; after a new version, the second version's capacity has no `MaximumCapacity` key value and keeps `colour`. This pins the nested strip of Task 1.
- [ ] **Step 2: Run** `mvn -B -pl sobek-app test -Dtest=PassengerCapacityCustomPropertiesGraphQLTest -Dsurefire.failIfNoSpecifiedTests=false -o`. Expected: FAIL (unknown field `maximumCapacity`).
- [ ] **Step 3: Implement** `maximumCapacity: Int` after `bicycleRackCapacity` in both `PassengerCapacity` and `PassengerCapacityInput`. The input is bound generically, so nothing else should be needed; if it is not, find the binder.
- [ ] **Step 4: Run Step 2's command, then the module checks:** `mvn -B -pl sobek-app test -Dtest='KeyValuesKeptOnMutationsIT,VehicleTypeCustomPropertiesGraphQLTest,VehicleCustomPropertiesGraphQLTest' -Dsurefire.failIfNoSpecifiedTests=false -o`. Expected: PASS.
- [ ] **Step 5: Commit** `Expose maximumCapacity in GraphQL`.
