package org.rutebanken.sobek.versioning.save;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.validation.ValidationException;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.rutebanken.sobek.model.ValidBetween;
import org.rutebanken.sobek.model.vehicle.Fleet;
import org.rutebanken.sobek.model.vehicle.Vehicle;
import org.rutebanken.sobek.model.vehicle.VehicleType;
import org.rutebanken.sobek.model.vehicle.VehicleTypeKindEnumeration;
import org.rutebanken.sobek.error.CodedError;
import org.rutebanken.sobek.error.ErrorCodeEnumeration;
import org.rutebanken.sobek.error.OrganisationRefViolationException;
import org.rutebanken.sobek.error.VehicleTypeKindViolationException;
import org.rutebanken.sobek.organisation.OrganisationRegistry;
import org.rutebanken.sobek.repository.FleetRepository;

@ExtendWith(MockitoExtension.class)
class FleetVersionedSaverServiceTest {

    @Mock private FleetRepository fleetRepository;
    @Mock private DefaultMergingVersionedSaverService defaultVersionedSaverService;
    @Mock private OrganisationRegistry organisationRegistry;
    @InjectMocks private FleetVersionedSaverService saver;

    @Test
    @DisplayName("The organisation of a fleet is checked in the organisation registry, whatever its type is")
    void organisationIsValidatedInTheRegistry() {
        Fleet fleet = fleet("AKT");
        fleet.setTransportOrganisationRef("NOG:GeneralOrganisation:1");
        when(defaultVersionedSaverService.saveNewVersion(any(Fleet.class), any())).thenReturn(fleet);

        saver.saveNewVersion(fleet);

        verify(organisationRegistry).validateOrganisationRef("NOG:GeneralOrganisation:1");
    }

    @Test
    @DisplayName("A fleet with an organisation that is not in the registry is rejected")
    void unknownOrganisationIsRejected() {
        Fleet fleet = fleet("AKT");
        fleet.setTransportOrganisationRef("NOG:Operator:unknown");
        OrganisationRefViolationException notInRegistry = new OrganisationRefViolationException(
                "Organisation with ref NOG:Operator:unknown not found in organisation registry",
                CodedError.fromErrorCode(ErrorCodeEnumeration.ORGANISATION_NOT_IN_ORGANISATION_REGISTRY));
        doThrow(notInRegistry).when(organisationRegistry).validateOrganisationRef("NOG:Operator:unknown");

        // The registry's own exception is a ValidationException: it is passed on as it is, and is a bad request to API users
        assertThatThrownBy(() -> saver.saveNewVersion(fleet)).isSameAs(notInRegistry).isInstanceOf(ValidationException.class);
        verify(defaultVersionedSaverService, never()).saveNewVersion(any(Fleet.class), any());
    }

    @Test
    @DisplayName("A fleet without an organisation is not checked against the registry")
    void noOrganisationIsNoCheck() {
        Fleet fleet = fleet("AKT");
        when(defaultVersionedSaverService.saveNewVersion(any(Fleet.class), any())).thenReturn(fleet);

        saver.saveNewVersion(fleet);

        verify(organisationRegistry, never()).validateOrganisationRef(any());
    }

    @Test
    @DisplayName("A fleet of its owner's vehicles and physical vehicle types is saved")
    void validFleetIsSaved() {
        Fleet fleet = fleet("AKT", vehicle("AKT", 1L), type("AKT", 2L, VehicleTypeKindEnumeration.PHYSICAL));
        when(defaultVersionedSaverService.saveNewVersion(any(Fleet.class), any())).thenReturn(fleet);

        assertThat(saver.saveNewVersion(fleet)).isSameAs(fleet);
    }

    @Test
    @DisplayName("A fleet cannot have a member of another data owner")
    void memberOfAnotherOwnerIsRejected() {
        Fleet fleet = fleet("AKT", vehicle("RUT", 1L));

        assertThatThrownBy(() -> saver.saveNewVersion(fleet))
                .isInstanceOf(ValidationException.class).hasMessageContaining("RUT").hasMessageContaining("own data owner");
        verify(defaultVersionedSaverService, never()).saveNewVersion(any(Fleet.class), any());
    }

