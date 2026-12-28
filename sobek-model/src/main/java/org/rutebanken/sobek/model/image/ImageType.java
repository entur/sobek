package org.rutebanken.sobek.model.image;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import lombok.Getter;
import lombok.Setter;
import org.rutebanken.sobek.model.DataManagedObjectStructure;
import org.rutebanken.sobek.model.EmbeddableMultilingualString;
import org.rutebanken.sobek.model.EntityInVersionStructure;

/**
 * A kind of image, such as a seat or a toilet. Shared between all organisations, so it has no data owner. It is only
 * available in GraphQL: it is not mapped to NeTEx.
 */
@Entity
@Getter
@Setter
public class ImageType extends DataManagedObjectStructure {

    /**
     * What an {@link Image} refers to (its imageTypeRef). A string chosen by the user, not a NeTEx id. Fixed after creation.
     */
    @Column(nullable = false, updatable = false)
    private String code;

    @AttributeOverrides({
            @AttributeOverride(name = "value", column = @Column(name = "name_value")),
            @AttributeOverride(name = "lang", column = @Column(name = "name_lang", length = 5))
    })
    @Embedded
    private EmbeddableMultilingualString name;

    @AttributeOverrides({
            @AttributeOverride(name = "value", column = @Column(name = "description_value", columnDefinition = "TEXT")),
            @AttributeOverride(name = "lang", column = @Column(name = "description_lang", length = 5))
    })
    @Embedded
    private EmbeddableMultilingualString description;

    @Override
    public void mergeWithExistingVersion(EntityInVersionStructure existingVersion) {
        if (existingVersion instanceof ImageType imageTypeExisting) {
            mergeKeyValues(imageTypeExisting);
        }
    }
}
