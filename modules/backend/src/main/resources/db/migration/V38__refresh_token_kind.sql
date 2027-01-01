-- Tipo de sesión de cada token de refresco (add-platform-console design.md D1).
--
-- La sesión de la clínica y la de la plataforma comparten la tabla, pero nunca se sirven una a la otra: toda
-- búsqueda o borrado por token filtra por hash y tipo. Las filas existentes son sesiones de clínica. Sigue sin
-- RLS, como users: es de la identidad global, no de una clínica.

ALTER TABLE refresh_tokens
    ADD COLUMN kind VARCHAR(10) NOT NULL DEFAULT 'CLINIC',
    ADD CONSTRAINT ck_refresh_tokens_kind CHECK (kind IN ('CLINIC', 'PLATFORM'));
