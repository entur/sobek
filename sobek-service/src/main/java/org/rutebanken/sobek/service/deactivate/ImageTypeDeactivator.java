package org.rutebanken.sobek.service.deactivate;

import jakarta.validation.ValidationException;
import org.rutebanken.sobek.auth.AuthorizationService;
import org.rutebanken.sobek.auth.UsernameFetcher;
import org.rutebanken.sobek.model.image.ImageType;
import org.rutebanken.sobek.repository.ImageRepository;
import org.rutebanken.sobek.repository.ImageTypeRepository;
import org.rutebanken.sobek.versioning.VersionCreator;
import org.rutebanken.sobek.versioning.save.ImageTypeVersionedSaverService;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class ImageTypeDeactivator extends GenericDeactivator<ImageType> {

    private final ImageTypeVersionedSaverService imageTypeVersionedSaverService;
    private final ImageTypeRepository imageTypeRepository;
    private final ImageRepository imageRepository;

    public ImageTypeDeactivator(ImageTypeVersionedSaverService imageTypeVersionedSaverService,
                                ImageTypeRepository imageTypeRepository,
                                ImageRepository imageRepository,
                                AuthorizationService authorizationService,
                                UsernameFetcher usernameFetcher,
                                VersionCreator versionCreator) {
        super(usernameFetcher, versionCreator, authorizationService, ImageType.class);
        this.imageTypeVersionedSaverService = imageTypeVersionedSaverService;
        this.imageTypeRepository = imageTypeRepository;
        this.imageRepository = imageRepository;
    }

    public ImageType deactivateImageType(String netexId, Long expectedVersion, Instant deactivateAt) throws ValidationException {
        return super.deactivateObject(netexId, expectedVersion, deactivateAt, "image type", imageTypeRepository::findFirstByNetexIdOrderByVersionDesc,
                imageTypeVersionedSaverService::saveNewVersion,
                imageType -> imageRepository.existsCurrentWithImageType(imageType.getCode())
                        ? "The image type " + imageType.getCode() + " cannot be deactivated: it has images that are in use" : null);
    }
}
