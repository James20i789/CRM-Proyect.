-- Opcional. Ejecutar como script (F5) después de fase-6/01_seguridad.sql.
-- Introduzca cuatro hashes BCrypt distintos, de coste 12, generados fuera de Oracle.
WHENEVER SQLERROR EXIT FAILURE ROLLBACK
SET DEFINE ON
SET VERIFY OFF
SET ECHO OFF
ACCEPT hash_admin CHAR PROMPT 'Hash BCrypt de demo.admin: ' HIDE
ACCEPT hash_cajero CHAR PROMPT 'Hash BCrypt de demo.cajero: ' HIDE
ACCEPT hash_mesero CHAR PROMPT 'Hash BCrypt de demo.mesero: ' HIDE
ACCEPT hash_cocina CHAR PROMPT 'Hash BCrypt de demo.cocina: ' HIDE
DECLARE
    PROCEDURE crear(p_usuario VARCHAR2, p_rol VARCHAR2, p_hash VARCHAR2) IS
    BEGIN
        IF p_hash IS NULL OR NOT REGEXP_LIKE(p_hash, '^\$2[aby]\$12\$[./A-Za-z0-9]{53}$', 'c') THEN
            RAISE_APPLICATION_ERROR(-20006, 'Se requiere un hash BCrypt de coste 12.');
        END IF;
        MERGE INTO USUARIO u
        USING (SELECT ID FROM ROL WHERE CODIGO = p_rol) r
        ON (u.NOMBRE_USUARIO = p_usuario)
        WHEN NOT MATCHED THEN INSERT (NOMBRE_USUARIO, ROL_ID, CLAVE_HASH, ACTIVO)
            VALUES (p_usuario, r.ID, p_hash, 1);
    END;
BEGIN
    crear('demo.admin', 'ADMIN', '&hash_admin');
    crear('demo.cajero', 'CAJERO', '&hash_cajero');
    crear('demo.mesero', 'MESERO_VENDEDOR', '&hash_mesero');
    crear('demo.cocina', 'COCINA', '&hash_cocina');
END;
/
COMMIT;
UNDEFINE hash_admin hash_cajero hash_mesero hash_cocina