    @Test
    @DisplayName("A fleet cannot have a transport type of another data owner")
    void transportTypeOfAnotherOwnerIsRejected() {
        Fleet fleet = fleet("AKT", type("RUT", 2L, VehicleTypeKindEnumeration.PHYSICAL));

        assertThatThrownBy(() -> saver.saveNewVersion(fleet)).isInstanceOf(ValidationException.class).hasMessageContaining("RUT");
    }

    @Test
    @DisplayName("A physical fleet cannot have a contractual vehicle type")
    void contractualTransportTypeInPhysicalFleetIsRejected() {
        Fleet fleet = fleet("AKT", type("AKT", 2L, VehicleTypeKindEnumeration.CONTRACTUAL));

        assertThatThrownBy(() -> saver.saveNewVersion(fleet)).isInstanceOf(VehicleTypeKindViolationException.class)
                .hasMessageContaining("PHYSICAL fleet can only have PHYSICAL");
    }

    @Test
    @DisplayName("A contractual fleet cannot have a physical vehicle type")
    void physicalTransportTypeInContractualFleetIsRejected() {
        Fleet fleet = fleet("AKT", type("AKT", 2L, VehicleTypeKindEnumeration.PHYSICAL));
        fleet.setFleetKind(VehicleTypeKindEnumeration.CONTRACTUAL);

        assertThatThrownBy(() -> saver.saveNewVersion(fleet)).isInstanceOf(VehicleTypeKindViolationException.class)
                .hasMessageContaining("CONTRACTUAL fleet can only have CONTRACTUAL");
    }

    @Test
    @DisplayName("A contractual fleet cannot have vehicles")
    void contractualFleetWithMemberIsRejected() {
        Fleet fleet = fleet("AKT", vehicle("AKT", 1L));
        fleet.setFleetKind(VehicleTypeKindEnumeration.CONTRACTUAL);

        assertThatThrownBy(() -> saver.saveNewVersion(fleet)).isInstanceOf(VehicleTypeKindViolationException.class)
                .hasMessageContaining("cannot have vehicles");
        verify(defaultVersionedSaverService, never()).saveNewVersion(any(Fleet.class), any());
    }

    @Test
    @DisplayName("A contractual fleet can have contractual vehicle types")
    void contractualFleetWithContractualTypesIsSaved() {
        Fleet fleet = fleet("AKT", type("AKT", 2L, VehicleTypeKindEnumeration.CONTRACTUAL));
        fleet.setFleetKind(VehicleTypeKindEnumeration.CONTRACTUAL);
        when(defaultVersionedSaverService.saveNewVersion(any(Fleet.class), any())).thenReturn(fleet);

        assertThat(saver.saveNewVersion(fleet)).isSameAs(fleet);
    }

    @Test
    @DisplayName("The kind is required when a fleet is created")
    void kindIsRequiredOnCreate() {
        Fleet fleet = fleet("AKT");
        fleet.setFleetKind(null);

        assertThatThrownBy(() -> saver.saveNewVersion(fleet)).isInstanceOf(VehicleTypeKindViolationException.class)
                .hasMessageContaining("fleetKind is required");
    }

    @Test
    @DisplayName("An import can give the kind a new fleet gets when it does not say")
    void kindWhenCreatingIsUsedForNewFleet() {
        Fleet fleet = fleet("AKT");
        fleet.setFleetKind(null);
        when(defaultVersionedSaverService.saveNewVersion(any(Fleet.class), any())).thenReturn(fleet);

        saver.saveNewVersion(fleet, VehicleTypeKindEnumeration.PHYSICAL);

        assertThat(fleet.getFleetKind()).isEqualTo(VehicleTypeKindEnumeration.PHYSICAL);
    }

