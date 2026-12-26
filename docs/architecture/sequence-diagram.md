# Flujos de ejecución

Los siguientes diagramas muestran cómo se procesan las operaciones más importantes de la API. Se enfocan en el recorrido entre el recurso REST, la capa de servicio, el repositorio y los sistemas externos.

## Registrar un cliente

El servicio comprueba primero que el correo no esté registrado. Si está disponible, obtiene el gentilicio y luego solicita al repositorio guardar el cliente.

```mermaid
sequenceDiagram
    actor Client as Cliente HTTP
    participant Resource as CustomerResource
    participant Service as CustomerService
    participant Demonym as CountryDemonymService
    participant API as Countries API v5
    participant Repo as CustomerRepository
    participant DB as PostgreSQL

    Client->>Resource: POST /api/v1/customers
    Resource->>Service: create(request)
    Service->>Repo: existsByEmail(email)
    Repo->>DB: Consultar correo
    DB-->>Repo: Resultado
    Repo-->>Service: Disponible / registrado
    alt Correo ya registrado
        Service-->>Resource: DuplicateEmailException
        Resource-->>Client: 409 Conflict
    else Correo disponible
        Service->>Demonym: findDemonym(country)
        Demonym->>API: Consultar país
        API-->>Demonym: Datos del país
        Demonym-->>Service: Gentilicio
        Service->>Repo: create(customer)
        Repo->>DB: INSERT customers
        DB-->>Repo: Cliente guardado e ID
        Repo-->>Service: Customer
        Service-->>Resource: CustomerResponse
        Resource-->>Client: 201 Created
    end
```

## Consultar clientes

El filtro por país es opcional. Si se proporciona, se normaliza y valida antes de consultar el repositorio.

```mermaid
sequenceDiagram
    actor Client as Cliente HTTP
    participant Resource as CustomerResource
    participant Service as CustomerService
    participant Repo as CustomerRepository
    participant DB as PostgreSQL

    Client->>Resource: GET /api/v1/customers?country=DO
    Resource->>Service: findAll(country)
    Service->>Service: Normalizar y validar filtro
    Service->>Repo: findByCountryOrdered(country)
    Repo->>DB: SELECT customers por país
    DB-->>Repo: Lista de clientes
    Repo-->>Service: Lista de Customer
    Service->>Service: Convertir a CustomerResponse
    Service-->>Resource: Lista de respuestas
    Resource-->>Client: 200 OK
```

## Actualizar un cliente

La operación es parcial: solo se modifican los campos permitidos que estén presentes en la solicitud. Si cambia el país, se obtiene el nuevo gentilicio antes de guardar la actualización.

```mermaid
sequenceDiagram
    actor Client as Cliente HTTP
    participant Resource as CustomerResource
    participant Service as CustomerService
    participant Demonym as CountryDemonymService
    participant API as Countries API v5
    participant Repo as CustomerRepository
    participant DB as PostgreSQL

    Client->>Resource: PATCH /api/v1/customers/{id}
    Resource->>Service: update(id, request)
    opt La solicitud incluye country
        Service->>Demonym: findDemonym(country)
        Demonym->>API: Consultar país
        API-->>Demonym: Datos del país
        Demonym-->>Service: Gentilicio
    end
    Service->>Repo: update(id, request, demonym)
    Repo->>DB: Leer y actualizar cliente
    DB-->>Repo: Resultado
    Repo-->>Service: Customer actualizado
    Service-->>Resource: CustomerResponse
    Resource-->>Client: 200 OK
```

## Eliminar un cliente

```mermaid
sequenceDiagram
    actor Client as Cliente HTTP
    participant Resource as CustomerResource
    participant Service as CustomerService
    participant Repo as CustomerRepository
    participant DB as PostgreSQL

    Client->>Resource: DELETE /api/v1/customers/{id}
    Resource->>Service: delete(id)
    Service->>Repo: delete(id)
    Repo->>DB: Buscar y eliminar cliente
    DB-->>Repo: Resultado
    Repo-->>Service: Operación completada
    Service-->>Resource: void
    Resource-->>Client: 204 No Content
```

## Obtener el gentilicio

El cliente REST consulta Countries API v5 usando el código ISO alpha-2. La aplicación utiliza primero la forma española disponible y contempla la forma inglesa como alternativa.

```mermaid
sequenceDiagram
    participant Service as CountryDemonymService
    participant Client as CountriesApiClient
    participant API as Countries API v5

    Service->>Client: findByAlpha2Code(countryCode)
    Client->>API: GET /codes.alpha_2/{code}
    API-->>Client: Respuesta del país
    Client-->>Service: Datos recibidos
    Service->>Service: Leer demonyms.spa.m o demonyms.eng.m
    Service-->>Service: Devolver gentilicio
```
