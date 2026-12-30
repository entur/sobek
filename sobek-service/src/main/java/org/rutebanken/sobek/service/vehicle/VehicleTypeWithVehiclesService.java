package org.rutebanken.sobek.service.vehicle;

import jakarta.validation.ValidationException;
import org.rutebanken.sobek.auth.AuthorizationService;
import org.rutebanken.sobek.graphql.converter.DeckPlanNeTExIdConverter;
import org.rutebanken.sobek.graphql.converter.VehicleNeTExIdConverter;
import org.rutebanken.sobek.graphql.converter.VehicleTypeNeTExIdConverter;
import org.rutebanken.sobek.model.EntityStructure;
import org.rutebanken.sobek.model.ValidBetween;
import org.rutebanken.sobek.model.vehicle.DeckPlan;
import org.rutebanken.sobek.model.vehicle.Vehicle;
import org.rutebanken.sobek.model.vehicle.VehicleType;
import org.rutebanken.sobek.repository.DeckPlanRepository;
import org.rutebanken.sobek.repository.VehicleRepository;
import org.rutebanken.sobek.repository.VehicleTypeRepository;
import org.rutebanken.sobek.versioning.VersionCreator;
import org.rutebanken.sobek.versioning.save.VehicleTypeVersionedSaverService;
import org.rutebanken.sobek.versioning.save.VehicleVersionedSaverService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Saves a vehicle type and vehicles connected to it in one operation: if anything is refused, nothing is saved.
 * <p>
 * The vehicle type is saved as by createOrUpdateVehicleType and the vehicles as by createOrUpdateVehicle, but the vehicles
 * are connected to the vehicle type that is saved here. Vehicles that are on the vehicle type already, and not given, stay on it
 * (the saver of vehicle types moves them to the new version). Vehicles in removeVehicles are detached: they get a new version
 * without a transport type.
 */
@Service
@Transactional
public class VehicleTypeWithVehiclesService {

    /** The ids of what was saved. The vehicles are in the order of the input. */
    public record Result(String vehicleTypeNetexId, List<String> vehicleNetexIds) {}

    private final VehicleTypeVersionedSaverService vehicleTypeVersionedSaverService;
    private final VehicleVersionedSaverService vehicleVersionedSaverService;
    private final VehicleTypeNeTExIdConverter vehicleTypeIdConverter;
    private final VehicleNeTExIdConverter vehicleIdConverter;
    private final DeckPlanNeTExIdConverter deckPlanIdConverter;
    private final VehicleTypeRepository vehicleTypeRepository;
    private final VehicleRepository vehicleRepository;
    private final DeckPlanRepository deckPlanRepository;
    private final AuthorizationService authorizationService;
    private final VersionCreator versionCreator;

    public VehicleTypeWithVehiclesService(VehicleTypeVersionedSaverService vehicleTypeVersionedSaverService,
                                          VehicleVersionedSaverService vehicleVersionedSaverService,
                                          VehicleTypeNeTExIdConverter vehicleTypeIdConverter,
                                          VehicleNeTExIdConverter vehicleIdConverter,
                                          DeckPlanNeTExIdConverter deckPlanIdConverter,
                                          VehicleTypeRepository vehicleTypeRepository,
                                          VehicleRepository vehicleRepository,
                                          DeckPlanRepository deckPlanRepository,
                                          AuthorizationService authorizationService,
                                          VersionCreator versionCreator) {
        this.vehicleTypeVersionedSaverService = vehicleTypeVersionedSaverService;
        this.vehicleVersionedSaverService = vehicleVersionedSaverService;
        this.vehicleTypeIdConverter = vehicleTypeIdConverter;
        this.vehicleIdConverter = vehicleIdConverter;
        this.deckPlanIdConverter = deckPlanIdConverter;
        this.vehicleTypeRepository = vehicleTypeRepository;
        this.vehicleRepository = vehicleRepository;
        this.deckPlanRepository = deckPlanRepository;
        this.authorizationService = authorizationService;
        this.versionCreator = versionCreator;
    }

