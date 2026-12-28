package org.rutebanken.sobek.versioning.save;

import jakarta.validation.ValidationException;
import org.rutebanken.sobek.image.SvgValidator;
import org.rutebanken.sobek.model.image.Image;
import org.rutebanken.sobek.model.image.ImageType;
import org.rutebanken.sobek.repository.ImageRepository;
import org.rutebanken.sobek.repository.ImageTypeRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Objects;

@Component
public class ImageVersionedSaverService {

    private final ImageRepository imageRepository;
    private final ImageTypeRepository imageTypeRepository;
    private final DefaultMergingVersionedSaverService defaultVersionedSaverService;
    private final SvgValidator svgValidator;

    public ImageVersionedSaverService(ImageRepository imageRepository, ImageTypeRepository imageTypeRepository,
                                      DefaultMergingVersionedSaverService defaultVersionedSaverService, SvgValidator svgValidator) {
        this.imageRepository = imageRepository;
        this.imageTypeRepository = imageTypeRepository;
        this.defaultVersionedSaverService = defaultVersionedSaverService;
        this.svgValidator = svgValidator;
    }

    /**
     * An image is identified by its image type and data owner: saving one that exists makes a new version of it. A pair
     * without a current image (never made, or deactivated) gets a new image.
     */
    public Image saveNewVersion(Image newVersion) {
        validate(newVersion);
        if (newVersion.getNetexId() != null) {
            Image existing = imageRepository.findFirstByNetexIdOrderByVersionDesc(newVersion.getNetexId());
            if (existing != null) {
                verifyIdentityUnchanged(existing, newVersion);
            }
        }
        imageRepository.findCurrent(newVersion.getImageTypeRef(), newVersion.getDataOwnerRef())
                .ifPresent(existing -> newVersion.setNetexId(existing.getNetexId()));
        return defaultVersionedSaverService.saveNewVersion(newVersion, imageRepository);
    }

    public Image saveNewVersion(Image existingVersion, Image newVersion, Instant defaultValidFrom) {
        verifyIdentityUnchanged(existingVersion, newVersion);
        // A copy of an image that was valid when it was saved, as when it is deactivated
        return defaultVersionedSaverService.saveNewVersion(existingVersion, newVersion, defaultValidFrom, imageRepository);
    }

    private void validate(Image image) {
        if (image.getDataOwnerRef() == null || image.getDataOwnerRef().isBlank()) {
            throw new ValidationException("An image must have a data owner: an organisation, or " + Image.SHARED + " for the shared images");
        }
        svgValidator.validate(image.getSvg());
        ImageType imageType = image.getImageTypeRef() == null ? null
                : imageTypeRepository.findCurrentByCode(image.getImageTypeRef()).orElse(null);
        if (imageType == null) {
            throw new ValidationException("There is no active image type with the code " + image.getImageTypeRef());
        }
        // Still active, but the image would be left with a dead image type when the date passes
        Instant endDate = imageType.getValidBetween().getToDate();
        if (endDate != null) {
            throw new ValidationException("The image type " + imageType.getCode() + " is deactivated from " + endDate
                    + ", so images of it cannot be saved");
        }
    }

    /**
     * The image type and the data owner are what identifies an image, so they are fixed for a NeTEx id.
     */
    private static void verifyIdentityUnchanged(Image existing, Image newVersion) {
        if (!Objects.equals(existing.getImageTypeRef(), newVersion.getImageTypeRef())
                || !Objects.equals(existing.getDataOwnerRef(), newVersion.getDataOwnerRef())) {
            throw new ValidationException("The image " + existing.getNetexId() + " is of the image type " + existing.getImageTypeRef()
                    + " and owned by " + existing.getDataOwnerRef() + ". The image type and the data owner cannot be changed");
        }
    }
}
