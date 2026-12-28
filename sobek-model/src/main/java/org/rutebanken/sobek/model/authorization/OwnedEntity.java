package org.rutebanken.sobek.model.authorization;


public interface OwnedEntity {
    String getDataOwnerRef();
    void setDataOwnerRef(String dataOwnerRef);

    /**
     * False if the data owner is not an organisation in the registry (the shared images), so that it is not validated against it.
     */
    default boolean hasRegisteredDataOwner() {
        return true;
    }
}
