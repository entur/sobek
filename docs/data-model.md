# Sobek data model

A simplified view of the core entities in Sobek. It leaves out detail that is not needed to understand how the entities relate.

## Entity-relationship diagrams

### Contractual data space

This shows the relationship between the contractual vehicle types and routing data

```mermaid
erDiagram
    SERVICE_JOURNEY }o--o{ CONTRACTUAL_VEHICLE_TYPE: "serviced by"
```

### Vehicles - realtime data

This shows the relationship between the realtime data and the vehicles.
Note that the current data in SIRI contains vehicleRef, but the contents today don't match the vehicleRefs in Sobek. There remains work to map between those.

```mermaid
erDiagram
SIRI-VM-monitoredVehicleJourney }o--o{ VEHICLE: "vehicleRef"
SIRI-ET }o--o{ VEHICLE: "vehicleRef"

```

### Deck plan

```mermaid
erDiagram
    DECK_PLAN ||--o{ DECK_LEVEL : has
    DECK_PLAN ||--o{ DECK : has
    DECK }o--o| DECK_LEVEL : "placed on"
    DECK ||--o{ PASSENGER_SPACE : has
    DECK ||--o{ SPOT_ROW : has
    DECK ||--o{ SPOT_COLUMN : has
    PASSENGER_SPACE ||--o{ PASSENGER_SPACE : "contains"
    PASSENGER_SPACE ||--o{ PASSENGER_ENTRANCE : has
    PASSENGER_SPACE ||--o{ DECK_SPACE_CAPACITY : has
    PASSENGER_SPACE ||--o{ PASSENGER_SPOT : has
    PASSENGER_SPACE ||--o{ LUGGAGE_SPOT : has
    PASSENGER_SPACE ||--o{ SPOT_AFFINITY : has
    PASSENGER_SPOT }o--o| SPOT_ROW : "in"
    PASSENGER_SPOT }o--o| SPOT_COLUMN : "in"
    LUGGAGE_SPOT }o--o| SPOT_ROW : "in"
    LUGGAGE_SPOT }o--o| SPOT_COLUMN : "in"
    SPOT_AFFINITY }o--o{ PASSENGER_SPOT : relates
    SPOT_AFFINITY }o--o{ LUGGAGE_SPOT : relates
    
    
```

### Image database

`ImageType` and `Image` are available through GraphQL only. They are not mapped to NeTEx and are not part of the NeTEx export or import.

```mermaid
erDiagram
    IMAGE }o--|| IMAGE_TYPE : "imageTypeRef"
```

- **`IMAGE_TYPE`** is shared by all organisations. It is identified by a user-defined `code` (not a NeTEx id) and has a description.
- **`IMAGE`** holds one SVG, stored as text and validated on save. It is keyed by `imageTypeRef` and `dataOwnerRef`. `dataOwnerRef` `SHARED` is the shared set of images, and an organisation can override a shared image by saving its own image for the same image type. The image in use is the organisation's own if it exists, otherwise the shared one. Clients should render the SVG through an `<img>` element with a data or blob URL and never inline it into the page.
- Both are versioned like the other entities.

## Simplifications

- **`CONTRACTUAL_VEHICLE_TYPE`** A vehicle type used for routing and contractual purposes.
- **`DECK_PLAN`** stands for the whole deck plan tree: `DeckLevel`, `Deck`, `DeckSpace`, `PassengerSpace`, `PassengerSpot`, `SpotRow`, `SpotColumn`, `LocatableSpot`, `SchematicMap` and the equipment placed on them.
- **Left out entirely:** `Equipment` and `VehicleEquipmentProfile`, the `KeyValue`, `CodeValue` and `AlternativeName` helper entities, and `ExportJob`.
- Only a subset of the attributes is listed for each entity.
- Every entity is versioned. The key is `id` plus `version`, and the relationships are drawn between entities rather than between specific versions.
- `dataOwnerRef` marks the data owner and is used for authorisation.