    @Test
    @DisplayName("A new version that does not say its kind inherits the kind of the fleet")
    void kindIsInheritedOnUpdate() {
        Fleet existing = fleet("AKT");
        existing.setFleetKind(VehicleTypeKindEnumeration.CONTRACTUAL);
        when(fleetRepository.findFirstByNetexIdOrderByVersionDesc("AKT:Fleet:1")).thenReturn(existing);
        Fleet update = fleet("AKT");
        update.setFleetKind(null);
        when(defaultVersionedSaverService.saveNewVersion(any(Fleet.class), any())).thenReturn(update);

        saver.saveNewVersion(update, VehicleTypeKindEnumeration.PHYSICAL);

        assertThat(update.getFleetKind()).isEqualTo(VehicleTypeKindEnumeration.CONTRACTUAL);
    }

    @Test
    @DisplayName("The key value fleet-kind is reserved for the kind: the export would write two")
    void reservedKindKeyValueIsRejected() {
        Fleet fleet = fleet("AKT");
        fleet.addKeyValue("fleet-kind", "CONTRACTUAL");

        assertThatThrownBy(() -> saver.saveNewVersion(fleet)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("reserved");
        verify(defaultVersionedSaverService, never()).saveNewVersion(any(Fleet.class), any());
    }

    @Test
    @DisplayName("The key value contract-number is reserved for the contract number: the export would write two")
    void reservedContractNumberKeyValueIsRejected() {
        Fleet fleet = fleet("AKT");
        fleet.addKeyValue("contract-number", "C-1");

        assertThatThrownBy(() -> saver.saveNewVersion(fleet)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("reserved").hasMessageContaining("contractNumber");
        verify(defaultVersionedSaverService, never()).saveNewVersion(any(Fleet.class), any());
    }

    @Test
    @DisplayName("The kind of a fleet cannot be changed")
    void kindCannotBeChanged() {
        Fleet existing = fleet("AKT");
        existing.setFleetKind(VehicleTypeKindEnumeration.CONTRACTUAL);
        when(fleetRepository.findFirstByNetexIdOrderByVersionDesc("AKT:Fleet:1")).thenReturn(existing);
        Fleet update = fleet("AKT");
        update.setFleetKind(VehicleTypeKindEnumeration.PHYSICAL);

        assertThatThrownBy(() -> saver.saveNewVersion(update)).isInstanceOf(VehicleTypeKindViolationException.class)
                .hasMessageContaining("cannot be changed");
    }

    @Test
    @DisplayName("A fleet cannot have a member or a transport type that has not been saved")
    void unsavedReferencesAreRejected() {
        assertThatThrownBy(() -> saver.saveNewVersion(fleet("AKT", vehicle("AKT", null)))).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> saver.saveNewVersion(fleet("AKT", type("AKT", null, VehicleTypeKindEnumeration.PHYSICAL))))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    @DisplayName("A fleet cannot have a vehicle that has been deactivated")
    void deactivatedMemberIsRejected() {
        Vehicle deactivated = vehicle("AKT", 1L);
        deactivated.setValidBetween(new ValidBetween(Instant.now().minusSeconds(3600), Instant.now().minusSeconds(60)));

        assertThatThrownBy(() -> saver.saveNewVersion(fleet("AKT", deactivated)))
                .isInstanceOf(ValidationException.class).hasMessageContaining("deactivated");
    }

    private static Fleet fleet(String owner, Object... references) {
        Fleet fleet = new Fleet();
        fleet.setNetexId("AKT:Fleet:1");
        fleet.setDataOwnerRef(owner);
        fleet.setFleetKind(VehicleTypeKindEnumeration.PHYSICAL);
        for (Object reference : references) {
            if (reference instanceof Vehicle vehicle) {
                fleet.getMembers().add(vehicle);
            } else {
                fleet.getTransportTypes().add((VehicleType) reference);
            }
        }
        return fleet;
    }

    private static Vehicle vehicle(String owner, Long id) {
        Vehicle vehicle = new Vehicle();
        vehicle.setNetexId("AKT:Vehicle:" + id);
        vehicle.setDataOwnerRef(owner);
        vehicle.setId(id);
        return vehicle;
    }

    private static VehicleType type(String owner, Long id, VehicleTypeKindEnumeration kind) {
        VehicleType type = new VehicleType();
        type.setNetexId("AKT:VehicleType:" + id);
        type.setDataOwnerRef(owner);
        type.setVehicleTypeKind(kind);
        type.setId(id);
        return type;
    }
}
