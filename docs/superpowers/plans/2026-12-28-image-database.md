# Image Database (SVG) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a GraphQL-only, versioned SVG image database: shared `ImageType`s, and `Image`s that are shared (`dataOwnerRef = "SHARED"`) or overridden per organisation, with a `usedImage` lookup.

**Architecture:** Two new versioned entities (`ImageType`, `Image`) mirroring `Fleet`: `DataManagedObjectStructure`, own tables and sequences, versioned saver services on top of `DefaultMergingVersionedSaverService`, deactivators on `GenericDeactivator`, annotated GraphQL controllers. No NeTEx code is touched.

**Tech Stack:** Java 21, Spring Boot 3, Spring for GraphQL (annotated controllers), Hibernate 6, Flyway, PostgreSQL (Testcontainers), JUnit 5 + RestAssured.

**Spec:** `docs/superpowers/specs/2026-12-28-image-database-design.md`

## Global Constraints

- Sobek ids: `ImageType` and `Image` get a generated `netexId` through the existing machinery (`netex_image_type_seq`, `netex_image_seq`). Do not touch `ValidPrefixList`.
- `imageTypeRef` is `ImageType.code`: free-form, `[A-Za-z0-9_.-]{1,100}`, case-sensitive, immutable. It is NOT a NeTEx id.
- Shared owner value is exactly `"SHARED"` (case-sensitive). `dataOwnerRef` is never null or blank, on any entity.
- SVG: stored as a `TEXT` string, maximum 100 KB (102400 UTF-8 bytes). Invalid or unsafe SVG is rejected, never stripped.
- Image types are written by admins only (`adminAllVehicleData`) and readable by everyone. `"SHARED"` images are written by admins only and readable by everyone. An organisation's images are written by that organisation's editors (or admins).
- Not mapped to NeTEx: no mapper, importer, exporter, `PublicationDeliveryHelper` change.
- Latest Flyway migration is V30; this plan adds `V31__Add_image_database.sql`.
- Do not commit or push unless the user asks. Run tests at the end of each task instead.
- Test commands (Docker must be running for sobek-app tests): `mvn -q -pl <module> -am test -Dtest=<Class> -Dsurefire.failIfNoSpecifiedTests=false`.

## Review Focus

1. SVG written with an XML declaration, comments, no `xmlns`, or the SVG namespace on the root is accepted; a `DOCTYPE`, a non-`svg` root, or a wrong namespace is rejected.
2. Obfuscated unsafe content is rejected: `ONCLICK=`, `xlink:href=" javascript:..."` (case or leading whitespace), `href="http://..."` / `data:` URLs, `<style>` or `style=""` with `@import` or `url(` that is not a `#fragment`.
3. `"shared"` (any other casing) is not the shared owner: it is treated as an organisation and rejected as unknown by the registry; `""`/blank owner is rejected.
4. After an organisation deactivates its override, `usedImage` returns the shared image again; a later `createOrUpdateImage` for the same pair creates a new, active image.
5. An image type cannot be deactivated while it has active images, and an image cannot be created for an unknown or deactivated image type code.

Each line has its test in the task that owns the code (see tasks 1, 4, 6).

---

### Task 1: SVG validator

**Files:**
- Create: `sobek-service/src/main/java/org/rutebanken/sobek/image/SvgValidator.java`
- Test: `sobek-service/src/test/java/org/rutebanken/sobek/image/SvgValidatorTest.java`

**Interfaces:**
- Produces: `@Component class SvgValidator { public void validate(String svg) throws jakarta.validation.ValidationException }`; `public static final int MAX_SVG_BYTES = 102400`.

- [ ] **Step 1: Write the failing tests** in `SvgValidatorTest` (plain JUnit, `new SvgValidator()`):
  - accepts: `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><circle r="4"/></svg>`; the same with a leading `<?xml version="1.0"?>` and a comment; an `<svg>` with no `xmlns`; `<use href="#a"/>` and `xlink:href="#a"`; `fill="url(#grad)"`.
  - rejects (each its own test, `assertThrows(ValidationException.class, ...)`): null/blank; malformed XML; root `<html>`; root `svg` in namespace `http://example.com/x`; `<!DOCTYPE svg ...>`; an entity declaration; `<script>`; `<foreignObject>`; `onclick="x"` and `ONCLICK="x"`; `xlink:href=" javascript:alert(1)"`; `href="http://a/b.svg"`; `href="data:image/png;base64,AA=="`; `<style>@import url(http://a/b.css);</style>`; `style="fill:url(http://a/b)"`; content of 102401 bytes (valid svg padded with a comment); and accepts exactly 102400 bytes.

