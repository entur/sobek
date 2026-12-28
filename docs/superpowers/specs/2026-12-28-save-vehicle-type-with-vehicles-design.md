# Save a vehicle type with its vehicles in one mutation: design

## Intent
Hathor needs to save a VehicleType and the Vehicles connected to it in one safe operation: all changes are saved, or none are.

## Goals
- One GraphQL mutation that creates or updates a vehicle type (same logic as `createOrUpdateVehicleType`) and creates or updates a list of vehicles connected to it (same logic as `createOrUpdateVehicle`).
- On an update of the type, vehicles already connected stay connected without being sent (already done by `VehicleTypeVersionedSaverService` via `moveToTransportType`).
- The caller can name vehicles to detach from the type.

## Non-goals
- Deactivating vehicles (use `deactivateVehicle`).
- Replacing the full vehicle list of a type.
- Changing the existing two mutations' behaviour or API.

## Constraints
- `MutationController` is already `@Transactional(rollbackFor = {ValidationException, AccessDeniedException})`: the new mutation lives there, so a thrown exception rolls everything back.
- Nothing in the save path publishes changelog events, so a rollback has no external side effects.

## Approaches
1. **Controller orchestration (chosen).** Extract the per-entity preparation from the two existing mutations into private methods shared with the new one. Smallest change; uses the existing transaction.
2. New service in `sobek-service`. Easier to test without GraphQL, but needs its own transaction boundary and moves existing code. Not chosen: more restructuring than the task needs.
3. Call the two existing mutations in sequence. Rejected: vehicles cannot look up a type that is not yet saved.

## Design
```graphql
input VehicleTypeWithVehiclesInput {
  vehicleType: VehicleTypeInput!
  vehicles: [VehicleInput!]
  removeVehicles: [String!]   # netexIds
}
saveVehicleTypeWithVehicles(input: VehicleTypeWithVehiclesInput!): <ids of the type and the vehicles>
```
(The return type is the builder's call. A small payload with the type id and the vehicle ids is suggested, since the existing mutations return ids.)

Behaviour, in order:
1. Authorisation up front: `verifyCanEditEntities` for the type and every vehicle in `vehicles`; the vehicles in `removeVehicles` are checked once loaded.
2. Save the type (bind via `VehicleTypeInputBinder`, id conversion, deck plan lookup, range carry-over: the same as today).
3. Save each vehicle with `transportType` set to the saved type. A vehicle that names a different `transportType` is rejected. A vehicle currently on another type is moved to this one (my call).
4. For each id in `removeVehicles`, save a new version with `transportType = null`. The fleets follow via the existing `moveMember` in `VehicleVersionedSaverService`.
5. Validation failures: an id in `removeVehicles` that is not currently on this type is an error (my call). A vehicle in both `vehicles` and `removeVehicles` is rejected (my call). Any failure rolls back everything.

## Left to the builder
- Naming and return payload.
- How the shared private methods are split.
- Whether a newly created type's vehicles resolve `removeVehicles` (they cannot, since a new type has no vehicles; an error is fine).

## Tests
Integration tests: create type with vehicles; update type with no vehicles keeps the existing ones; detach; rollback when a vehicle is invalid (type unchanged); rollback when a vehicle is not authorised; conflicting `transportType`; id both added and removed.
