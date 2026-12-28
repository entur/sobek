package org.rutebanken.sobek.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.rutebanken.sobek.model.EmbeddableMultilingualString;
import org.rutebanken.sobek.model.ValidBetween;
import org.rutebanken.sobek.model.image.Image;
import org.rutebanken.sobek.model.image.ImageType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
public class ImageRepositoryTest {

    @Autowired
    private ImageTypeRepository imageTypeRepository;

    @Autowired
    private ImageRepository imageRepository;

    @BeforeEach
    public void clean() {
        imageRepository.deleteAll();
        imageTypeRepository.deleteAll();
    }

    private ImageType imageType(String netexId, String code) {
        ImageType type = new ImageType();
        type.setNetexId(netexId);
        type.setVersion(1);
        type.setValidBetween(new ValidBetween(Instant.now().minusSeconds(60)));
        type.setCode(code);
        type.setName(new EmbeddableMultilingualString("Name " + code));
        type.setDescription(new EmbeddableMultilingualString("Description " + code));
        return type;
    }

    private Image image(String netexId, String imageTypeRef, String dataOwnerRef) {
        Image image = new Image();
        image.setNetexId(netexId);
        image.setVersion(1);
        image.setValidBetween(new ValidBetween(Instant.now().minusSeconds(60)));
        image.setImageTypeRef(imageTypeRef);
        image.setDataOwnerRef(dataOwnerRef);
        image.setSvg("<svg xmlns=\"http://www.w3.org/2000/svg\"/>");
        return image;
    }

    @Test
    public void imageTypeIsSavedAndFoundByCode() {
        imageTypeRepository.save(imageType("TST:ImageType:1", "SEAT"));

        ImageType found = imageTypeRepository.findCurrentByCode("SEAT").orElseThrow();

        assertThat(found.getNetexId()).isEqualTo("TST:ImageType:1");
        assertThat(found.getDescription().getValue()).isEqualTo("Description SEAT");
        assertThat(imageTypeRepository.findCurrentByCode("OTHER")).isEmpty();
        assertThat(imageTypeRepository.findCurrentFiltered(null, null, "name seat", PageRequest.of(0, 10)).getTotalElements()).isEqualTo(1);
        assertThat(imageTypeRepository.findCurrentFiltered(List.of("nope"), null, null, PageRequest.of(0, 10)).getTotalElements()).isZero();
    }

    @Test
    public void sharedAndOrganisationImagesAreDifferentRows() {
        imageRepository.save(image("TST:Image:1", "A", Image.SHARED));
        imageRepository.save(image("TST:Image:2", "A", "AKT"));

        Image shared = imageRepository.findCurrent("A", "SHARED").orElseThrow();
        Image own = imageRepository.findCurrent("A", "AKT").orElseThrow();

        assertThat(shared.getNetexId()).isEqualTo("TST:Image:1");
        assertThat(own.getNetexId()).isEqualTo("TST:Image:2");
        assertThat(shared.hasRegisteredDataOwner()).isFalse();
        assertThat(own.hasRegisteredDataOwner()).isTrue();
        assertThat(imageRepository.findCurrent("A", "XXX")).isEmpty();
        assertThat(imageRepository.findCurrentFiltered("AKT", null, null, PageRequest.of(0, 10)).getContent())
                .extracting(Image::getNetexId).containsExactly("TST:Image:2");
        assertThat(imageRepository.findCurrentFiltered(null, null, "A", PageRequest.of(0, 10)).getTotalElements()).isEqualTo(2);
    }

    @Test
    public void existsCurrentWithImageType() {
        imageRepository.save(image("TST:Image:1", "A", Image.SHARED));

        assertThat(imageRepository.existsCurrentWithImageType("A")).isTrue();
        assertThat(imageRepository.existsCurrentWithImageType("B")).isFalse();
    }

    @Test
    public void twoCurrentImagesWithSameTypeAndOwnerAreRejected() {
        imageRepository.save(image("TST:Image:1", "A", "AKT"));

        assertThatThrownBy(() -> imageRepository.saveAndFlush(image("TST:Image:2", "A", "AKT")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    public void twoImageTypesWithSameCodeAreRejected() {
        imageTypeRepository.save(imageType("TST:ImageType:1", "SEAT"));

        assertThatThrownBy(() -> imageTypeRepository.saveAndFlush(imageType("TST:ImageType:2", "SEAT")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    public void highestVersionIsFoundWhenSeveralRowsAreCurrent() {
        // A deactivation that has not taken effect yet is still current, next to a newer chain without an end
        Image ending = image("TST:Image:1", "A", "AKT");
        ending.setValidBetween(new ValidBetween(Instant.now().minusSeconds(60), Instant.now().plusSeconds(3600)));
        imageRepository.save(ending);
        Image newer = image("TST:Image:2", "A", "AKT");
        newer.setVersion(2);
        imageRepository.save(newer);

        assertThat(imageRepository.findCurrent("A", "AKT").orElseThrow().getNetexId()).isEqualTo("TST:Image:2");

        ImageType endingType = imageType("TST:ImageType:1", "SEAT");
        endingType.setValidBetween(new ValidBetween(Instant.now().minusSeconds(60), Instant.now().plusSeconds(3600)));
        imageTypeRepository.save(endingType);
        ImageType newerType = imageType("TST:ImageType:2", "SEAT");
        newerType.setVersion(2);
        imageTypeRepository.save(newerType);

        assertThat(imageTypeRepository.findCurrentByCode("SEAT").orElseThrow().getNetexId()).isEqualTo("TST:ImageType:2");
    }
}
