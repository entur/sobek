package org.rutebanken.sobek.versioning.save;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.rutebanken.sobek.auth.AuthorizationService;
import org.rutebanken.sobek.auth.UsernameFetcher;
import org.rutebanken.sobek.diff.SobekObjectDiffer;
import org.rutebanken.sobek.model.image.Image;
import org.rutebanken.sobek.netex.id.ValidPrefixList;
import org.rutebanken.sobek.organisation.OrganisationRegistry;
import org.rutebanken.sobek.repository.ImageRepository;
import org.rutebanken.sobek.repository.listener.NetexIdAssigner;
import org.rutebanken.sobek.versioning.ValidityUpdater;
import org.rutebanken.sobek.versioning.VersionIncrementor;
import org.rutebanken.sobek.versioning.validate.VersionValidator;

class SharedOwnerRegistryTest {

    private OrganisationRegistry organisationRegistry;
    private ImageRepository imageRepository;
    private DefaultMergingVersionedSaverService saver;

    @BeforeEach
    void setUp() {
        organisationRegistry = mock(OrganisationRegistry.class);
        imageRepository = mock(ImageRepository.class);
        saver = new DefaultMergingVersionedSaverService(
                mock(UsernameFetcher.class), mock(ValidityUpdater.class), mock(SobekObjectDiffer.class),
                mock(VersionIncrementor.class), mock(NetexIdAssigner.class), mock(AuthorizationService.class),
                mock(VersionValidator.class), organisationRegistry, mock(ValidPrefixList.class));
    }

    @Test
    @DisplayName("The shared owner is not in the organisation registry, so it is not checked there")
    void sharedOwnerIsNotCheckedInRegistry() {
        saver.saveNewVersion(image(Image.SHARED), imageRepository);

        verify(organisationRegistry, never()).validateOrganisationRef(any());
    }

    @Test
    @DisplayName("The owner of an organisation's image is checked in the registry")
    void organisationOwnerIsCheckedInRegistry() {
        saver.saveNewVersion(image("AKT"), imageRepository);

        verify(organisationRegistry).validateOrganisationRef("AKT");
    }

    private static Image image(String owner) {
        Image image = new Image();
        image.setDataOwnerRef(owner);
        image.setImageTypeRef("BIKE");
        image.setSvg("<svg xmlns=\"http://www.w3.org/2000/svg\"/>");
        return image;
    }
}
