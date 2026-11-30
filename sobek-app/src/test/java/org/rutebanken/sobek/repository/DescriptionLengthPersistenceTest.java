package org.rutebanken.sobek.repository;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.rutebanken.sobek.model.EmbeddableMultilingualString;
import org.rutebanken.sobek.model.vehicle.VehicleType;
import org.rutebanken.sobek.model.vehicle.VehicleTypeKindEnumeration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies the V23 migration: a description has no length limit.
 */
@SpringBootTest
public class DescriptionLengthPersistenceTest {

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private VehicleTypeRepository vehicleTypeRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    public void everyDescriptionColumnIsText() {
        @SuppressWarnings("unchecked")
        List<Object[]> notText = transactionTemplate.execute(status -> entityManager.createNativeQuery(
                "SELECT table_name, data_type FROM information_schema.columns "
                        + "WHERE table_schema = 'public' AND column_name = 'description_value' AND data_type <> 'text' "
                        + "ORDER BY table_name").getResultList());

        assertThat(notText).as("tables where description_value is not text").isEmpty();
    }

    @Test
    public void descriptionLongerThanTheOldLimitsIsSaved() {
        String description = "d".repeat(10_000);

        transactionTemplate.executeWithoutResult(status -> {
            VehicleType type = new VehicleType();
            type.setNetexId("TST:VehicleType:long-description-1");
            type.setVersion(1);
            type.setVehicleTypeKind(VehicleTypeKindEnumeration.PHYSICAL);
            type.setDescription(new EmbeddableMultilingualString(description));
            entityManager.persist(type);
        });

        VehicleType saved = vehicleTypeRepository.findFirstByNetexIdOrderByVersionDesc("TST:VehicleType:long-description-1");

        assertThat(saved.getDescription().getValue()).hasSize(10_000);
    }
}
