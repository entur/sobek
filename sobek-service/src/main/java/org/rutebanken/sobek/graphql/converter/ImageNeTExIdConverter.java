package org.rutebanken.sobek.graphql.converter;

import org.rutebanken.sobek.model.image.Image;
import org.rutebanken.sobek.netex.id.NetexIdHelper;
import org.rutebanken.sobek.netex.id.ValidPrefixList;
import org.rutebanken.sobek.repository.generic.GenericEntityInVersionRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Matches images from the Sobek ID or imported/original ID
 */
@Transactional
@Component
public class ImageNeTExIdConverter extends GenericNeTExIdConverter<Image> {

    public ImageNeTExIdConverter(ValidPrefixList validPrefixList, NetexIdHelper netexIdHelper, GenericEntityInVersionRepository genericEntityInVersionRepository) {
        super(validPrefixList, netexIdHelper, genericEntityInVersionRepository, Image.class);
    }
}
