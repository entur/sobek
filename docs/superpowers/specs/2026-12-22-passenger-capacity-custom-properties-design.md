# Passenger capacity custom properties — design

Approved by the user in conversation on 2026-12-22. Same pattern as `2026-12-21-vehicle-custom-properties-design.md`.

## Intent
`PassengerCapacity` gets a property that is native in Sobek's model, database and GraphQL, and a key value in NeTEx. It is never stored as a key value in Sobek (an export would then have the key twice, which the NeTEx schema rejects).

## Properties
| Field | Java type | NeTEx key |
|---|---|---|
| `maximumCapacity` | `BigInteger` (like the other capacities) | `MaximumCapacity` |

## Design
- `PassengerCapacityStructure` gets `maximumCapacity`, next to `bicycleRackCapacity`.
- `PassengerCapacityCustomProperties.ALL` registry (key, to key value, from key value), next to `VehicleCustomProperties`.
- `PassengerCapacityStructure` overrides `isManagedKeyValue`; the export filter then needs no change.
- The saver calls `removeManagedKeyValues()` on the saved `VehicleType` only, and a `PassengerCapacity` is a nested entity (cascade), so it would keep an imported `MaximumCapacity` key value. `VehicleType` therefore overrides `removeManagedKeyValues()` to also call it on its `passengerCapacity` (found while planning; the Vehicle pattern did not need this).
- `PassengerCapacityMapper` (an interface) gets `default` `@AfterMapping` methods that loop over the registry on import and export. An invalid value gives a `NetexMappingException` naming the key and the passenger capacity.
- GraphQL: `maximumCapacity: Int` on `PassengerCapacity` and `PassengerCapacityInput`.
- Migration V30: one nullable column on `passenger_capacity`. No data move: the key does not exist as a key value.
- `VersionCopyMapper` is expected to copy the field without change; a test confirms it.

## Approaches
A shared generic registry across owner types was rejected for now: it would also touch the two existing registries and mapper loops. A parallel class follows the established pattern. Extracting a shared helper can be a separate change.

## Non-goals
- No relationship between `maximumCapacity` and `totalCapacity`, `seatingCapacity` or `standingCapacity` (no validation that one bounds the others).
- No change to the existing capacity fields.

## Left to the builder
- Exact table and column names (check the entity mapping before writing V30).
- Which `VehicleType` GraphQL mutation the GraphQL test uses to reach a `PassengerCapacity`.
