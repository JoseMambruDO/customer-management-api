# Modelo de base de datos

La aplicación almacena la información de los clientes en una tabla llamada `customers`. El modelo actual utiliza una sola tabla y no define relaciones con otras entidades.

## Diagrama entidad-relación

```mermaid
erDiagram
    CUSTOMERS {
        BIGINT id PK
        VARCHAR first_name "NOT NULL, max 100"
        VARCHAR second_name "NULL, max 100"
        VARCHAR first_last_name "NOT NULL, max 100"
        VARCHAR second_last_name "NULL, max 100"
        VARCHAR email "NOT NULL, UNIQUE, max 254"
        VARCHAR address "NOT NULL, max 255"
        VARCHAR phone "NOT NULL, max 30"
        VARCHAR country "NOT NULL, ISO alpha-2"
        VARCHAR demonym "NOT NULL, max 100"
    }
```

## Campos de la tabla

| Columna | Tipo | Obligatorio | Descripción |
|---|---|---:|---|
| `id` | `BIGINT` | Sí | Identificador generado por PostgreSQL y clave primaria. |
| `first_name` | `VARCHAR(100)` | Sí | Primer nombre. |
| `second_name` | `VARCHAR(100)` | No | Segundo nombre. |
| `first_last_name` | `VARCHAR(100)` | Sí | Primer apellido. |
| `second_last_name` | `VARCHAR(100)` | No | Segundo apellido. |
| `email` | `VARCHAR(254)` | Sí | Correo electrónico único. |
| `address` | `VARCHAR(255)` | Sí | Dirección del cliente. |
| `phone` | `VARCHAR(30)` | Sí | Teléfono del cliente. |
| `country` | `VARCHAR(2)` | Sí | Código de país ISO 3166-1 alpha-2. |
| `demonym` | `VARCHAR(100)` | Sí | Gentilicio obtenido desde el servicio externo. |

## Restricciones principales

- `id` es la clave primaria y se genera mediante `IDENTITY`.
- `email` tiene una restricción `UNIQUE` para evitar correos duplicados.
- Los campos obligatorios no admiten valores nulos ni cadenas vacías compuestas solo por espacios, de acuerdo con las restricciones definidas en la migración.
- `country` debe contener dos letras mayúsculas.
- Los nombres y apellidos secundarios admiten `NULL`.
- Existe un índice sobre `country` para apoyar las consultas que filtran clientes por país.

## Gestión del esquema

Flyway ejecuta la migración `V1__create_customers_table.sql`, ubicada en `src/main/resources/db/migration`. Hibernate ORM utiliza la estrategia `validate`, por lo que comprueba que el mapeo de `Customer` corresponda con la estructura existente en lugar de crear o modificar las tablas.

No hay tablas relacionadas ni claves foráneas en el modelo actual.
