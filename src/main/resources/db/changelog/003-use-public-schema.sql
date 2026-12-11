--liquibase formatted sql
--changeset coworking:003 splitStatements:false
DO $$
BEGIN
    IF to_regnamespace('coworking_schema') IS NOT NULL THEN
        ALTER TABLE IF EXISTS coworking_schema.users SET SCHEMA public;
        ALTER TABLE IF EXISTS coworking_schema.user_roles SET SCHEMA public;
        ALTER TABLE IF EXISTS coworking_schema.zones SET SCHEMA public;
        ALTER TABLE IF EXISTS coworking_schema.amenities SET SCHEMA public;
        ALTER TABLE IF EXISTS coworking_schema.tariffs SET SCHEMA public;
        ALTER TABLE IF EXISTS coworking_schema.holidays SET SCHEMA public;
        ALTER TABLE IF EXISTS coworking_schema.workspaces SET SCHEMA public;
        ALTER TABLE IF EXISTS coworking_schema.workspace_amenities SET SCHEMA public;
        ALTER TABLE IF EXISTS coworking_schema.bookings SET SCHEMA public;
        ALTER TABLE IF EXISTS coworking_schema.audit_log SET SCHEMA public;

        IF EXISTS (
            SELECT 1
            FROM pg_extension extension
            JOIN pg_namespace namespace ON namespace.oid = extension.extnamespace
            WHERE extension.extname = 'btree_gist' AND namespace.nspname = 'coworking_schema'
        ) THEN
            ALTER EXTENSION btree_gist SET SCHEMA public;
        END IF;

        -- RESTRICT сохраняет сторонние объекты, если схема использовалась для других задач.
        DROP SCHEMA coworking_schema RESTRICT;
    END IF;
END
$$;
