package org.rutebanken.sobek.model.image;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import lombok.Getter;
import lombok.Setter;
import org.rutebanken.sobek.model.DataManagedObjectStructure;
import org.rutebanken.sobek.model.EntityInVersionStructure;
import org.rutebanken.sobek.model.authorization.OwnedEntity;

/**
 * An SVG image of an {@link ImageType}. The image of data owner {@link #SHARED} is used by all organisations, unless
 * the organisation has an image of its own for the image type. Only available in GraphQL: it is not mapped to NeTEx.
 */
@Entity
@Getter
@Setter
public class Image extends DataManagedObjectStructure implements OwnedEntity {

    /** The data owner of the images that every organisation can use. Not an organisation in the registry. */
    public static final String SHARED = "SHARED";

    /** The code of the image type. */
    @Column(nullable = false)
    private String imageTypeRef;

    @Column(nullable = false)
    private String dataOwnerRef;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String svg;

    /** Whether the data owner is {@link #SHARED}: exactly, so "shared" in any other case is an organisation like any other. */
    public static boolean isShared(String dataOwnerRef) {
        return SHARED.equals(dataOwnerRef);
    }

    @Override
    public boolean hasRegisteredDataOwner() {
        return !isShared(dataOwnerRef);
    }

    @Override
    public void mergeWithExistingVersion(EntityInVersionStructure existingVersion) {
        if (existingVersion instanceof Image imageExisting) {
            mergeKeyValues(imageExisting);
        }
    }
}
