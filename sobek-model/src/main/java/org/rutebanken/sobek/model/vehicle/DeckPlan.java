package org.rutebanken.sobek.model.vehicle;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Transient;
import lombok.Getter;
import lombok.Setter;
import org.rutebanken.sobek.model.*;
import org.rutebanken.sobek.model.authorization.OwnedEntity;

import java.util.List;

@Entity
@Getter
@Setter
public class DeckPlan extends DataManagedObjectStructure implements OwnedEntity {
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

    @Enumerated(EnumType.STRING)
    private VehicleOrientationEnumeration orientation;

    @Transient
    private ValidityConditions_RelStructure configurationConditions;

    private String dataOwnerRef;

    @Override
    public String getDataOwnerRef() {
        return dataOwnerRef;
    }

    @Override
    public void setDataOwnerRef(String dataOwnerRef) {
        this.dataOwnerRef = dataOwnerRef;
    }

    @OneToMany(cascade = CascadeType.ALL)
    private List<DeckLevel> deckLevels;

    @OneToMany(cascade = CascadeType.ALL)
    private List<Deck> decks;

    @Override
    public void mergeWithExistingVersion(EntityInVersionStructure existingVersion) {
        if(existingVersion instanceof DeckPlan dpExisting) {
            mergeKeyValues(dpExisting);
        }
    }
}
