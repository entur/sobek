package org.rutebanken.sobek.repository;

import org.rutebanken.sobek.model.image.Image;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

public interface ImageRepositoryCustom extends DataManagedObjectStructureRepository<Image> {

    /**
     * Current images, optionally limited to a data owner (exactly: the shared images are the ones of data owner SHARED),
     * a list of NeTEx ids and an image type.
     */
    Page<Image> findCurrentFiltered(String dataOwnerRef, List<String> netexIds, String imageTypeRef, Pageable pageable);

    Optional<Image> findCurrent(String imageTypeRef, String dataOwnerRef);

    /**
     * True if a current image (of any data owner) has the image type.
     */
    boolean existsCurrentWithImageType(String imageTypeRef);
}
