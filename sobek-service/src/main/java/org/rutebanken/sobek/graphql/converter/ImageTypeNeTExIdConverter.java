package org.rutebanken.sobek.graphql.converter;

import org.rutebanken.sobek.model.image.ImageType;
import org.rutebanken.sobek.netex.id.NetexIdHelper;
import org.rutebanken.sobek.netex.id.ValidPrefixList;
import org.rutebanken.sobek.repository.generic.GenericEntityInVersionRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Matches image types from the Sobek ID or imported/original ID
 */
@Transactional
@Component
public class ImageTypeNeTExIdConverter extends GenericNeTExIdConverter<ImageType> {

    public ImageTypeNeTExIdConverter(ValidPrefixList validPrefixList, NetexIdHelper netexIdHelper, GenericEntityInVersionRepository genericEntityInVersionRepository) {
        super(validPrefixList, netexIdHelper, genericEntityInVersionRepository, ImageType.class);
    }
}
