# Diseño de clases

El código separa la atención de solicitudes HTTP, la lógica de negocio y el acceso a datos. También mantiene aislada la consulta del gentilicio para que la comunicación con Countries API no quede mezclada con las operaciones de persistencia.

## Clases principales

```mermaid
classDiagram
    class CustomerResource {
        +create(CustomerCreateRequest) Response
        +findAll(String country) List~CustomerResponse~
        +findById(Long id) CustomerResponse
        +update(Long id, CustomerUpdateRequest) CustomerResponse
        +delete(Long id) Response
    }

    class CustomerService {
        +create(CustomerCreateRequest) CustomerResponse
        +findAll(String countryFilter) List~CustomerResponse~
        +findById(Long id) CustomerResponse
        +update(Long id, CustomerUpdateRequest) CustomerResponse
        +delete(Long id) void
    }

    class CustomerRepository {
        +findAllOrdered() List~Customer~
        +findByCountryOrdered(String country) List~Customer~
        +existsByEmail(String email) boolean
        +create(Customer) Customer
        +update(Long id, CustomerUpdateRequest, String demonym) Customer
        +delete(Long id) void
    }

    class Customer {
        -Long id
        -String firstName
        -String secondName
        -String firstLastName
        -String secondLastName
        -String email
        -String address
        -String phone
        -String country
        -String demonym
        +changeEmail(String email) void
        +changeAddress(String address) void
        +changePhone(String phone) void
        +changeCountry(String country, String demonym) void
    }

    class CustomerMapper {
        +toEntity(CustomerCreateRequest, String demonym) Customer
        +toResponse(Customer) CustomerResponse
    }

    class CountryDemonymService {
        +findDemonym(String countryCode) String
    }

    class CountriesApiClient {
        <<interface>>
        +findByAlpha2Code(String code, String authorization) Response
    }

    CustomerResource --> CustomerService
    CustomerService --> CustomerRepository
    CustomerService --> CountryDemonymService
    CustomerService ..> CustomerMapper
    CustomerRepository --> Customer
    CustomerMapper ..> Customer
    CountryDemonymService --> CountriesApiClient
```

## Objetos de solicitud y respuesta

- `CustomerCreateRequest` contiene los datos recibidos al registrar un cliente. Es un `record` y normaliza los valores de texto antes de la validación.
- `CustomerUpdateRequest` representa los campos que pueden modificarse mediante `PATCH`. Mantiene información sobre cuáles propiedades fueron enviadas para distinguir entre un campo omitido y uno presente.
- `CustomerResponse` define los datos que la API devuelve al consumidor.
- `CustomerMapper` centraliza la conversión entre los DTO y la entidad `Customer`.

## Validación y normalización

`RequestNormalizer` concentra la normalización de textos, correo y código de país. Para la actualización existe `ValidCustomerUpdate`, junto con `CustomerUpdateValidator`, que valida la solicitud parcial.

## Integración externa

`CountryDemonymService` utiliza `CountriesApiClient` para consultar el gentilicio. La interfaz del cliente REST es implementada en tiempo de ejecución por Quarkus.

## Manejo de errores

`ApiExceptionMappers` transforma las excepciones de la aplicación en respuestas HTTP con el formato `ApiError`. Entre las excepciones manejadas se encuentran los casos de cliente no encontrado, correo duplicado, país inválido y fallos del proveedor externo.
