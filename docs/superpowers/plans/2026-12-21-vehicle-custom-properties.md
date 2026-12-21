# Vehicle custom properties implementation plan

> Execute with superpowers:executing-plans. Spec: `docs/superpowers/specs/2026-12-21-vehicle-custom-properties-design.md`.

**Goal:** three custom properties on `Vehicle`, native in Sobek and GraphQL, key values in NeTEx.

## Global constraints
- Stage explicit paths only; the user's unrelated local files stay uncommitted.
- `VehicleMapper.java` and `VehicleMapperTest.java` are CRLF in the repo: commit with `git -c core.autocrlf=false add`.

### Task 1: Model, registry, mapper
- Test (new `VehicleCustomPropertiesMapperTest`, sobek-service): round trip of all three (`Active` etc.); none stored as key value on import; export of a vehicle without them has no custom key; invalid `LifecycleStatus=Foo` gives `NetexMappingException` naming key and value; a stale stored `Phone` key value is not exported twice.
- Create `LifecycleStatusEnumeration`, `VehicleCustomProperties`; add the three fields and `isManagedKeyValue` override to `Vehicle_VersionStructure`; add the loops to `VehicleMapper`; add `V29__Add_custom_properties_to_vehicle.sql`.
- Verify: `mvn -q -pl sobek-service -am test`.

### Task 2: GraphQL
- Test (new `VehicleCustomPropertiesGraphQLTest`, sobek-app): write and read back; a new version keeps only what it is given; a stale `Phone` key value (JDBC-seeded on `vehicle_key_values`) is not carried to a new version.
- Schema: enum `LifecycleStatus`, fields on `Vehicle` and `VehicleInput`.
- Verify: that test class, then the full build if memory allows.
