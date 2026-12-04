package org.rutebanken.sobek.versioning.save;

import jakarta.validation.ValidationException;
import org.rutebanken.sobek.error.VehicleTypeKindViolationException;
import org.rutebanken.sobek.model.CustomKeyValueTypes;
import org.rutebanken.sobek.model.vehicle.Fleet;
import org.rutebanken.sobek.model.vehicle.Vehicle;
import org.rutebanken.sobek.model.vehicle.VehicleType;
import org.rutebanken.sobek.model.vehicle.VehicleTypeKindEnumeration;
import org.rutebanken.sobek.organisation.OrganisationRegistry;
import org.rutebanken.sobek.repository.FleetRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Objects;

@Component
public class FleetVersionedSaverService {

    private final FleetRepository fleetRepository;
    private final DefaultMergingVersionedSaverService defaultVersionedSaverService;
    private final OrganisationRegistry organisationRegistry;

    public FleetVersionedSaverService(FleetRepository fleetRepository, DefaultMergingVersionedSaverService defaultVersionedSaverService,
                                      OrganisationRegistry organisationRegistry) {
        this.fleetRepository = fleetRepository;
        this.defaultVersionedSaverService = defaultVersionedSaverService;
        this.organisationRegistry = organisationRegistry;
    }

    /**
     * The kind of the fleet is required when the fleet is created.
     */
    public Fleet saveNewVersion(Fleet newVersion) {
        return saveNewVersion(newVersion, null);
    }

    /**
     * @param kindWhenCreating the kind a new fleet gets when it does not say, or null if it must say (a delivery from
     *                         before fleets had a kind has none, and those fleets are physical)
     */
    public Fleet saveNewVersion(Fleet newVersion, VehicleTypeKindEnumeration kindWhenCreating) {
        Fleet existingVersion = newVersion.getNetexId() == null ? null
                : fleetRepository.findFirstByNetexIdOrderByVersionDesc(newVersion.getNetexId());
        if (existingVersion == null && newVersion.getFleetKind() == null) {
            newVersion.setFleetKind(kindWhenCreating);
        }
        resolveFleetKind(existingVersion, newVersion);
        verifyMembersAndTransportTypes(newVersion);
        return defaultVersionedSaverService.saveNewVersion(newVersion, fleetRepository);
    }

    public Fleet saveNewVersion(Fleet existingVersion, Fleet newVersion, Instant defaultValidFrom) {
        resolveFleetKind(existingVersion, newVersion);
        verifyMembersAndTransportTypes(newVersion);
        return defaultVersionedSaverService.saveNewVersion(existingVersion, newVersion, defaultValidFrom, fleetRepository);
    }

    /**
     * The kind (physical/contractual) is fixed when the fleet is created.
     * Creating a new fleet: the kind is required.
     * Updating: not specified inherits from the existing version; specified and different is rejected.
     */
    private void resolveFleetKind(Fleet existingVersion, Fleet newVersion) {
        VehicleTypeKindEnumeration requested = newVersion.getFleetKind();
        if (existingVersion == null) {
            if (requested == null) {
                throw new VehicleTypeKindViolationException("fleetKind is required when creating a fleet: PHYSICAL or CONTRACTUAL");
            }
            return;
        }
        VehicleTypeKindEnumeration existing = existingVersion.getFleetKind();
        if (requested == null) {
            newVersion.setFleetKind(existing);
        } else if (existing != null && requested != existing) {
            throw new VehicleTypeKindViolationException("Fleet " + existingVersion.getNetexId()
                    + " is " + existing + " and cannot be changed to " + requested);
        }
    }

