# Image database (SVG) — design

Date: 2026-12-28
Status: approved (with an explicit `description` on ImageType)

## Intent

Sobek gets an "image database": versioned SVG images that are looked up by an *image type*. There is one **shared** set of images that every organisation can use. Each organisation can override any image with its own version. The "used image" for an organisation is its own image if one exists, otherwise the shared one.

The feature is exposed **only through GraphQL**. It is not mapped to NeTEx: no mapper, importer, exporter or `PublicationDelivery` changes.

## Goals

- `ImageType`: a versioned entity, shared by all organisations, stored in a table so it can be maintained without a deploy.
- `Image`: a versioned entity holding one SVG string for one (image type, data owner) pair.
- Shared images use `dataOwnerRef = "SHARED"`. Organisation overrides use the organisation's own ref.
- A query that resolves the used image for an organisation (own, else shared).
- Full version history and `changedBy` auditing, as for every other Sobek entity.
- SVG is validated and sanitised on write.

## Non-goals

- NeTEx import/export of images or image types.
- LOB/binary handling, file upload, or raster formats. SVG is stored as a `TEXT` string.
- Linking images to vehicle types, deck plans or other entities (consumers will use the `imageTypeRef` string themselves).
- Fleet-style sharing of images between organisations.

## Anti-goals

- No null `dataOwnerRef` anywhere. `"SHARED"` is the explicit value for shared images; null stays rejected as bad data.
- Stored SVG must never carry active content (scripts, event handlers, external references) that a client could execute when rendering it.
- Nothing about `imageTypeRef` should require NeTEx id format.

## Constraints

- Follows the existing entity pattern (`Fleet` is the template): `DataManagedObjectStructure` base class, `OwnedEntity` for `Image`, Flyway migration (next is V31), repository, versioned saver service, annotated controllers (`QueryController` / `MutationController`), `schema.graphqls`.
- Roles: `adminAllVehicleData` and `editVehicleData` only; no new roles.
- Deactivation uses edit rights (existing convention), so no separate delete role.
- Tests run with `authorization.enabled=false`; GraphQL tests are `@SpringBootTest` + RestAssured like `FleetGraphQLTest`.

## Approaches considered

1. **Mirror `Fleet` (chosen).** Both entities use the existing versioned base class and saver service, with their own tables, sequences and generated `netexId`s. `Image` stores `imageTypeRef` and `dataOwnerRef`. A `createOrUpdateImage` mutation upserts by (imageTypeRef, dataOwnerRef), so clients never handle image ids. Uniqueness is enforced in the service and backed by a database index.
2. **Derive the image `netexId` from (type, owner).** Gives uniqueness for free via the existing (netex_id, version) constraint, but ids that encode data are brittle and unlike every other entity. Rejected.
3. **A separate version table outside Sobek's versioning.** Works against the history/audit approach. Rejected.

## Design

### ImageType

- Versioned (`DataManagedObjectStructure`), **not** an `OwnedEntity`: no data owner, shared by everyone.
- Fields: `code` (the user-defined identifier, see below), `name` and `description`. Both are multilingual embedded strings, as on other entities (`description_value` as `TEXT`). `description` is exposed explicitly on `ImageType`, `ImageTypeInput` and the GraphQL schema, and is optional.
- `code` is the key other things refer to. It is a free-form user-defined string, not a NeTEx id. Allowed characters: letters, digits, `_`, `-`, `.`; 1–100 characters (my call, so it is safe in URLs and logs). It is immutable after creation and unique among image types.
- The inherited `netexId` is still generated internally for the versioning machinery. `code` is the public reference.
- Write access: admins only (`adminAllVehicleData`). Read access: any authenticated user.

### Image

