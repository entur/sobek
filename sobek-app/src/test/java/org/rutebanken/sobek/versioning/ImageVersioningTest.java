package org.rutebanken.sobek.versioning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doNothing;

import jakarta.validation.ValidationException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.rutebanken.sobek.auth.AuthorizationService;
import org.rutebanken.sobek.model.EmbeddableMultilingualString;
import org.rutebanken.sobek.model.image.Image;
import org.rutebanken.sobek.model.image.ImageType;
import org.rutebanken.sobek.repository.ImageRepository;
import org.rutebanken.sobek.repository.ImageTypeRepository;
import org.rutebanken.sobek.service.deactivate.ImageDeactivator;
import org.rutebanken.sobek.service.deactivate.ImageTypeDeactivator;
import org.rutebanken.sobek.versioning.save.ImageTypeVersionedSaverService;
import org.rutebanken.sobek.versioning.save.ImageVersionedSaverService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Transactional;

/** The services run as an administrator: the shared images have no data owner that a user can be authorized for. */
@SpringBootTest
@Transactional
class ImageVersioningTest {

    private static final String SVG = "<svg xmlns=\"http://www.w3.org/2000/svg\"><rect width=\"1\" height=\"1\"/></svg>";
    private static final String OTHER_SVG = "<svg xmlns=\"http://www.w3.org/2000/svg\"><circle r=\"1\"/></svg>";

    @Autowired
    private ImageTypeVersionedSaverService imageTypeSaver;
    @Autowired
    private ImageVersionedSaverService imageSaver;
    @Autowired
    private ImageTypeDeactivator imageTypeDeactivator;
    @Autowired
    private ImageDeactivator imageDeactivator;
    @Autowired
    private ImageTypeRepository imageTypeRepository;
    @Autowired
    private ImageRepository imageRepository;

    @MockitoSpyBean
    private AuthorizationService authorizationService;

    @BeforeEach
    void clean() {
        doNothing().when(authorizationService).verifyCanEditEntities(org.mockito.ArgumentMatchers.any());
        imageRepository.deleteAll();
        imageTypeRepository.deleteAll();
    }

    private ImageType newType(String code) {
        ImageType type = new ImageType();
        type.setCode(code);
        type.setName(new EmbeddableMultilingualString("Name " + code, "en"));
        type.setDescription(new EmbeddableMultilingualString("Description " + code, "en"));
        return type;
    }

    private Image newImage(String typeRef, String owner, String svg) {
        Image image = new Image();
        image.setImageTypeRef(typeRef);
        image.setDataOwnerRef(owner);
        image.setSvg(svg);
        return image;
    }

    @Test
    @DisplayName("Saving an image type with its id makes version 2, and the code lookup finds the current one")
    void imageTypeIsVersioned() {
        ImageType first = imageTypeSaver.saveNewVersion(newType("SEAT"));
        assertThat(first.getVersion()).isEqualTo(1);

        ImageType update = newType("SEAT");
        update.setNetexId(first.getNetexId());
        update.setName(new EmbeddableMultilingualString("Seat renamed", "en"));
        ImageType second = imageTypeSaver.saveNewVersion(update);

        assertThat(second.getVersion()).isEqualTo(2);
        assertThat(second.getNetexId()).isEqualTo(first.getNetexId());
        ImageType current = imageTypeRepository.findCurrentByCode("SEAT").orElseThrow();
        assertThat(current.getVersion()).isEqualTo(2);
        assertThat(current.getName().getValue()).isEqualTo("Seat renamed");
    }

    @Test
    @DisplayName("The code of an image type cannot be changed")
    void codeIsImmutable() {
        ImageType first = imageTypeSaver.saveNewVersion(newType("SEAT"));
        ImageType update = newType("CHAIR");
        update.setNetexId(first.getNetexId());

        assertThatThrownBy(() -> imageTypeSaver.saveNewVersion(update))
                .isInstanceOf(ValidationException.class).hasMessageContaining("code");
        assertThat(imageTypeRepository.findCurrentByCode("SEAT").orElseThrow().getVersion()).isEqualTo(1);
    }

    @Test
    @DisplayName("A second image type with the code of an active one is rejected")
    void duplicateCodeIsRejected() {
        imageTypeSaver.saveNewVersion(newType("SEAT"));

        assertThatThrownBy(() -> imageTypeSaver.saveNewVersion(newType("SEAT")))
                .isInstanceOf(ValidationException.class).hasMessageContaining("already exists");
    }

    @Test
    @DisplayName("A code of other characters than letters, digits and _.- or of the wrong length is rejected")
    void invalidCodeIsRejected() {
        for (String code : new String[]{"a b", "", "x".repeat(101), null}) {
            assertThatThrownBy(() -> imageTypeSaver.saveNewVersion(newType(code)))
                    .as("code '%s'", code)
                    .isInstanceOf(ValidationException.class);
        }
        assertThat(imageTypeSaver.saveNewVersion(newType("x".repeat(100))).getVersion()).isEqualTo(1);
    }

