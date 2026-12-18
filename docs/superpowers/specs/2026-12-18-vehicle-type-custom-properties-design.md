# VehicleType custom properties

Status: approved by Gunnar, 2026-12-18 (small change, short design).

## Intent
Add seven properties to VehicleType. They are native in Sobek's model and GraphQL, and key values in the NeTEx key list. This is the pattern the "environmental properties" already follow, so that group is renamed "custom properties".

## Goals
- Seven new native properties, mapped to NeTEx key values.
- One registry of custom properties (NeTEx key, getter, setter, converter) that drives import, export and the "never stored as key values" cleanup.
- Rename "environmental" to "custom" in names, comments and tests. The generic mappers know nothing of vehicle types: DataManagedObjectStructure has the hooks isManagedKeyValue(key) and removeManagedKeyValues(), which VehicleType_VersionStructure overrides from the registry. DefaultMergingVersionedSaverService calls removeManagedKeyValues() on every new version, so no mapper, binder or merge has to.

## Non-goals
- No change to the GraphQL names, columns or NeTEx keys of the existing four properties.
- No edits to applied migrations (V9, V27).
- No per-subtype restrictions.

## Anti-goal
An export where a key appears twice (fails XSD validation), which is what V27 fixed.

## Properties
| GraphQL / Java field | Type | NeTEx key |
|---|---|---|
| draft | BigDecimal | Draft |
| shipClass | ShipClassEnumeration | ShipClass |
| truckCapacity | Integer | TruckCapacity |
| smallVehicleCapacity | Integer | SmallVehicleCapacity |
| busClass | BusClassEnumeration | BusClass |
| maxAxleLoad | BigDecimal | MaxAxleLoad |
| maxCargoWeight | BigDecimal | MaxCargoWeight |

BusClass values (Java and GraphQL -> NeTEx): CLASS_A -> A, CLASS_B -> B, CLASS_1 -> 1, CLASS_2 -> 2, CLASS_3 -> 3.

## Approaches
1. Registry-driven mapping (chosen): add an entry per property; everything else follows.
2. Extend the hardcoded mapper lines (rejected): keys repeated in several places per property, and a missed place gives duplicate keys.

## Constraints
- V28 adds seven nullable columns. No data move: none of the keys exist as key values today.
- GraphQL fields go on both the type and the input.

## Calls made by Claude
- Capacities are Integer, weights and draft are BigDecimal.
- shipClass was first a free string, then changed to an enum: CLASS_A..CLASS_D, CLASS_1..CLASS_3 <-> NeTEx "Class A".."Class D", "Class 1".."Class 3".
- Enum identifiers are upper-snake, like the existing enums.

## Tests
Mapper round trip per property, no new key stored as key value, GraphQL field checks (extend VehicleTypeMapperTest and GraphQLPagedQueriesTest).
