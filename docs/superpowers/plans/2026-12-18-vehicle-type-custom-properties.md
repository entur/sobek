# VehicleType Custom Properties Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add seven native VehicleType properties that NeTEx carries as key values, and generalise "environmental properties" to "custom properties".

**Architecture:** One registry in `sobek-model` lists every custom property (NeTEx key, value-to-string, string-to-value). The NeTEx mapper loops over it for import and export, and the "never stored as key values" cleanup takes its key set from it. Existing four properties move onto the registry first (pure refactor), then the seven are added.

**Tech Stack:** Java 21, Spring Boot 3, Hibernate (SINGLE_TABLE `vehicle_type`), MapStruct, Flyway, spring-graphql, JUnit 5 and Rest Assured.

**Spec:** `docs/superpowers/specs/2026-12-18-vehicle-type-custom-properties-design.md`

## Global Constraints

- GraphQL names, columns and NeTEx keys of `formDragCoefficient`, `rollResistanceCoefficient`, `maximumEngineEffectKW`, `hybridCategory` do not change (NeTEx keys `FormDragCoefficient`, `RollResistanceCoefficient`, `MaximumEngineEffectKW`, `HybridCategory`).
- Applied migrations V9 and V27 are not edited. New migration is `V28__Add_custom_properties_to_vehicle_type.sql`, nullable columns only, no data move.
- New fields: `draft` BigDecimal / `Draft`; `shipClass` `ShipClassEnumeration` / `ShipClass` (CLASS_A..CLASS_D, CLASS_1..CLASS_3 <-> "Class A".."Class D", "Class 1".."Class 3"); `truckCapacity` Integer / `TruckCapacity`; `smallVehicleCapacity` Integer / `SmallVehicleCapacity`; `busClass` `BusClassEnumeration` / `BusClass`; `maxAxleLoad` BigDecimal / `MaxAxleLoad`; `maxCargoWeight` BigDecimal / `MaxCargoWeight`.
- `BusClass` mapping (Java and GraphQL -> NeTEx value): `CLASS_A`->`A`, `CLASS_B`->`B`, `CLASS_1`->`1`, `CLASS_2`->`2`, `CLASS_3`->`3`.
- Renames: `CustomKeyValueTypes.ENVIRONMENTAL_KEYS` -> `CUSTOM_PROPERTY_KEYS`; `removeEnvironmentalKeyValues()` -> `removeCustomPropertyKeyValues()`; comments and test names say "custom properties".
- A key must never appear twice in an export (fails XSD validation).
- GraphQL fields go on both `VehicleType` and `VehicleTypeInput`.

## Review Focus

- Import of a non-numeric `Draft` or unknown `BusClass` value ("X"): fails with an exception naming the value, no partial save (same as `HybridCategory` today).
- Export when every custom property is null: no custom keys and no empty key list entries.
- A new version created by GraphQL mutation or version copy keeps the seven properties; stale key values of the seven keys are dropped.
- BigDecimal with exponent (`new BigDecimal("1E+2")`) is exported as `100`, not `1E+2`.
- All five `BusClass` values survive a NeTEx import -> export round trip.

---

### Task 1: Registry, rename, existing four on the registry

**Files:**
- Create: `sobek-model/src/main/java/org/rutebanken/sobek/model/vehicle/VehicleTypeCustomProperties.java`
- Modify: `sobek-model/.../model/CustomKeyValueTypes.java`, `sobek-model/.../vehicle/VehicleType_VersionStructure.java`, `sobek-model/.../vehicle/VehicleType.java`, `sobek-service/.../mapstruct/VehicleTypeMapper.java:290-293,337-340`, `sobek-service/.../mapstruct/DataManagedObjectStructureMapper.java:122-157`, `sobek-service/.../versioning/VersionCopyMapper.java:119`, `sobek-app/.../graphql/VehicleTypeInputBinder.java:62-63`
- Test: `sobek-service/src/test/java/org/rutebanken/sobek/netex/mapping/mapstruct/VehicleTypeMapperTest.java`

