package org.rutebanken.sobek.versioning.save;

import jakarta.validation.ValidationException;
import org.rutebanken.sobek.model.image.ImageType;
import org.rutebanken.sobek.repository.ImageTypeRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.regex.Pattern;

@Component
public class ImageTypeVersionedSaverService {

    private static final Pattern CODE_PATTERN = Pattern.compile("[A-Za-z0-9_.-]{1,100}");

    private final ImageTypeRepository imageTypeRepository;
    private final DefaultMergingVersionedSaverService defaultVersionedSaverService;

    public ImageTypeVersionedSaverService(ImageTypeRepository imageTypeRepository, DefaultMergingVersionedSaverService defaultVersionedSaverService) {
        this.imageTypeRepository = imageTypeRepository;
        this.defaultVersionedSaverService = defaultVersionedSaverService;
    }

    public ImageType saveNewVersion(ImageType newVersion) {
        validateCode(newVersion);
        ImageType existing = newVersion.getNetexId() == null ? null
                : imageTypeRepository.findFirstByNetexIdOrderByVersionDesc(newVersion.getNetexId());
        if (existing != null) {
            verifyCodeUnchanged(existing, newVersion);
        }
        verifyCodeNotUsedByAnother(newVersion);
        return defaultVersionedSaverService.saveNewVersion(newVersion, imageTypeRepository);
    }

    public ImageType saveNewVersion(ImageType existingVersion, ImageType newVersion, Instant defaultValidFrom) {
        validateCode(newVersion);
        verifyCodeUnchanged(existingVersion, newVersion);
        verifyCodeNotUsedByAnother(newVersion);
        return defaultVersionedSaverService.saveNewVersion(existingVersion, newVersion, defaultValidFrom, imageTypeRepository);
    }

    /**
     * Also for a new version of an existing image type: it may have been deactivated, and its code taken by a new one.
     */
    private void verifyCodeNotUsedByAnother(ImageType newVersion) {
        imageTypeRepository.findCurrentByCode(newVersion.getCode())
                .filter(current -> !current.getNetexId().equals(newVersion.getNetexId()))
                .ifPresent(current -> {
                    throw new ValidationException("An image type with the code " + newVersion.getCode() + " already exists");
                });
    }

    private static void validateCode(ImageType imageType) {
        if (imageType.getCode() == null || !CODE_PATTERN.matcher(imageType.getCode()).matches()) {
            throw new ValidationException("The code of an image type must be 1-100 characters of letters, digits, '_', '.' and '-'");
        }
    }

    private static void verifyCodeUnchanged(ImageType existing, ImageType newVersion) {
        if (!existing.getCode().equals(newVersion.getCode())) {
            throw new ValidationException("The code of image type " + existing.getNetexId() + " is " + existing.getCode()
                    + " and cannot be changed to " + newVersion.getCode());
        }
    }
}
