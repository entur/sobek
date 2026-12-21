package org.rutebanken.sobek.netex.util;

import org.entur.netex2.model.DataManagedObjectStructure;
import org.entur.netex2.model.KeyListStructure;
import org.entur.netex2.model.KeyValueStructure;

import java.util.function.Consumer;
import java.util.function.Function;

public class KeyValuesHelper {

    /**
     * Sets the value of a key in the key list, so that the key is there once only: the NeTEx schema does not accept a
     * key that is repeated. Any other key value of the same key is removed. A null value removes the key.
     */
    public static void SetToKeyValues(DataManagedObjectStructure objectWithKeyValues, String propertyName, String value) {
        if(objectWithKeyValues.getKeyList() == null) {
            objectWithKeyValues.setKeyList(new KeyListStructure());
        }

        var keyValues = objectWithKeyValues.getKeyList().getKeyValue();
        // A keyvalue with value == null is not allowed according to the XSD, so we remove it if it exists.
        keyValues.removeIf(kv -> propertyName.equals(kv.getKey()));
        if(value != null) {
            keyValues.add(new KeyValueStructure().withKey(propertyName).withValue(value));
        }
    }

    public static <PropertyType> void SetFromKeyValues(String propertyName, KeyListStructure keyList, Function<String, PropertyType> convertFunction, Consumer<PropertyType> setFunction) {
        if(keyList == null) {
            setFunction.accept(null);
            return;
        }

        var value = keyList.getKeyValue().stream().filter(kv -> propertyName.equals(kv.getKey())).findFirst();
        if(!value.isPresent()) {
            setFunction.accept(null);
            return;
        }

        if(value.get().getValue() == null) {
            setFunction.accept(null);
            return;
        }

        setFunction.accept(convertFunction.apply(value.get().getValue()));
    }
}
