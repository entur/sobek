-- The environmental properties of a vehicle type (form drag coefficient, roll resistance coefficient, maximum engine
-- effect and hybrid category) became columns in V9, but the values that were saved as key values before that, and
-- the ones that NeTEx imports have saved as key values since, were never moved. An export then had the property
-- twice, once from the column and once from the key value, which the NeTEx schema does not accept.
--
-- A value that is already in the column is the one that is kept (it is the one that has been exported). A key value that
-- cannot be converted is left in place and reported, for a manual cleanup, instead of being lost.
-- All versions of all vehicle types are handled (vehicle types, trains, compound trains and train elements are all
-- in vehicle_type).

-- 1. Copy to the columns that are empty. If a version has the key more than once, the last one saved is used.
UPDATE vehicle_type vt
SET form_drag_coefficient = s.value::numeric
FROM (SELECT DISTINCT ON (vtkv.vehicle_type_id) vtkv.vehicle_type_id AS id, trim(kv.value) AS value
      FROM vehicle_type_key_values vtkv
               JOIN key_value kv ON kv.id = vtkv.key_values_id
      WHERE kv.key = 'FormDragCoefficient'
        AND trim(kv.value) ~ '^-?[0-9]+(\.[0-9]+)?$'
      ORDER BY vtkv.vehicle_type_id, kv.id DESC) s
WHERE vt.id = s.id
  AND vt.form_drag_coefficient IS NULL;

UPDATE vehicle_type vt
SET roll_resistance_coefficient = s.value::numeric
FROM (SELECT DISTINCT ON (vtkv.vehicle_type_id) vtkv.vehicle_type_id AS id, trim(kv.value) AS value
      FROM vehicle_type_key_values vtkv
               JOIN key_value kv ON kv.id = vtkv.key_values_id
      WHERE kv.key = 'RollResistanceCoefficient'
        AND trim(kv.value) ~ '^-?[0-9]+(\.[0-9]+)?$'
      ORDER BY vtkv.vehicle_type_id, kv.id DESC) s
WHERE vt.id = s.id
  AND vt.roll_resistance_coefficient IS NULL;

UPDATE vehicle_type vt
SET maximum_engine_effectkw = s.value::numeric
FROM (SELECT DISTINCT ON (vtkv.vehicle_type_id) vtkv.vehicle_type_id AS id, trim(kv.value) AS value
      FROM vehicle_type_key_values vtkv
               JOIN key_value kv ON kv.id = vtkv.key_values_id
      WHERE kv.key = 'MaximumEngineEffectKW'
        AND trim(kv.value) ~ '^-?[0-9]+(\.[0-9]+)?$'
      ORDER BY vtkv.vehicle_type_id, kv.id DESC) s
WHERE vt.id = s.id
  AND vt.maximum_engine_effectkw IS NULL;

-- The NeTEx values are chargeable and nonChargeable; the column holds the name of the enum constant
UPDATE vehicle_type vt
SET hybrid_category = CASE s.value WHEN 'chargeable' THEN 'CHARGEABLE' ELSE 'NONCHARGEABLE' END
FROM (SELECT DISTINCT ON (vtkv.vehicle_type_id) vtkv.vehicle_type_id AS id, trim(kv.value) AS value
      FROM vehicle_type_key_values vtkv
               JOIN key_value kv ON kv.id = vtkv.key_values_id
      WHERE kv.key = 'HybridCategory'
        AND trim(kv.value) IN ('chargeable', 'nonChargeable')
      ORDER BY vtkv.vehicle_type_id, kv.id DESC) s
WHERE vt.id = s.id
  AND vt.hybrid_category IS NULL;

-- 2. Remove the key values that are now in the columns (or were already), and the ones without a value
WITH removed AS (
    DELETE FROM vehicle_type_key_values vtkv
        USING key_value kv
        WHERE kv.id = vtkv.key_values_id
            AND (kv.value IS NULL
                OR (kv.key IN ('FormDragCoefficient', 'RollResistanceCoefficient', 'MaximumEngineEffectKW')
                    AND trim(kv.value) ~ '^-?[0-9]+(\.[0-9]+)?$')
                OR (kv.key = 'HybridCategory' AND trim(kv.value) IN ('chargeable', 'nonChargeable')))
            AND kv.key IN ('FormDragCoefficient', 'RollResistanceCoefficient', 'MaximumEngineEffectKW', 'HybridCategory')
        RETURNING vtkv.key_values_id)
DELETE
FROM key_value
WHERE id IN (SELECT key_values_id FROM removed);

-- 3. Report what could not be converted
DO
$$
    DECLARE
        left_over text;
    BEGIN
        SELECT string_agg(DISTINCT vt.netex_id || ' (' || kv.key || '=' || coalesce(kv.value, 'null') || ')', ', ')
        INTO left_over
        FROM vehicle_type_key_values vtkv
                 JOIN key_value kv ON kv.id = vtkv.key_values_id
                 JOIN vehicle_type vt ON vt.id = vtkv.vehicle_type_id
        WHERE kv.key IN ('FormDragCoefficient', 'RollResistanceCoefficient', 'MaximumEngineEffectKW', 'HybridCategory');

        IF left_over IS NOT NULL THEN
            RAISE WARNING 'Environmental key values that could not be converted, left for a manual cleanup: %', left_over;
        END IF;
    END
$$;