**Interfaces:**
- Produces:
  - `VehicleTypeCustomProperties.Property` record: `String key()`, `String toKeyValue(VehicleType_VersionStructure)` (null when the property is null), `void fromKeyValue(VehicleType_VersionStructure, String)` (null clears).
  - `VehicleTypeCustomProperties.ALL`: `List<Property>`; `VehicleTypeCustomProperties.keys()`: `Set<String>`.
  - `CustomKeyValueTypes.CUSTOM_PROPERTY_KEYS` (`Set<String>`, equal to `keys()`).
  - `VehicleType_VersionStructure.removeCustomPropertyKeyValues()`.

- [ ] **Step 1: Rename the three existing tests** in `VehicleTypeMapperTest` (`testImportDoesNotKeepEnvironmentalPropertiesAsKeyValues`, `testExportHasEnvironmentalKeysOnceEvenWithStaleKeyValues`, `testImportExportRoundTripKeepsEnvironmentalKeysOnce`) to say `CustomProperties`/`CustomKeys`, and add `testExportWritesBigDecimalWithoutExponent`: set `maximumEngineEffectKW = new BigDecimal("1E+2")`, export, assert the key value is `"100"`.
- [ ] **Step 2: Run** `mvn -pl sobek-service -am test -Dtest=VehicleTypeMapperTest`. Expected: only the new exponent test FAILS (`1E+2`).
- [ ] **Step 3: Create the registry** with the four existing properties and private factories for decimal (uses `toPlainString`, parses with `new BigDecimal`), and enumeration (`value()` / `fromValue`). `keys()` is derived from `ALL`.
- [ ] **Step 4: Rename** `ENVIRONMENTAL_KEYS` to `CUSTOM_PROPERTY_KEYS` (now `VehicleTypeCustomProperties.keys()`) and `removeEnvironmentalKeyValues()` to `removeCustomPropertyKeyValues()` at every call site and comment listed under Files. Update javadoc to "custom properties".
- [ ] **Step 5: Replace the eight hardcoded lines** in `VehicleTypeMapper` with one loop over `ALL` each way, using `KeyValuesHelper.SetFromKeyValues(key, source.getKeyList(), Function.identity(), v -> p.fromKeyValue(target, v))` and `KeyValuesHelper.SetToKeyValues(target, p.key(), p.toKeyValue(source))`.
- [ ] **Step 6: Run** `mvn -pl sobek-service -am test`. Expected: PASS.
- [ ] **Step 7: Commit** `Generalise environmental properties to custom properties`.

---

### Task 2: Seven new properties in model, database and NeTEx mapping

**Files:**
- Create: `sobek-model/.../vehicle/BusClassEnumeration.java`, `sobek-app/src/main/resources/db/migration/V28__Add_custom_properties_to_vehicle_type.sql`
- Modify: `sobek-model/.../vehicle/VehicleType_VersionStructure.java` (seven fields, `@Enumerated(EnumType.STRING)` on `busClass`), `VehicleTypeCustomProperties.java` (seven entries; add an integer factory), `VehicleTypeMapperTest.java`

**Interfaces:**
- Consumes: `VehicleTypeCustomProperties.ALL` from Task 1.
- Produces: getters and setters `getDraft/setDraft` (BigDecimal), `ShipClass` (`ShipClassEnumeration`), `TruckCapacity`, `SmallVehicleCapacity` (Integer), `BusClass` (`BusClassEnumeration`), `MaxAxleLoad`, `MaxCargoWeight` (BigDecimal). `BusClassEnumeration` has `value()` and `static fromValue(String)` (throws `IllegalArgumentException(v)` for unknown), same shape as `HybridCategoryEnumeration`.

- [ ] **Step 1: Write failing tests** in `VehicleTypeMapperTest`:
  - `testCustomPropertiesRoundTrip`: set all seven (draft `2.5`, shipClass `CLASS_C`, truckCapacity `12`, smallVehicleCapacity `40`, busClass `CLASS_2`, maxAxleLoad `11.5`, maxCargoWeight `3000`), export, assert keys `Draft=2.5`, `ShipClass=Class C`, `TruckCapacity=12`, `SmallVehicleCapacity=40`, `BusClass=2`, `MaxAxleLoad=11.5`, `MaxCargoWeight=3000` each once; import that NeTEx back and assert equal fields.
  - `testBusClassValuesRoundTrip` (parameterised over the five enum values, expected NeTEx `A,B,1,2,3`).
  - `testExportWithoutCustomPropertiesHasNoCustomKeys`.
  - `testImportDoesNotKeepNewKeysAsKeyValues`: import key list with all seven keys plus `colour`; `getKeyValues()` keys are `["colour"]`.
  - `testImportOfUnknownBusClassFails`: `BusClass=X` -> `assertThrows(IllegalArgumentException.class, ...)`; same for `Draft=abc` -> `NumberFormatException`.
  - `testStaleNewKeyValuesAreNotExportedTwice`: sobek `draft=2.5` plus key value `Draft=9`; export has one `Draft` equal `2.5`.