    public Result save(VehicleType type, List<Vehicle> vehicles, List<String> removeVehicles) throws ValidationException {
        List<Vehicle> vehicleInputs = vehicles == null ? List.of() : vehicles;

        List<EntityStructure> toEdit = new ArrayList<>();
        toEdit.add(type);
        toEdit.addAll(vehicleInputs);
        authorizationService.verifyCanEditEntities(toEdit);
        for (Vehicle vehicle : vehicleInputs) {
            if (!Objects.equals(vehicle.getDataOwnerRef(), type.getDataOwnerRef())) {
                throw new ValidationException("Vehicle " + (vehicle.getNetexId() == null ? "" : vehicle.getNetexId() + " ")
                        + "has data owner " + vehicle.getDataOwnerRef() + ", but the vehicle type has data owner " + type.getDataOwnerRef()
                        + ". The vehicles must have the data owner of the vehicle type.");
            }
        }

        List<Vehicle> toDetach = vehiclesToDetach(removeVehicles, vehicleInputs, type);

        VehicleType savedType = vehicleTypeVersionedSaverService.saveNewVersion(prepareVehicleType(type));

        List<String> vehicleIds = new ArrayList<>();
        for (Vehicle vehicle : vehicleInputs) {
            vehicle = vehicleIdConverter.convertIncomingId(vehicle);
            if (vehicle.getTransportType() != null
                    && !savedType.getNetexId().equals(vehicleTypeIdConverter.convertIncomingId(vehicle.getTransportType()).getNetexId())) {
                throw new ValidationException("Vehicle " + vehicle.getNetexId() + " names the transport type " + vehicle.getTransportType().getNetexId()
                        + ". The vehicles of this operation are connected to the saved vehicle type, so they must not name another.");
            }
            vehicle.setTransportType(savedType);
            vehicleIds.add(vehicleVersionedSaverService.saveNewVersion(vehicle).getNetexId());
        }
        for (Vehicle previous : toDetach) {
            Instant now = Instant.now();
            Vehicle detached = versionCreator.createCopy(previous, Vehicle.class);
            detached.setTransportType(null);
            // The copy shares the validity of the previous version, which is ended when the new one is saved
            detached.setValidBetween(new ValidBetween(now, null));
            vehicleVersionedSaverService.saveNewVersion(previous, detached, now);
        }
        return new Result(savedType.getNetexId(), vehicleIds);
    }

    /**
     * Checks the lists of saveVehicleTypeWithVehicles before anything is saved, and returns the latest versions of the vehicles
     * that are to be detached. Vehicles are compared by id, not by version, as the vehicle type gets a new version in the same call.
     */
    private List<Vehicle> vehiclesToDetach(List<String> removeVehicles, List<Vehicle> vehicles, VehicleType type) {
        Set<String> savedIds = new HashSet<>();
        for (Vehicle vehicle : vehicles) {
            // Compared as converted ids: an imported id and the id of Sobek are the same vehicle
            String netexId = vehicle.getNetexId() == null ? null : vehicleIdConverter.convertIncomingId(vehicle).getNetexId();
            if (netexId != null && !savedIds.add(netexId)) {
                throw new ValidationException("Vehicle " + vehicle.getNetexId() + " is given more than once in vehicles.");
            }
        }
        if (removeVehicles == null || removeVehicles.isEmpty()) {
            return List.of();
        }
        if (type.getNetexId() == null) {
            throw new ValidationException("removeVehicles can only be used when a vehicle type that exists is updated: a new vehicle type has no vehicles.");
        }
        String typeNetexId = vehicleTypeIdConverter.convertIncomingId(type).getNetexId();
        List<Vehicle> result = new ArrayList<>();
        Set<String> removedIds = new HashSet<>();
        for (String id : removeVehicles) {
            Vehicle reference = new Vehicle();
            reference.setNetexId(id);
            String netexId = vehicleIdConverter.convertIncomingId(reference).getNetexId();
            if (savedIds.contains(netexId)) {
                throw new ValidationException("Vehicle " + id + " is both saved in vehicles and detached in removeVehicles.");
            }
            if (!removedIds.add(netexId)) {
                continue;
            }
            Vehicle previous = vehicleRepository.findFirstByNetexIdOrderByVersionDesc(netexId);
            if (previous == null) {
                throw new ValidationException("Vehicle to detach is not found in the database: " + id);
            }
            if (previous.getValidBetween() != null && previous.getValidBetween().getToDate() != null
                    && !previous.getValidBetween().getToDate().isAfter(Instant.now())) {
                throw new ValidationException("Vehicle " + id + " has been deactivated, so it is not on vehicle type " + typeNetexId + " any more.");
            }
            if (previous.getTransportType() == null || !typeNetexId.equals(previous.getTransportType().getNetexId())) {
                throw new ValidationException("Vehicle " + id + " is not on vehicle type " + typeNetexId + ", so it cannot be detached from it.");
            }
            authorizationService.verifyCanEditEntities(List.of(previous));
            result.add(previous);
        }
        return result;
    }

    /**
     * Prepares a vehicle type that is saved: converts its id, looks up its deck plan and keeps the range of the previous version.
     * Used by createOrUpdateVehicleType as well.
     */
    public VehicleType prepareVehicleType(VehicleType input) {
        input = vehicleTypeIdConverter.convertIncomingId(input);
        if (input.getDeckPlan() != null) {
            DeckPlan dp = deckPlanIdConverter.convertIncomingId(input.getDeckPlan());
            dp = deckPlanRepository.findFirstByNetexIdOrderByVersionDesc(dp.getNetexId());
            if (dp == null) {
                throw new ValidationException("Vehicle type refers to a deck plan that is not found in the database: " + input.getDeckPlan().getNetexId());
            }
            input.setDeckPlan(dp);
        }
        // The range is not in GraphQL (it is set by a NeTEx import), so a new version keeps the one of the previous version
        if (input.getNetexId() != null) {
            VehicleType previous = vehicleTypeRepository.findFirstByNetexIdOrderByVersionDesc(input.getNetexId());
            if (previous != null && input.getRange() == null && input.getClass() == org.hibernate.Hibernate.getClass(previous)) {
                input.setRange(previous.getRange());
            }
        }
        return input;
    }
}