    /**
     * A fleet is made of its owner's vehicles and vehicle types: they must exist and belong to the same data owner as
     * the fleet. A physical fleet has physical vehicle types and may have vehicles. A contractual fleet has contractual
     * vehicle types only and no vehicles: a Vehicle is a real-world object, and the export of a kind would have a
     * reference to something that is not in it.
     */
    private void verifyMembersAndTransportTypes(Fleet fleet) {
        String fleetId = fleet.getNetexId() == null ? "(new)" : fleet.getNetexId();
        VehicleTypeKindEnumeration kind = fleet.getFleetKind();

        // The organisation of the fleet can be of any type, but it must be in the organisation registry. If it is not,
        // the registry says so with a ValidationException
        if (fleet.getTransportOrganisationRef() != null) {
            organisationRegistry.validateOrganisationRef(fleet.getTransportOrganisationRef());
        }

        // The kind and the contract number are key values in NeTEx, and the export writes them from fleetKind and
        // contractNumber. A key value of that name in the fleet would be written next to them, and the import could
        // read the wrong one back.
        rejectReservedKeyValue(fleet, fleetId, CustomKeyValueTypes.FLEET_KIND_KEY, "fleetKind");
        rejectReservedKeyValue(fleet, fleetId, CustomKeyValueTypes.CONTRACT_NUMBER_KEY, "contractNumber");

        if (kind == VehicleTypeKindEnumeration.CONTRACTUAL && !fleet.getMembers().isEmpty()) {
            throw new VehicleTypeKindViolationException("Fleet " + fleetId + " is contractual and cannot have vehicles as members. Only a physical fleet can.");
        }

        for (Vehicle member : fleet.getMembers()) {
            if (member == null || member.getId() == null) {
                throw new ValidationException("Fleet " + fleetId + " has a member that is not an existing vehicle.");
            }
            if (!Objects.equals(member.getDataOwnerRef(), fleet.getDataOwnerRef())) {
                throw new ValidationException("Fleet " + fleetId + " is owned by " + fleet.getDataOwnerRef() + " but has the member "
                        + member.getNetexId() + ", which is owned by " + member.getDataOwnerRef() + ". A fleet can only have members of its own data owner.");
            }
            if (isDeactivated(member)) {
                throw new ValidationException("Fleet " + fleetId + " has the member " + member.getNetexId() + ", which is deactivated.");
            }
        }

        for (VehicleType transportType : fleet.getTransportTypes()) {
            if (transportType == null || transportType.getId() == null) {
                throw new ValidationException("Fleet " + fleetId + " has a transport type that is not an existing vehicle type.");
            }
            if (!Objects.equals(transportType.getDataOwnerRef(), fleet.getDataOwnerRef())) {
                throw new ValidationException("Fleet " + fleetId + " is owned by " + fleet.getDataOwnerRef() + " but has the transport type "
                        + transportType.getNetexId() + ", which is owned by " + transportType.getDataOwnerRef() + ". A fleet can only have transport types of its own data owner.");
            }
            if (transportType.getVehicleTypeKind() != kind) {
                throw new VehicleTypeKindViolationException("Fleet " + fleetId + " is " + kind + " but has the " + transportType.getVehicleTypeKind()
                        + " vehicle type " + transportType.getNetexId() + " as a transport type. A " + kind + " fleet can only have "
                        + kind + " vehicle types.");
            }
            if (isDeactivated(transportType)) {
                throw new ValidationException("Fleet " + fleetId + " has the transport type " + transportType.getNetexId() + ", which is deactivated.");
            }
        }
    }

    private static void rejectReservedKeyValue(Fleet fleet, String fleetId, String key, String property) {
        if (fleet.getKeyValues().stream().anyMatch(keyValue -> key.equals(keyValue.getKey()))) {
            throw new ValidationException("Fleet " + fleetId + " has the key value " + key
                    + ", which is reserved. Use " + property + ".");
        }
    }

    private static boolean isDeactivated(org.rutebanken.sobek.model.EntityInVersionStructure entity) {
        return entity.getValidBetween() != null
                && entity.getValidBetween().getToDate() != null
                && !entity.getValidBetween().getToDate().isAfter(Instant.now());
    }
}