- [ ] **Step 2: Run** `mvn -q -pl sobek-service -am test -Dtest=SvgValidatorTest -Dsurefire.failIfNoSpecifiedTests=false`. Expected: compilation FAIL (class missing).

- [ ] **Step 3: Implement `SvgValidator.validate(String svg)`**. Parse with a namespace-aware `DocumentBuilderFactory` with `disallow-doctype-decl=true`, `FEATURE_SECURE_PROCESSING`, external entities and XInclude off (same hardening as `PublicationDeliveryUnmarshaller` in sobek-common). Then walk all elements and attributes: root local name `svg` and namespace null or `http://www.w3.org/2000/svg`; reject element local names `script` and `foreignObject`; reject attribute names starting with `on` (case-insensitive); for `href` / `xlink:href` (any prefix) require trimmed value to start with `#`; for the `style` attribute and `<style>` text, reject case-insensitive `@import` and any `url(` whose argument (trimmed, quotes removed) does not start with `#`. Every failure is a `ValidationException` whose message names the problem.

- [ ] **Step 4: Run the same command.** Expected: PASS.

---

### Task 2: Model, migration, repositories

**Files:**
- Create: `sobek-model/src/main/java/org/rutebanken/sobek/model/image/ImageType.java`
- Create: `sobek-model/src/main/java/org/rutebanken/sobek/model/image/Image.java`
- Modify: `sobek-model/src/main/java/org/rutebanken/sobek/model/authorization/OwnedEntity.java`
- Create: `sobek-app/src/main/resources/db/migration/V31__Add_image_database.sql`
- Create: `sobek-repository/src/main/java/org/rutebanken/sobek/repository/ImageTypeRepository.java`
- Create: `sobek-repository/src/main/java/org/rutebanken/sobek/repository/ImageRepository.java`
- Create: `.../repository/ImageTypeRepositoryCustom.java`, `ImageTypeRepositoryImpl.java`, `ImageRepositoryCustom.java`, `ImageRepositoryImpl.java`
- Test: `sobek-app/src/test/java/org/rutebanken/sobek/repository/ImageRepositoryTest.java`

**Interfaces:**
- Produces (`OwnedEntity`): `default boolean hasRegisteredDataOwner() { return true; }`.
- Produces (`ImageType`, `@Entity @Getter @Setter`, extends `DataManagedObjectStructure`): `String code` (`@Column(nullable = false, updatable = false)`), `EmbeddableMultilingualString name`, `EmbeddableMultilingualString description` (column `description_value` is `TEXT`), same `@AttributeOverrides` pattern as `Fleet`. Not an `OwnedEntity`. Override `mergeWithExistingVersion` to call `mergeKeyValues(...)` like `Fleet`.
- Produces (`Image`, extends `DataManagedObjectStructure implements OwnedEntity`): `public static final String SHARED = "SHARED"`; `String imageTypeRef`; `String dataOwnerRef`; `@Column(columnDefinition = "TEXT") String svg`; `hasRegisteredDataOwner()` returns `!SHARED.equals(dataOwnerRef)`; `mergeWithExistingVersion` as for `ImageType`.
- Produces (`ImageTypeRepository extends ImageTypeRepositoryCustom, EntityInVersionRepository<ImageType>`):
  `Page<ImageType> findCurrentFiltered(List<String> netexIds, String code, String name, Pageable pageable)`;
  `Optional<ImageType> findCurrentByCode(String code)`;
  `String findFirstByKeyValues(String key, Set<String> values)` (required by the `*RepositoryCustom` pattern, delegate to `DataManagedObjectStructureRepositoryImpl.findFirstByKeyValues("image_type", ...)`).
- Produces (`ImageRepository extends ImageRepositoryCustom, EntityInVersionRepository<Image>`):
  `Page<Image> findCurrentFiltered(String dataOwnerRef, List<String> netexIds, String imageTypeRef, Pageable pageable)`;
  `Optional<Image> findCurrent(String imageTypeRef, String dataOwnerRef)`;
  `boolean existsCurrentWithImageType(String imageTypeRef)`;
  `String findFirstByKeyValues(String key, Set<String> values)`.
  "Current" means `QueryHelper.objectValidCondition(alias, "now")`, exactly as `FleetRepositoryImpl`.

