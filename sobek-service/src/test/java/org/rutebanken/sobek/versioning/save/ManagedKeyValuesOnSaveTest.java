package org.rutebanken.sobek.versioning.save;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.rutebanken.sobek.auth.AuthorizationService;
import org.rutebanken.sobek.auth.UsernameFetcher;
import org.rutebanken.sobek.diff.SobekObjectDiffer;
import org.rutebanken.sobek.model.KeyValue;
import org.rutebanken.sobek.model.vehicle.VehicleType;
import org.rutebanken.sobek.netex.id.ValidPrefixList;
import org.rutebanken.sobek.organisation.OrganisationRegistry;
import org.rutebanken.sobek.repository.VehicleTypeRepository;
import org.rutebanken.sobek.repository.listener.NetexIdAssigner;
import org.rutebanken.sobek.versioning.ValidityUpdater;
import org.rutebanken.sobek.versioning.VersionIncrementor;
import org.rutebanken.sobek.versioning.validate.VersionValidator;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Whatever a vehicle type keeps in fields of its own (the custom properties) is not saved as key values as well,
 * however the new version came about: the one place that saves every new version removes them.
 */
@ExtendWith(MockitoExtension.class)
class ManagedKeyValuesOnSaveTest {

    @Mock private UsernameFetcher usernameFetcher;
    @Mock private ValidityUpdater validityUpdater;
    @Mock private SobekObjectDiffer sobekObjectDiffer;
    @Mock private VersionIncrementor versionIncrementor;
    @Mock private NetexIdAssigner netexIdAssigner;
    @Mock private AuthorizationService authorizationService;
    @Mock private VersionValidator versionValidator;
    @Mock private OrganisationRegistry organisationRegistry;
    @Mock private VehicleTypeRepository repository;

    private DefaultMergingVersionedSaverService saver;

    @BeforeEach
    void setUp() {
        saver = new DefaultMergingVersionedSaverService(usernameFetcher, validityUpdater, sobekObjectDiffer, versionIncrementor,
                netexIdAssigner, authorizationService, versionValidator, organisationRegistry, new ValidPrefixList("NMR", List.of("RUT")));
        when(repository.save(any(VehicleType.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static VehicleType vehicleType(String... keyValues) {
        var vt = new VehicleType();
        vt.setNetexId("NMR:VehicleType:1");
        for (int i = 0; i < keyValues.length; i += 2) {
            vt.addKeyValue(keyValues[i], keyValues[i + 1]);
        }
        return vt;
    }

    private VehicleType saved() {
        ArgumentCaptor<VehicleType> captor = ArgumentCaptor.forClass(VehicleType.class);
        verify(repository, atLeastOnce()).save(captor.capture());
        // The last save is the new version (a previous version is saved too, when it is terminated)
        return captor.getAllValues().getLast();
    }

    @Test
    void customPropertyKeyValuesAreNotSavedOnAFirstVersion() {
        var incoming = vehicleType("Draft", "9", "ShipClass", "Class A", "colour", "red");
        incoming.setNetexId(null);

        saver.saveNewVersion(null, incoming, Instant.now(), repository);

        assertEquals(List.of("colour"), saved().getKeyValues().stream().map(KeyValue::getKey).toList());
    }

    @Test
    void customPropertyKeyValuesOfThePreviousVersionAreNotCarriedToTheNewOne() {
        var existing = vehicleType("Draft", "9", "BusClass", "A", "colour", "red");
        existing.setVersion(1L);
        when(validityUpdater.updateValidBetween(any(), any(), any())).thenReturn(Instant.now());

        saver.saveNewVersion(existing, vehicleType(), Instant.now(), repository);

        assertEquals(List.of("colour"), saved().getKeyValues().stream().map(KeyValue::getKey).toList());
    }
}
