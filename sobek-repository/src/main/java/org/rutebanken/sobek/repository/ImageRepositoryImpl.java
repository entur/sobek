package org.rutebanken.sobek.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import org.rutebanken.sobek.model.image.Image;
import org.rutebanken.sobek.repository.utils.QueryHelper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
public class ImageRepositoryImpl implements ImageRepositoryCustom {

    private final DataManagedObjectStructureRepositoryImpl dataManagedObjectStructureRepository;

    @PersistenceContext
    private EntityManager entityManager;

    public ImageRepositoryImpl(DataManagedObjectStructureRepositoryImpl dataManagedObjectStructureRepository) {
        this.dataManagedObjectStructureRepository = dataManagedObjectStructureRepository;
    }

    @Override
    public String findFirstByKeyValues(String key, Set<String> values) {
        return dataManagedObjectStructureRepository.findFirstByKeyValues("image", key, values);
    }

    @Override
    public Page<Image> findCurrentFiltered(String dataOwnerRef, List<String> netexIds, String imageTypeRef, Pageable pageable) {
        Instant now = Instant.now();

        StringBuilder filterSuffix = new StringBuilder();
        if (netexIds != null && !netexIds.isEmpty()) {
            filterSuffix.append(" AND i.netexId IN :netexIds");
        }
        if (imageTypeRef != null && !imageTypeRef.isEmpty()) {
            filterSuffix.append(" AND i.imageTypeRef = :imageTypeRef");
        }
        if (dataOwnerRef != null) {
            filterSuffix.append(" AND i.dataOwnerRef = :dataOwnerRef");
        }

        String fetchJpql = "SELECT i FROM Image i WHERE " + QueryHelper.objectValidCondition("i", "now")
                + filterSuffix + " ORDER BY i.id";

        if (pageable.isUnpaged()) {
            TypedQuery<Image> fetchQuery = entityManager.createQuery(fetchJpql, Image.class);
            fetchQuery.setParameter("now", now);
            setFilterParams(fetchQuery, dataOwnerRef, netexIds, imageTypeRef);
            return new PageImpl<>(withKeyValues(fetchQuery.getResultList()));
        }

        String countJpql = "SELECT COUNT(i) FROM Image i WHERE " + QueryHelper.objectValidCondition("i", "now") + filterSuffix;
        TypedQuery<Long> countQuery = entityManager.createQuery(countJpql, Long.class);
        countQuery.setParameter("now", now);
        setFilterParams(countQuery, dataOwnerRef, netexIds, imageTypeRef);
        long total = countQuery.getSingleResult();

        TypedQuery<Image> fetchQuery = entityManager.createQuery(fetchJpql, Image.class);
        fetchQuery.setParameter("now", now);
        setFilterParams(fetchQuery, dataOwnerRef, netexIds, imageTypeRef);
        fetchQuery.setFirstResult((int) pageable.getOffset());
        fetchQuery.setMaxResults(pageable.getPageSize());

        return new PageImpl<>(withKeyValues(fetchQuery.getResultList()), pageable, total);
    }

    @Override
    public Optional<Image> findCurrent(String imageTypeRef, String dataOwnerRef) {
        TypedQuery<Image> query = entityManager.createQuery(
                "SELECT i FROM Image i WHERE i.imageTypeRef = :imageTypeRef AND i.dataOwnerRef = :dataOwnerRef AND "
                        + QueryHelper.objectValidCondition("i", "now") + " ORDER BY i.version DESC", Image.class);
        query.setParameter("imageTypeRef", imageTypeRef);
        query.setParameter("dataOwnerRef", dataOwnerRef);
        query.setParameter("now", Instant.now());
        return withKeyValues(query.getResultList()).stream().findFirst();
    }

    @Override
    public boolean existsCurrentWithImageType(String imageTypeRef) {
        TypedQuery<Long> query = entityManager.createQuery(
                "SELECT COUNT(i) FROM Image i WHERE i.imageTypeRef = :imageTypeRef AND "
                        + QueryHelper.objectValidCondition("i", "now"), Long.class);
        query.setParameter("imageTypeRef", imageTypeRef);
        query.setParameter("now", Instant.now());
        return query.getSingleResult() > 0;
    }

    /**
     * The key values are a lazy collection, and GraphQL reads them after the transaction has ended.
     */
    private List<Image> withKeyValues(List<Image> images) {
        if (!images.isEmpty()) {
            entityManager.createQuery("SELECT DISTINCT i FROM Image i LEFT JOIN FETCH i.keyValues WHERE i IN :images", Image.class)
                    .setParameter("images", images)
                    .getResultList();
        }
        return images;
    }

    private void setFilterParams(Query query, String dataOwnerRef, List<String> netexIds, String imageTypeRef) {
        if (netexIds != null && !netexIds.isEmpty()) {
            query.setParameter("netexIds", netexIds);
        }
        if (imageTypeRef != null && !imageTypeRef.isEmpty()) {
            query.setParameter("imageTypeRef", imageTypeRef);
        }
        if (dataOwnerRef != null) {
            query.setParameter("dataOwnerRef", dataOwnerRef);
        }
    }
}
