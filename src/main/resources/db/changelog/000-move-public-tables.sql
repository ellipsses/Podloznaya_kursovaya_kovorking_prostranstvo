--liquibase formatted sql
--changeset coworking:000 splitStatements:false
DO $$
BEGIN
    -- Схема создаётся Hikari перед стартом Liquibase.
    -- Перенос нужен только базам, где первоначальная миграция уже была выполнена.
    IF to_regclass('public.workspaces') IS NOT NULL AND EXISTS (
        SELECT 1
        FROM public.databasechangelog
        WHERE id = '001' AND author = 'coworking' AND filename = 'db/changelog/001-schema.sql'
    ) THEN
        ALTER TABLE public.users SET SCHEMA coworking_schema;
        ALTER TABLE public.user_roles SET SCHEMA coworking_schema;
        ALTER TABLE public.zones SET SCHEMA coworking_schema;
        ALTER TABLE public.amenities SET SCHEMA coworking_schema;
        ALTER TABLE public.tariffs SET SCHEMA coworking_schema;
        ALTER TABLE public.holidays SET SCHEMA coworking_schema;
        ALTER TABLE public.workspaces SET SCHEMA coworking_schema;
        ALTER TABLE public.workspace_amenities SET SCHEMA coworking_schema;
        ALTER TABLE public.bookings SET SCHEMA coworking_schema;
        ALTER TABLE public.audit_log SET SCHEMA coworking_schema;
    END IF;
END
$$;