- [ ] **Step 2: Run** `mvn -pl sobek-service -am test -Dtest=VehicleTypeMapperTest`. Expected: FAIL (compile error, fields missing).
- [ ] **Step 3: Add the fields and enum**, then the seven registry entries (keys per Global Constraints).
- [ ] **Step 4: Write V28** adding to `vehicle_type` only (single-table inheritance; the legacy `train` table that V9 touched is not mapped): `draft DECIMAL`, `ship_class VARCHAR(255)`, `truck_capacity INTEGER`, `small_vehicle_capacity INTEGER`, `bus_class VARCHAR(255)`, `max_axle_load DECIMAL`, `max_cargo_weight DECIMAL`.
- [ ] **Step 5: Run** `mvn -pl sobek-service -am test`. Expected: PASS.
- [ ] **Step 6: Add a version-copy test** in the existing version-copy test class (find with `grep -rl VersionCopyMapper sobek-service/src/test`): copy a vehicle type with all seven set and a stale `Draft` key value; assert the fields are kept and the key value is gone. Run it; expected PASS (MapStruct copies same-named fields).
- [ ] **Step 7: Commit** `Add custom properties draft, bus class, capacities and weights to vehicle type`.

---

### Task 3: GraphQL type and input

**Files:**
- Modify: `sobek-app/src/main/resources/graphql/schema.graphqls` (new enum `BusClass`; seven fields on `type VehicleType` after `hybridCategory` at ~503 and on `input VehicleTypeInput` at ~551)
- Create: `sobek-app/src/test/java/org/rutebanken/sobek/rest/graphql/VehicleTypeCustomPropertiesGraphQLTest.java` (same setup, `graphql`, `read` and `createVehicleType` helpers as `VehicleTypeModelGraphQLTest`)

**Interfaces:**
- Consumes: entity setters from Task 2. Spring GraphQL binds input by field name; enum binds by name.
- Produces: `enum BusClass { CLASS_A CLASS_B CLASS_1 CLASS_2 CLASS_3 }`; `draft: Float`, `shipClass: ShipClass`, `truckCapacity: Int`, `smallVehicleCapacity: Int`, `busClass: BusClass`, `maxAxleLoad: Float`, `maxCargoWeight: Float`.

- [ ] **Step 1: Write failing tests** in the new class:
  - `customPropertiesAreWrittenAndReadBack`: create with `draft: 2.5 shipClass: CLASS_C truckCapacity: 12 smallVehicleCapacity: 40 busClass: CLASS_3 maxAxleLoad: 11.5 maxCargoWeight: 3000`; read all seven back (`2.5f`, `"CLASS_C"`, `12`, `40`, `"CLASS_3"`, `11.5f`, `3000f`).
  - `newVersionKeepsOnlyWhatIsGiven`: update with only `draft: 3`; the other six read back null, `draft` is `3f` (versions replace fields, as in `modelFieldsAreWrittenAndReadBack`).
  - `customPropertyKeyValuesInInputAreDropped`: create with `keyValues: [{key: "Draft" values: ["9"]}]` (use the exact `KeyValuesInput` shape from `schema.graphqls`) and `draft: 2.5`; read `keyValues` and assert no `Draft` key.
- [ ] **Step 2: Run** `mvn -pl sobek-app -am test -Dtest=VehicleTypeCustomPropertiesGraphQLTest`. Expected: FAIL (schema validation error, unknown field).
- [ ] **Step 3: Edit the schema** as listed under Interfaces, with a one-line description on `busClass` naming the NeTEx values.
- [ ] **Step 4: Run** the new test, then `mvn test` for the whole build (Docker required). Expected: PASS.
- [ ] **Step 5: Commit** `Expose custom properties in GraphQL`.
