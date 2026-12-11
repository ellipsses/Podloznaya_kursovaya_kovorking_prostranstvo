--liquibase formatted sql
--changeset coworking:005
UPDATE workspaces
SET description = 'Два рабочих места рядом с мониторами'
WHERE code = 'OS-03';

INSERT INTO workspace_amenities(workspace_id, amenity_id)
SELECT w.id, a.id
FROM workspaces w
CROSS JOIN amenities a
WHERE w.code = 'OS-03' AND a.name = 'Монитор'
  AND NOT EXISTS (
    SELECT 1 FROM workspace_amenities wa
    WHERE wa.workspace_id = w.id AND wa.amenity_id = a.id
  );