- [ ] **Step 1: Write failing `ImageRepositoryTest`** (`@SpringBootTest`, autowire both repositories; build entities by hand and `save`): saving an image type and an image and reading them back with `findCurrentByCode` / `findCurrent`; `findCurrent("A","SHARED")` and `findCurrent("A","AKT")` are different rows; `existsCurrentWithImageType`; saving two current images with the same (imageTypeRef, dataOwnerRef) fails with `DataIntegrityViolationException`, and two image types with the same code likewise.

- [ ] **Step 2: Run** `mvn -q -pl sobek-app -am test -Dtest=ImageRepositoryTest -Dsurefire.failIfNoSpecifiedTests=false`. Expected: FAIL (compilation).

- [ ] **Step 3: Write `V31__Add_image_database.sql`**, modelled on `V18__Add_Fleet.sql`: tables `image_type` and `image` with the versioned columns (`id`, `netex_id`, `changed`, `created`, `from_date`, `to_date`, `version NOT NULL`, `changed_by`, `version_comment`), plus `image_type`: `code VARCHAR(100) NOT NULL`, `name_lang/name_value`, `description_lang/description_value TEXT`; `image`: `image_type_ref VARCHAR(100) NOT NULL`, `data_owner_ref VARCHAR(255) NOT NULL`, `svg TEXT NOT NULL`. Join tables `image_type_key_values(image_type_id, key_values_id)` and `image_key_values(image_id, key_values_id)` as `fleet_key_values`. Indexes on `netex_id`; unique `(netex_id, version)` on both (as V20 does for the others); partial unique `CREATE UNIQUE INDEX uq_image_type_code_current ON image_type (code) WHERE to_date IS NULL` and `uq_image_current ON image (image_type_ref, data_owner_ref) WHERE to_date IS NULL`. Sequences `image_type_seq`, `image_seq` (increment 10) and `netex_image_type_seq`, `netex_image_seq` (increment 1).

- [ ] **Step 4: Implement the entities, the `OwnedEntity` default method, and the repositories** per the interfaces above; `findCurrentFiltered` follows `FleetRepositoryImpl` (name filter `LIKE` with `QueryHelper.escapeForLike`, results `ORDER BY id`, count query when paged, key values initialised the way `FleetRepositoryImpl.withKeyValues` does).

- [ ] **Step 5: Run the Step 2 command.** Expected: PASS.

---

### Task 3: Authorization hooks

**Files:**
- Modify: `sobek-service/src/main/java/org/rutebanken/sobek/auth/AuthorizationService.java`
- Modify: `sobek-service/src/main/java/org/rutebanken/sobek/versioning/save/DefaultMergingVersionedSaverService.java`
- Test: `sobek-service/src/test/java/org/rutebanken/sobek/auth/VerifyAdminTest.java`, and extend an existing saver test or add `sobek-service/src/test/java/org/rutebanken/sobek/versioning/save/SharedOwnerRegistryTest.java`

**Interfaces:**
- Produces: `AuthorizationService`: `default void verifyIsAdmin()` which throws `AccessDeniedException("Only an administrator can do this")` unless `isAdmin()` or `canEditAllEntities()`.
- Produces: in `DefaultMergingVersionedSaverService.saveNewVersion(...)`, the registry check `organisationRegistry.validateOrganisationRef(...)` runs only when `ownedEntity.hasRegisteredDataOwner()`.

- [ ] **Step 1: Write failing tests.** (a) `VerifyAdminTest`: an anonymous `AuthorizationService` stub where `isAdmin()` and `canEditAllEntities()` are false → `verifyIsAdmin()` throws; admin true → passes; `canEditAllEntities()` true → passes. (b) With a mocked `OrganisationRegistry`, saving an `Image` with `dataOwnerRef = "SHARED"` through `DefaultMergingVersionedSaverService` never calls `validateOrganisationRef`; with `dataOwnerRef = "AKT"` it does (build the service like the existing `FleetVersionedSaverServiceTest` does; read it first for the setup).

- [ ] **Step 2: Run** the two test classes (`-Dtest=VerifyAdminTest,SharedOwnerRegistryTest`). Expected: FAIL.

