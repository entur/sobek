package org.rutebanken.sobek.service.deactivate;

import jakarta.validation.ValidationException;
import org.rutebanken.sobek.auth.AuthorizationService;
import org.rutebanken.sobek.auth.UsernameFetcher;
import org.rutebanken.sobek.model.image.Image;
import org.rutebanken.sobek.repository.ImageRepository;
import org.rutebanken.sobek.versioning.VersionCreator;
import org.rutebanken.sobek.versioning.save.ImageVersionedSaverService;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class ImageDeactivator extends GenericDeactivator<Image> {

    private final ImageVersionedSaverService imageVersionedSaverService;
    private final ImageRepository imageRepository;

    public ImageDeactivator(ImageVersionedSaverService imageVersionedSaverService,
                            ImageRepository imageRepository,
                            AuthorizationService authorizationService,
                            UsernameFetcher usernameFetcher,
                            VersionCreator versionCreator) {
        super(usernameFetcher, versionCreator, authorizationService, Image.class);
        this.imageVersionedSaverService = imageVersionedSaverService;
        this.imageRepository = imageRepository;
    }

    public Image deactivateImage(String netexId, Long expectedVersion, Instant deactivateAt) throws ValidationException {
        return super.deactivateObject(netexId, expectedVersion, deactivateAt, "image", imageRepository::findFirstByNetexIdOrderByVersionDesc, imageVersionedSaverService::saveNewVersion, image -> null);
    }
}
