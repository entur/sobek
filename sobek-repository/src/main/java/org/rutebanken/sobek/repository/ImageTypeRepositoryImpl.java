package org.rutebanken.sobek.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import org.rutebanken.sobek.model.image.ImageType;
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
public class ImageTypeRepositoryImpl implements ImageTypeRepositoryCustom {

    private final DataManagedObjectStructureRepositoryImpl dataManagedObjectStructureRepository;

    @PersistenceContext
    private EntityManager entityManager;

    public ImageTypeRepositoryImpl(DataManagedObjectStructureRepositoryImpl dataManagedObjectStructureRepository) {
        this.dataManagedObjectStructureRepository = dataManagedObjectStructureRepository;
    }

    @Override
    public String findFirstByKeyValues(String key, Set<String> values) {
        return dataManagedObjectStructureRepository.findFirstByKeyValues("image_type", key, values);
    }

    @Override
    public Page<ImageType> findCurrentFiltered(List<String> netexIds, String code, String name, Pageable pageable) {
        Instant now = Instant.now();

        StringBuilder filterSuffix = new StringBuilder();
        if (netexIds != null && !netexIds.isEmpty()) {
            filterSuffix.append(" AND t.netexId IN :netexIds");
        }
        if (code != null && !code.isEmpty()) {
            filterSuffix.append(" AND t.code = :code");
        }
        if (name != null && !name.isEmpty()) {
            name = "%" + QueryHelper.escapeForLike(name.toLowerCase()) + "%";
            filterSuffix.append(" AND (t.name is not null and lower(t.name.value) LIKE :name ESCAPE '\\')");
        }

        String fetchJpql = "SELECT t FROM ImageType t WHERE " + QueryHelper.objectValidCondition("t", "now")
                + filterSuffix + " ORDER BY t.id";

        if (pageable.isUnpaged()) {
            TypedQuery<ImageType> fetchQuery = entityManager.createQuery(fetchJpql, ImageType.class);
            fetchQuery.setParameter("now", now);
            setFilterParams(fetchQuery, netexIds, code, name);
            return new PageImpl<>(withKeyValues(fetchQuery.getResultList()));
        }

        String countJpql = "SELECT COUNT(t) FROM ImageType t WHERE " + QueryHelper.objectValidCondition("t", "now") + filterSuffix;
        TypedQuery<Long> countQuery = entityManager.createQuery(countJpql, Long.class);
        countQuery.setParameter("now", now);
        setFilterParams(countQuery, netexIds, code, name);
        long total = countQuery.getSingleResult();

        TypedQuery<ImageType> fetchQuery = entityManager.createQuery(fetchJpql, ImageType.class);
        fetchQuery.setParameter("now", now);
        setFilterParams(fetchQuery, netexIds, code, name);
        fetchQuery.setFirstResult((int) pageable.getOffset());
        fetchQuery.setMaxResults(pageable.getPageSize());

        return new PageImpl<>(withKeyValues(fetchQuery.getResultList()), pageable, total);
    }

    @Override
    public Optional<ImageType> findCurrentByCode(String code) {
        TypedQuery<ImageType> query = entityManager.createQuery(
                "SELECT t FROM ImageType t WHERE t.code = :code AND " + QueryHelper.objectValidCondition("t", "now") + " ORDER BY t.version DESC", ImageType.class);
        query.setParameter("code", code);
        query.setParameter("now", Instant.now());
        return withKeyValues(query.getResultList()).stream().findFirst();
    }

    /**
     * The key values are a lazy collection, and GraphQL reads them after the transaction has ended.
     */
    private List<ImageType> withKeyValues(List<ImageType> imageTypes) {
        if (!imageTypes.isEmpty()) {
            entityManager.createQuery("SELECT DISTINCT t FROM ImageType t LEFT JOIN FETCH t.keyValues WHERE t IN :imageTypes", ImageType.class)
                    .setParameter("imageTypes", imageTypes)
                    .getResultList();
        }
        return imageTypes;
    }

    private void setFilterParams(Query query, List<String> netexIds, String code, String name) {
        if (netexIds != null && !netexIds.isEmpty()) {
            query.setParameter("netexIds", netexIds);
        }
        if (code != null && !code.isEmpty()) {
            query.setParameter("code", code);
        }
        if (name != null && !name.isEmpty()) {
            query.setParameter("name", name);
        }
    }
}