- [ ] **Step 3: Implement** both changes. Then read `DefaultAuthorizationService` and the test `DummyAuthorizationService`: confirm `verifyIsAdmin()` passes when authorization is disabled (the integration tests run that way). If `isAdmin()` and `canEditAllEntities()` are both false in the disabled mode, override `verifyIsAdmin()` in those implementations so that it passes.

- [ ] **Step 4: Run the Step 2 command, plus `FleetVersionedSaverServiceTest`.** Expected: PASS.

---

### Task 4: Versioning, saver services and deactivators

**Files:**
- Modify: `sobek-service/src/main/java/org/rutebanken/sobek/versioning/VersionCopyMapper.java` (add `ImageType copy(ImageType source)` and `Image copy(Image source)`, same annotations as `DeckPlan copy`: ignore `id`, ignore `keyValues`; and the `@AfterMapping` validity/key-value copying that `Fleet`/`DeckPlan` have; read the file and replicate)
- Modify: `sobek-service/src/main/java/org/rutebanken/sobek/versioning/VersionCreator.java` (two more `instanceof` branches)
- Create: `sobek-service/src/main/java/org/rutebanken/sobek/versioning/save/ImageTypeVersionedSaverService.java`
- Create: `sobek-service/src/main/java/org/rutebanken/sobek/versioning/save/ImageVersionedSaverService.java`
- Create: `sobek-service/src/main/java/org/rutebanken/sobek/service/deactivate/ImageTypeDeactivator.java`, `ImageDeactivator.java`
- Create: `sobek-service/src/main/java/org/rutebanken/sobek/graphql/converter/ImageTypeNeTExIdConverter.java`, `ImageNeTExIdConverter.java` (copy of `FleetNeTExIdConverter` with the new classes)
- Test: `sobek-app/src/test/java/org/rutebanken/sobek/versioning/ImageVersioningTest.java` (`@SpringBootTest`, autowires the services)

**Interfaces:**
- Consumes: `ImageTypeRepository`, `ImageRepository`, `SvgValidator.validate(String)`, `DefaultMergingVersionedSaverService.saveNewVersion(T, EntityInVersionRepository<T>)` and `saveNewVersion(T existing, T new, Instant, repo)`.
- Produces: `ImageTypeVersionedSaverService`: `ImageType saveNewVersion(ImageType newVersion)` and `ImageType saveNewVersion(ImageType existing, ImageType newVersion, Instant defaultValidFrom)`.
  Rules: `code` must match `[A-Za-z0-9_.-]{1,100}`; for `newVersion.netexId == null` an active type with the same `code` → `ValidationException` ("already exists"); for a given `netexId` the existing version's `code` must equal the new one's (code is immutable) or `ValidationException`.
- Produces: `ImageVersionedSaverService`: `Image saveNewVersion(Image newVersion)` and `Image saveNewVersion(Image existing, Image newVersion, Instant defaultValidFrom)`.
  Rules, in order: `dataOwnerRef` non-blank (else `ValidationException`); `svg` through `SvgValidator`; `imageTypeRef` must be the `code` of a current (not deactivated) `ImageType` (else `ValidationException`); then the upsert: if `imageRepository.findCurrent(imageTypeRef, dataOwnerRef)` exists, `newVersion.setNetexId(existing.getNetexId())` before the default saver runs (a deactivated pair has no current image, so a new image with a new id is created).
- Produces: `ImageTypeDeactivator.deactivateImageType(String netexId, Long expectedVersion, Instant deactivateAt)` returning `ImageType`; extra validation function returns an error message when `imageRepository.existsCurrentWithImageType(code)` (the "type in use" rule). `ImageDeactivator.deactivateImage(...)` likewise (no extra validation, `f -> null`). Both follow `FleetDeactivator` exactly.

- [ ] **Step 1: Write failing `ImageVersioningTest`** (admin/no-auth test context, so the services run as in other integration tests):
  - image type: create → version 1; save again with its netexId → version 2, `findCurrentByCode` returns v2; changing `code` on update fails; a second create with the same code fails; invalid code characters (`"a b"`, `""`, 101 chars) fail.
  - image: unknown `imageTypeRef` fails; deactivated image type fails; blank `dataOwnerRef` fails; `"AKT"` owner not in the registry fails (use a ref that the test registry lacks; read `FleetGraphQLTest`/test registry setup for known refs) while `"SHARED"` succeeds; unsafe SVG fails; saving the same (type, owner) twice yields one netexId with versions 1 and 2; `"shared"` (lowercase) fails; deactivate an image and then save the same pair again → a different netexId; deactivating an image type that has a current image fails, and succeeds once the image is deactivated.