- Versioned, implements `OwnedEntity`.
- Fields: `imageTypeRef` (the `code` of an image type), `dataOwnerRef` (an organisation ref or `"SHARED"`), `svg` (`TEXT`). No name or description (my call: keep it minimal; the image type carries the naming).
- At most one current image per (`imageTypeRef`, `dataOwnerRef`). Enforced by the upsert in the saver service and a unique index on the current version. `imageTypeRef` must refer to an existing, active image type; otherwise the mutation fails with a validation error.
- `dataOwnerRef` is required and never null or blank.

### Authorization

- Writing an image with `dataOwnerRef = "SHARED"`: admins only. The existing organisation check compares the entity's `dataOwnerRef` with the role's organisation, and no organisation is called `"SHARED"`, so non-admins are rejected without any special case. (The builder should confirm this against `SobekOriganisationChecker` and cover it with a test.)
- Writing an organisation image: `editVehicleData` for that organisation, or admin.
- Reading: image types are readable by everyone. For images, `verifyCanViewDataOwner` currently rejects non-admins for any owner they don't belong to. Reading `"SHARED"` images must be allowed for every authenticated user, so the query code treats `"SHARED"` as always viewable. Reading another organisation's images stays forbidden.

### SVG validation and sanitisation

On every write, the server parses the SVG with an XXE-safe parser (pattern exists in `sobek-common`, `PublicationDeliveryUnmarshaller`) and rejects:
- documents whose root element is not `svg`,
- `DOCTYPE` / external entities,
- `<script>`, `<foreignObject>`, event-handler attributes (`on*`), `javascript:` URLs, and external `href` / `xlink:href` references (only same-document `#fragment` references allowed),
- content larger than 100 KB (my call).

Reject rather than silently strip (my call), so what is stored is exactly what the caller sent.

### GraphQL

Additions to `schema.graphqls`:

- `type ImageType`, `input ImageTypeInput`, `input ImageTypeFilter`, `type ImageTypePage`.
- `type Image`, `input ImageInput { imageTypeRef, dataOwnerRef, svg }`, `input ImageFilter { imageTypeRef, dataOwnerRef }`, `type ImagePage`.
- Queries:
  - `imageTypes(filter, page, size)`
  - `images(filter, page, size)`: lists stored images; the authorization rules above apply.
  - `usedImage(imageTypeRef: String!, dataOwnerRef: String!): Image`: returns the organisation's own current image if it exists, otherwise the `"SHARED"` one, otherwise null. Also exposes which owner the returned image belongs to via its `dataOwnerRef`.
- Mutations:
  - `createOrUpdateImageType(input)`, `deactivateImageType(input: DeactivateInput!)`
  - `createOrUpdateImage(input)`, `deactivateImage(input: DeactivateInput!)`: deactivating an organisation's override makes `usedImage` fall back to the shared image.

Image types with active images cannot be deactivated (my call, avoids dangling references).

### Persistence

Flyway `V31__Add_image_database.sql`: tables `image_type` and `image`, modelled on `V18__Add_Fleet.sql` (versioned columns, `TEXT` for the SVG, indexes on `netex_id`, unique (`netex_id`, `version`)). Sequences per table (`*_seq` increment 10, `netex_*_seq` increment 1). A partial unique index on `image(image_type_ref, data_owner_ref)` where `to_date IS NULL` backs the one-current-image rule. Unique `code` among current image types.

## Left to the builder

- Exact package names, class names and file layout (suggested: `model/image/ImageType`, `model/image/Image`).
- Whether `VersionCopyMapper` / `VersionCreator` / `DefaultMergingVersionedSaverService` need to know the new types.
- Exact error messages and filter fields beyond those listed.
- Request size limits for GraphQL payloads, if the default is below 100 KB.
- Seed data: none planned; shared images and types are created through the mutations by an admin.

## Testing

GraphQL integration tests in the style of `FleetGraphQLTest`: create/update/deactivate for both entities, version history, upsert behaviour, `usedImage` fallback, rejection of unknown image types, rejection of unsafe SVG, rejection of null/blank owner. Unit tests for the SVG sanitiser and for authorization (admin vs organisation vs `"SHARED"`).
