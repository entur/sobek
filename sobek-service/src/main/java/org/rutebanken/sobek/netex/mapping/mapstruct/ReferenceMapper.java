package org.rutebanken.sobek.netex.mapping.mapstruct;

import org.entur.netex2.model.VersionOfObjectRefStructure;
import org.rutebanken.sobek.model.DataManagedObjectStructure;
import org.rutebanken.sobek.netex.id.CodespaceType;
import org.rutebanken.sobek.netex.mapping.context.MappingContext;
import org.rutebanken.sobek.repository.reference.ReferenceResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Generic helper for resolving NeTEx reference structures to Sobek entities.
 * This class provides utility methods for resolving references that inherit from VersionOfObjectRefStructure.
 */
public class ReferenceMapper {

    private static final Logger logger = LoggerFactory.getLogger(ReferenceMapper.class);

    /**
     * Resolves a VersionOfObjectRefStructure to its corresponding entity using ReferenceResolver.
     *
     * @param refStructure the reference structure to resolve
     * @param targetClass  the expected entity class
     * @param context      the mapping context containing the reference resolver
     * @param <T>          the entity type extending DataManagedObjectStructure
     * @return the resolved entity, or null if resolution fails or resolver is not available
     */
    public static <T extends DataManagedObjectStructure> T resolveReference(
            VersionOfObjectRefStructure refStructure,
            Class<T> targetClass,
            MappingContext context
    ) {
        if (refStructure == null || refStructure.getRef() == null) {
            return null;
        }

        if (context.getReferenceResolver() == null) {
            return null;
        }

        try {
            ReferenceResolver resolver = context.getReferenceResolver();
            return resolver.resolve(
                    refStructure.getRef(),
                    versionToResolve(refStructure, targetClass, context),
                    targetClass
            );
        } catch (IllegalArgumentException e) {
            // The supplied ref is malformed or non-existent, so we return null
            return null;
        }
    }

    /**
     * The version of an incoming reference means something only for an id Sobek issued (its own codespace). In any
     * other codespace it is the sender's numbering, which Sobek discards when it saves the object under a version of
     * its own, so the latest version is resolved. Otherwise a file that refers to version 0 of an object that Sobek
     * holds as version 2 could not be imported.
     */
    private static String versionToResolve(VersionOfObjectRefStructure refStructure, Class<?> targetClass, MappingContext context) {
        if (context.getValidPrefixList() == null
                || context.getValidPrefixList().getCodespaceTypeOf(refStructure.getRef(), targetClass) == CodespaceType.SOBEK) {
            return refStructure.getVersion();
        }
        if (refStructure.getVersion() != null && !"any".equals(refStructure.getVersion())) {
            logger.debug("Ignoring version {} of the reference {}: the id is not in Sobek's own codespace, so the latest version is used",
                    refStructure.getVersion(), refStructure.getRef());
        }
        return null;
    }

    /**
     * The latest version of the object a reference names, whatever version the reference asks for. For an error message
     * that tells "the object exists, but not in that version" from "there is no such object".
     *
     * @return the latest version, or null if there is no such object (or no resolver)
     */
    public static <T extends DataManagedObjectStructure> Long latestVersionOf(
            VersionOfObjectRefStructure refStructure,
            Class<T> targetClass,
            MappingContext context
    ) {
        if (refStructure == null || refStructure.getRef() == null || context.getReferenceResolver() == null) {
            return null;
        }
        try {
            T latest = context.getReferenceResolver().resolve(refStructure.getRef(), null, targetClass);
            return latest == null ? null : latest.getVersion();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * The end of an error message for a reference that was not resolved: ", which does not exist." or, when the object
     * exists but not in the version of the reference, that version and the latest one.
     */
    public static <T extends DataManagedObjectStructure> String notFoundDetail(
            VersionOfObjectRefStructure refStructure,
            Class<T> targetClass,
            MappingContext context
    ) {
        Long latest = latestVersionOf(refStructure, targetClass, context);
        if (latest == null) {
            return ", which does not exist.";
        }
        return " in version " + refStructure.getVersion() + ", which does not exist. The latest version is " + latest + ".";
    }

    /**
     * Extracts the ref string from a VersionOfObjectRefStructure.
     *
     * @param refStructure the reference structure
     * @return the ref string, or null if the structure is null
     */
    public static String extractRef(VersionOfObjectRefStructure refStructure) {
        return refStructure != null ? refStructure.getRef() : null;
    }

    /**
     * Creates a VersionOfObjectRefStructure from an entity.
     *
     * @param entity       the entity to create a reference from
     * @param refClass     the reference structure class to instantiate
     * @param <R>          the reference type extending VersionOfObjectRefStructure
     * @return a new reference structure, or null if entity is null or has no netexId
     */
    public static <R extends VersionOfObjectRefStructure> R createReference(
            DataManagedObjectStructure entity,
            Class<R> refClass
    ) {
        if (entity == null || entity.getNetexId() == null) {
            return null;
        }

        try {
            R reference = refClass.getDeclaredConstructor().newInstance();
            reference.setRef(entity.getNetexId());
            reference.setVersion(String.valueOf(entity.getVersion()));
            return reference;
        } catch (Exception e) {
            throw new RuntimeException("Failed to create reference structure: " + refClass.getName(), e);
        }
    }

    /**
     * Creates a VersionOfObjectRefStructure from a ref string.
     *
     * @param ref      the reference string
     * @param refClass the reference structure class to instantiate
     * @param <R>      the reference type extending VersionOfObjectRefStructure
     * @return a new reference structure, or null if ref is null
     */
    public static <R extends VersionOfObjectRefStructure> R createReference(
            String ref,
            Class<R> refClass
    ) {
        if (ref == null) {
            return null;
        }

        try {
            R reference = refClass.getDeclaredConstructor().newInstance();
            reference.setRef(ref);
            return reference;
        } catch (Exception e) {
            throw new RuntimeException("Failed to create reference structure: " + refClass.getName(), e);
        }
    }
}