- [ ] **Step 2: Run** `mvn -q -pl sobek-app -am test -Dtest=ImageVersioningTest -Dsurefire.failIfNoSpecifiedTests=false`. Expected: FAIL.

- [ ] **Step 3: Implement** the files above. Use `ValidationException` (jakarta) for all rule failures. `VersionCreator.createCopy` returns null today for unknown types, so the two new branches are required for deactivation.

- [ ] **Step 4: Run the Step 2 command.** Expected: PASS.

---

### Task 5: GraphQL queries

**Files:**
- Modify: `sobek-app/src/main/resources/graphql/schema.graphqls`
- Modify: `sobek-app/src/main/java/org/rutebanken/sobek/rest/graphql/GraphQLNames.java` (constants only if the fetchers need new filter keys)
- Modify: `sobek-app/src/main/java/org/rutebanken/sobek/rest/graphql/helpers/FilterHelper.java` (add `getImageTypeRefFromFilter(Map)`, `getCodeFromFilter(Map)`)
- Create: `sobek-app/src/main/java/org/rutebanken/sobek/rest/graphql/fetchers/ImageTypeFetcher.java`, `ImageFetcher.java` (`DataFetcher<Map<String,Object>>`, like `FleetFetcher`)
- Modify: `sobek-app/src/main/java/org/rutebanken/sobek/rest/graphql/QueryController.java`
- Test: `sobek-app/src/test/java/org/rutebanken/sobek/rest/graphql/ImageGraphQLTest.java`

**Interfaces:**
- Produces (schema): `type ImageType { netexId: String! code: String! name: MultilingualString description: MultilingualString keyValues: [KeyValues!] version: String created: DateTime changed: DateTime changedBy: String }`, `type Image { netexId: String! imageTypeRef: String! dataOwnerRef: String! svg: String! keyValues: [KeyValues!] version: String created: DateTime changed: DateTime changedBy: String }`, `ImageTypePage`, `ImagePage` (`content totalElements page size`), `input ImageTypeFilter { netexId: [String!] code: String name: String }` and `input ImageFilter { netexId: [String!] imageTypeRef: String dataOwnerRef: String! }` (check how `FleetFilter` spells the id filter field and copy it).
- Produces (queries): `imageTypes(filter: ImageTypeFilter, page: Int = 0, size: Int = 20): ImageTypePage!`; `images(filter: ImageFilter, page: Int = 0, size: Int = 20): ImagePage!`; `usedImage(imageTypeRef: String!, dataOwnerRef: String!): Image`.
- Behaviour: `imageTypes` has no authorization check. `images` and `usedImage` call `authorizationService.verifyCanViewDataOwner(dataOwnerRef)` unless `dataOwnerRef.equals(Image.SHARED)`. `usedImage` returns `imageRepository.findCurrent(type, owner)` if the owner is not `SHARED` and one exists, else `findCurrent(type, "SHARED")`, else null. Add `@SchemaMapping(typeName = "ImageType"/"Image", field = "changedBy")` mappings as `fleetChangedBy` does if the field needs one.

- [ ] **Step 1: Write failing `ImageGraphQLTest`** (copy the `graphql(String)` helper and setup of `FleetGraphQLTest`; create test data through the repositories/saver services, since the mutations arrive in Task 6): `imageTypes` lists with code/name/description; filter by code; `images` filter by owner; `usedImage("seat","AKT")` returns the SHARED image when AKT has none, AKT's own when it has one (check `dataOwnerRef` of the result), null when neither exists; `usedImage` with owner `"SHARED"` returns the shared one; pagination fields present.

- [ ] **Step 2: Run** `mvn -q -pl sobek-app -am test -Dtest=ImageGraphQLTest -Dsurefire.failIfNoSpecifiedTests=false`. Expected: FAIL.

- [ ] **Step 3: Implement** the schema, fetchers and `QueryController` methods (add the new constructor dependencies by hand; `QueryController` methods are `@QueryMapping @Transactional(readOnly = true)` building the `DataFetchingEnvironment` as `fleets(...)` does).

