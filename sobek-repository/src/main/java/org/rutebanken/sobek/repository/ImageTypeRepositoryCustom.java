package org.rutebanken.sobek.repository;

import org.rutebanken.sobek.model.image.ImageType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

public interface ImageTypeRepositoryCustom extends DataManagedObjectStructureRepository<ImageType> {

    /**
     * Current image types, optionally limited to a list of NeTEx ids, a code (exactly) and a name (a part of the name, in any case).
     */
    Page<ImageType> findCurrentFiltered(List<String> netexIds, String code, String name, Pageable pageable);

    Optional<ImageType> findCurrentByCode(String code);
}
