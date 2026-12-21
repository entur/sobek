# Vehicle custom properties — design

Approved by the user in conversation on 2026-12-21. Same pattern as `2026-12-18-vehicle-type-custom-properties-design.md`.

## Intent
`Vehicle` gets properties that are native in Sobek's model, database and GraphQL, and key values in NeTEx. They are never stored as key values in Sobek (an export would then have the key twice, which the NeTEx schema rejects).

## Properties
| Field | Java type | NeTEx key |
|---|---|---|
| `lifecycleStatus` | `LifecycleStatusEnumeration` (`ACTIVE`, `INACTIVE`, `DESTROYED`) | `LifecycleStatus` = `Active` / `Inactive` / `Destroyed` |
| `mmsi` | `String` | `MMSI` |
| `phone` | `String` | `Phone` |

## Design
- `VehicleCustomProperties.ALL` registry (key, to key value, from key value), next to `VehicleTypeCustomProperties`.
- `Vehicle_VersionStructure` overrides `isManagedKeyValue`; the saver (`removeManagedKeyValues`) and the export filter then need no change.
- `VehicleMapper` loops over the registry in `@AfterMapping` (import and export). An invalid value gives a `NetexMappingException` naming the key and the vehicle.
- GraphQL: enum `LifecycleStatus`, and the three fields on `Vehicle` and `VehicleInput`.
- Migration V29: three nullable columns on `vehicle` (`lifecycle_status`, `mmsi`, `phone`). No data move: none of the keys exist as key values.

## Approaches
A generic registry over both owner types was rejected: two owners, and generics would obscure it. A parallel class was chosen.

## Non-goals
- `lifecycleStatus = INACTIVE` is independent of vehicle deactivation (`deactivateVehicle`); neither sets the other.
- No format validation of `mmsi` and `phone`.