    @Test
    @DisplayName("An image of an image type that does not exist is rejected")
    void unknownImageTypeIsRejected() {
        assertThatThrownBy(() -> imageSaver.saveNewVersion(newImage("NOPE", Image.SHARED, SVG)))
                .isInstanceOf(ValidationException.class).hasMessageContaining("NOPE");
    }

    @Test
    @DisplayName("An image of a deactivated image type is rejected")
    void deactivatedImageTypeIsRejected() {
        ImageType type = imageTypeSaver.saveNewVersion(newType("SEAT"));
        imageTypeDeactivator.deactivateImageType(type.getNetexId(), 1L, Instant.now());

        assertThatThrownBy(() -> imageSaver.saveNewVersion(newImage("SEAT", Image.SHARED, SVG)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    @DisplayName("A blank data owner is rejected")
    void blankOwnerIsRejected() {
        imageTypeSaver.saveNewVersion(newType("SEAT"));

        assertThatThrownBy(() -> imageSaver.saveNewVersion(newImage("SEAT", " ", SVG)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> imageSaver.saveNewVersion(newImage("SEAT", null, SVG)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    @DisplayName("SHARED and a known organisation can own an image; an unknown organisation and lowercase 'shared' cannot")
    void ownerMustBeSharedOrKnownOrganisation() {
        imageTypeSaver.saveNewVersion(newType("SEAT"));

        assertThat(imageSaver.saveNewVersion(newImage("SEAT", "SHARED", SVG)).getDataOwnerRef()).isEqualTo("SHARED");
        assertThat(imageSaver.saveNewVersion(newImage("SEAT", "AKT", SVG)).getDataOwnerRef()).isEqualTo("AKT");
        assertThatThrownBy(() -> imageSaver.saveNewVersion(newImage("SEAT", "ZZZ_UNKNOWN_ORG", SVG)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> imageSaver.saveNewVersion(newImage("SEAT", "shared", SVG)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    @DisplayName("An unsafe SVG is rejected and nothing is saved")
    void unsafeSvgIsRejected() {
        imageTypeSaver.saveNewVersion(newType("SEAT"));

        assertThatThrownBy(() -> imageSaver.saveNewVersion(newImage("SEAT", "SHARED",
                "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>")))
                .isInstanceOf(ValidationException.class);
        assertThat(imageRepository.findCurrent("SEAT", "SHARED")).isEmpty();
    }

    @Test
    @DisplayName("Saving the same image type and owner twice is two versions of one image")
    void upsertMakesNewVersionOfSameImage() {
        imageTypeSaver.saveNewVersion(newType("SEAT"));

        Image first = imageSaver.saveNewVersion(newImage("SEAT", "SHARED", SVG));
        Image second = imageSaver.saveNewVersion(newImage("SEAT", "SHARED", OTHER_SVG));

        assertThat(first.getVersion()).isEqualTo(1);
        assertThat(second.getVersion()).isEqualTo(2);
        assertThat(second.getNetexId()).isEqualTo(first.getNetexId());
        Image current = imageRepository.findCurrent("SEAT", "SHARED").orElseThrow();
        assertThat(current.getVersion()).isEqualTo(2);
        assertThat(current.getSvg()).isEqualTo(OTHER_SVG);
    }

    @Test
    @DisplayName("After an image is deactivated, saving the same pair makes a new image with a new id")
    void deactivatedPairGetsNewImage() {
        imageTypeSaver.saveNewVersion(newType("SEAT"));
        Image first = imageSaver.saveNewVersion(newImage("SEAT", "AKT", SVG));

        imageDeactivator.deactivateImage(first.getNetexId(), 1L, Instant.now());
        assertThat(imageRepository.findCurrent("SEAT", "AKT")).isEmpty();

        Image again = imageSaver.saveNewVersion(newImage("SEAT", "AKT", SVG));

        assertThat(again.getNetexId()).isNotEqualTo(first.getNetexId());
        assertThat(again.getVersion()).isEqualTo(1);
        assertThat(imageRepository.findCurrent("SEAT", "AKT").orElseThrow().getNetexId()).isEqualTo(again.getNetexId());
    }

    @Test
    @DisplayName("An image type with a current image cannot be deactivated, until the image is")
    void imageTypeInUseCannotBeDeactivated() {
        ImageType type = imageTypeSaver.saveNewVersion(newType("SEAT"));
        Image image = imageSaver.saveNewVersion(newImage("SEAT", "SHARED", SVG));

        assertThatThrownBy(() -> imageTypeDeactivator.deactivateImageType(type.getNetexId(), 1L, Instant.now()))
                .isInstanceOf(ValidationException.class);
        assertThat(imageTypeRepository.findCurrentByCode("SEAT")).isPresent();

        imageDeactivator.deactivateImage(image.getNetexId(), 1L, Instant.now());
        imageTypeDeactivator.deactivateImageType(type.getNetexId(), 1L, Instant.now());

        assertThat(imageTypeRepository.findCurrentByCode("SEAT")).isEmpty();
    }

    @Test
    @DisplayName("A new version has its own key value rows and keeps the validity of its own chain")
    void keyValuesAreCopiedPerVersion() {
        ImageType type = newType("SEAT");
        type.addKeyValue("origin", "test");
        ImageType first = imageTypeSaver.saveNewVersion(type);

        ImageType update = newType("SEAT");
        update.setNetexId(first.getNetexId());
        update.addKeyValue("origin", "test");
        imageTypeSaver.saveNewVersion(update);

        ImageType current = imageTypeRepository.findCurrentByCode("SEAT").orElseThrow();
        assertThat(current.getVersion()).isEqualTo(2);
        assertThat(current.getKeyValues()).extracting(kv -> kv.getKey()).containsExactly("origin");
    }

    @Test
    @DisplayName("The image type and the owner of an image cannot be changed by giving its id")
    void identityOfImageCannotBeChanged() {
        imageTypeSaver.saveNewVersion(newType("SEAT"));
        imageTypeSaver.saveNewVersion(newType("TOILET"));
        Image image = imageSaver.saveNewVersion(newImage("SEAT", "SHARED", SVG));

        Image otherType = newImage("TOILET", "SHARED", SVG);
        otherType.setNetexId(image.getNetexId());
        assertThatThrownBy(() -> imageSaver.saveNewVersion(otherType)).isInstanceOf(ValidationException.class);

        Image otherOwner = newImage("SEAT", "AKT", SVG);
        otherOwner.setNetexId(image.getNetexId());
        assertThatThrownBy(() -> imageSaver.saveNewVersion(otherOwner)).isInstanceOf(ValidationException.class);

        Image same = newImage("SEAT", "SHARED", OTHER_SVG);
        same.setNetexId(image.getNetexId());
        Image saved = imageSaver.saveNewVersion(same);
        assertThat(saved.getNetexId()).isEqualTo(image.getNetexId());
        assertThat(saved.getVersion()).isEqualTo(2);
        assertThat(imageRepository.findCurrent("SEAT", "SHARED").orElseThrow().getSvg()).isEqualTo(OTHER_SVG);
        assertThat(imageRepository.findFirstByNetexIdOrderByVersionDesc(image.getNetexId()).getImageTypeRef()).isEqualTo("SEAT");
    }

    @Test
    @DisplayName("A duplicate code is a validation error also when the new image type has an id that does not exist")
    void duplicateCodeWithUnknownIdIsRejected() {
        imageTypeSaver.saveNewVersion(newType("SEAT"));
        ImageType duplicate = newType("SEAT");
        duplicate.setNetexId("NOG:ImageType:99999");

        assertThatThrownBy(() -> imageTypeSaver.saveNewVersion(duplicate))
                .isInstanceOf(ValidationException.class).hasMessageContaining("already exists");
    }

    @Test
    @DisplayName("An image of an image type that is to end at a later date is rejected, with the date in the message")
    void imageTypeScheduledToEndIsRejected() {
        ImageType type = imageTypeSaver.saveNewVersion(newType("SEAT"));
        Instant end = Instant.now().plus(10, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        imageTypeDeactivator.deactivateImageType(type.getNetexId(), 1L, end);
        assertThat(imageTypeRepository.findCurrentByCode("SEAT")).isPresent();

        assertThatThrownBy(() -> imageSaver.saveNewVersion(newImage("SEAT", Image.SHARED, SVG)))
                .isInstanceOf(ValidationException.class).hasMessageContaining("SEAT").hasMessageContaining(end.toString());
        assertThat(imageRepository.findCurrent("SEAT", Image.SHARED)).isEmpty();
    }

    @Test
    @DisplayName("An image type with a current image cannot be set to end at a later date either")
    void imageTypeInUseCannotBeScheduledToEnd() {
        ImageType type = imageTypeSaver.saveNewVersion(newType("SEAT"));
        imageSaver.saveNewVersion(newImage("SEAT", Image.SHARED, SVG));

        assertThatThrownBy(() -> imageTypeDeactivator.deactivateImageType(type.getNetexId(), 1L, Instant.now().plus(10, ChronoUnit.DAYS)))
                .isInstanceOf(ValidationException.class).hasMessageContaining("in use");
        assertThat(imageTypeRepository.findCurrentByCode("SEAT").orElseThrow().getValidBetween().getToDate()).isNull();
    }

    @Test
    @DisplayName("A deactivated image type cannot be saved again by its id when another one has taken over the code")
    void deactivatedImageTypeCannotTakeBackItsCode() {
        ImageType first = imageTypeSaver.saveNewVersion(newType("SEAT"));
        imageTypeDeactivator.deactivateImageType(first.getNetexId(), 1L, Instant.now());
        ImageType second = imageTypeSaver.saveNewVersion(newType("SEAT"));
        assertThat(second.getNetexId()).isNotEqualTo(first.getNetexId());

        ImageType again = newType("SEAT");
        again.setNetexId(first.getNetexId());
        assertThatThrownBy(() -> imageTypeSaver.saveNewVersion(again))
                .isInstanceOf(ValidationException.class).hasMessageContaining("already exists");
        assertThat(imageTypeRepository.findCurrentByCode("SEAT").orElseThrow().getNetexId()).isEqualTo(second.getNetexId());
    }
}
