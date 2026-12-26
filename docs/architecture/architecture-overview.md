# Arquitectura de la aplicación

**Customer Management API** es una API REST construida con Java 25 y Quarkus 4. Expone operaciones para registrar, consultar, actualizar parcialmente y eliminar clientes. Los datos se guardan en PostgreSQL y, al registrar o cambiar el país de un cliente, se consulta un servicio externo para obtener su gentilicio.

## Vista general

La aplicación está organizada en tres capas principales: recursos REST, servicios y repositorio. La integración con Countries API se realiza desde un servicio separado.

```mermaid
flowchart TD
    C[Cliente HTTP] --> R[CustomerResource]
    R --> S[CustomerService]
    S --> M[CustomerMapper]
    S --> D[CountryDemonymService]
    D --> X[CountriesApiClient]
    X --> API[Countries API v5]
    S --> Repo[CustomerRepository]
    Repo --> ORM[Hibernate ORM con Panache]
    ORM --> DB[(PostgreSQL)]
    Flyway[Flyway] -. administra el esquema .-> DB
    R -. errores .-> E[ApiExceptionMappers]
    S -. errores .-> E
    Repo -. errores .-> E
    E --> C
```

## Responsabilidad de cada componente

| Componente | Responsabilidad |
|---|---|
| `CustomerResource` | Recibe las solicitudes HTTP y devuelve las respuestas de la API. |
| `CustomerService` | Coordina las operaciones de clientes y aplica las reglas de negocio. |
| `CustomerRepository` | Consulta y modifica los registros de `customers` mediante Panache. |
| `Customer` | Representa la entidad persistida en PostgreSQL. |
| `CustomerMapper` | Convierte los datos de las solicitudes en entidades y las entidades en respuestas. |
| `CountryDemonymService` | Obtiene el gentilicio a partir del código de país. |
| `CountriesApiClient` | Realiza la comunicación HTTP con Countries API v5. |
| `ApiExceptionMappers` | Convierte las excepciones manejadas por la aplicación en respuestas de error. |
| `Flyway` | Ejecuta la migración que crea el esquema de la base de datos. |

## Endpoints disponibles

La API utiliza la ruta base `/api/v1/customers`.

| Método | Ruta | Uso |
|---|---|---|
| `POST` | `/api/v1/customers` | Registrar un cliente. |
| `GET` | `/api/v1/customers` | Consultar todos los clientes. |
| `GET` | `/api/v1/customers?country=DO` | Filtrar clientes por código de país. |
| `GET` | `/api/v1/customers/{id}` | Consultar un cliente por su identificador. |
| `PATCH` | `/api/v1/customers/{id}` | Actualizar los campos permitidos. |
| `DELETE` | `/api/v1/customers/{id}` | Eliminar un cliente. |

## Tecnologías principales

- **Java 25** y **Quarkus 4** para la aplicación.
- **Hibernate ORM con Panache** para el acceso a datos.
- **PostgreSQL 17** como base de datos.
- **Flyway** para administrar la migración del esquema.
- **Quarkus REST Client** para consultar Countries API v5.
- **SmallRye OpenAPI / Swagger UI** para consultar la definición de la API.

## Persistencia e integración externa

La entidad `Customer` se guarda en la tabla `customers`. Flyway administra la estructura de esa tabla y Hibernate valida que el mapeo de la entidad sea compatible con el esquema existente.

Countries API v5 se consulta cuando se crea un cliente o cuando se cambia su país. Las operaciones de lectura no necesitan consultar ese servicio porque el gentilicio ya está almacenado junto con los datos del cliente.

## Manejo de errores

Las excepciones que se producen durante el procesamiento se convierten en respuestas JSON mediante `ApiExceptionMappers`. De esta manera, los errores de validación, los registros no encontrados, los correos duplicados y los problemas con el proveedor externo se devuelven con una estructura común.