- [ ] **Step 4: Run the Step 2 command.** Expected: PASS.

---

### Task 6: GraphQL mutations and authorization

**Files:**
- Modify: `sobek-app/src/main/resources/graphql/schema.graphqls`
- Modify: `sobek-app/src/main/java/org/rutebanken/sobek/rest/graphql/MutationController.java`
- Test: `sobek-app/src/test/java/org/rutebanken/sobek/rest/graphql/ImageGraphQLTest.java` (extend) and `sobek-app/src/test/java/org/rutebanken/sobek/rest/graphql/ImageAuthorizationGraphQLTest.java`

**Interfaces:**
- Produces (schema): `input ImageTypeInput { netexId: String code: String! name: MultilingualStringInput description: MultilingualStringInput keyValues: [KeyValuesInput!] }`, `input ImageInput { imageTypeRef: String! dataOwnerRef: String! svg: String! keyValues: [KeyValuesInput!] }`. Mutations: `createOrUpdateImageType(input: ImageTypeInput!): String`, `deactivateImageType(input: DeactivateInput!): ImageType`, `createOrUpdateImage(input: ImageInput!): String`, `deactivateImage(input: DeactivateInput!): Image`.
- Behaviour: `createOrUpdateImageType`: `authorizationService.verifyIsAdmin()`, then `imageTypeIdConverter.convertIncomingId(input)`, `addKeyValues(input, env)` (the existing helper takes a `Fleet`; generalise its parameter to `DataManagedObjectStructure` instead of copying it), and, when `netexId` is null and a current type with the same code exists, set its `netexId` (update by code), then `ImageTypeVersionedSaverService.saveNewVersion`; returns the netexId. `deactivateImageType`: `verifyIsAdmin()` then the deactivator. `createOrUpdateImage`: `verifyCanEditEntities(List.of(input))` (admins pass; for `"SHARED"` no organisation matches, so non-admins are refused), then `ImageNeTExIdConverter` is not needed (input has no id), `addKeyValues`, `ImageVersionedSaverService.saveNewVersion`; returns the netexId. `deactivateImage`: the deactivator (it verifies edit rights on the previous version).

- [ ] **Step 1: Write failing tests.**
  - In `ImageGraphQLTest`, through mutations only: create image type (returns id); same code again with no id updates it to version 2; create shared image and organisation image; `usedImage` fallback and override; update an image keeps one netexId and bumps `version`; deactivate the override → `usedImage` returns shared again; unknown type ref returns a GraphQL error; unsafe SVG returns an error; deactivating a type in use returns an error; `description` of an image type round-trips (multilingual `value`/`lang`).
  - `ImageAuthorizationGraphQLTest`: copy the setup of `FleetVisibilityGraphQLTest` (read it first; it shows how to run with an organisation-scoped authorization configuration, via `SingleOrganisationAuthorizationConfiguration`). Cases: an editor of AKT can create an AKT image, cannot create a `"SHARED"` image, cannot create an image type, cannot create an image for another organisation, cannot read another organisation's `images`, but can read `"SHARED"` images and `imageTypes` and call `usedImage("t","SHARED")`; an admin can do all of it.

- [ ] **Step 2: Run** `mvn -q -pl sobek-app -am test -Dtest=ImageGraphQLTest,ImageAuthorizationGraphQLTest -Dsurefire.failIfNoSpecifiedTests=false`. Expected: FAIL.

- [ ] **Step 3: Implement** schema additions and `MutationController` methods (constructor dependencies added by hand; keep `@MutationMapping`; class-level `@Transactional` already rolls back on `ValidationException`/`AccessDeniedException`).

- [ ] **Step 4: Run the Step 2 command, then the existing `FleetGraphQLTest`, `GraphQLMutationsTest` and `FleetVisibilityGraphQLTest` to confirm nothing regressed** (the `addKeyValues` signature change and `DefaultMergingVersionedSaverService` change touch shared code). Expected: PASS.

---

### Task 7: Full verification

- [ ] **Step 1: Run the whole build** `mvn clean install` (Docker running). Expected: BUILD SUCCESS, no failing tests.
- [ ] **Step 2: Add a short section to `docs/data-model.md`** (read it first, and follow its format) naming `ImageType` and `Image` and stating that they are GraphQL-only and not exported to NeTEx.
- [ ] **Step 3: Report to the user** what was built and the exact test results, and ask whether to commit.
