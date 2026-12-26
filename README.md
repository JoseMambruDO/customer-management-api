# Customer Management API

API REST para administrar la información de clientes. Permite registrar nuevos clientes, consultar la información almacenada, filtrar por país, actualizar algunos datos y eliminar registros.

El proyecto se desarrolló con Java 25 y Quarkus 4. Utiliza PostgreSQL para guardar la información y consulta un servicio externo de países para obtener el gentilicio correspondiente al país indicado al registrar o cambiar un cliente.

## Funcionalidades

La API permite:

- Registrar clientes.
- Consultar todos los clientes.
- Consultar clientes de un país determinado.
- Buscar un cliente por su identificador.
- Actualizar el correo, la dirección, el teléfono o el país de un cliente.
- Eliminar un cliente.
- Validar los datos recibidos y evitar registros con correos duplicados.

Los datos del cliente incluyen nombre, segundo nombre (opcional), primer apellido, segundo apellido (opcional), correo, dirección, teléfono, país y gentilicio.

El identificador y el gentilicio son asignados por el servidor. El consumidor de la API no debe enviarlos al crear un cliente.

## Tecnologías utilizadas

| Tecnología | Uso |
|---|---|
| Java 25 | Lenguaje de desarrollo |
| Quarkus 4 | Framework de la aplicación |
| PostgreSQL 17 | Base de datos |
| Hibernate ORM with Panache | Acceso a datos |
| Flyway | Control de cambios en la base de datos |
| Quarkus REST y Jackson | Servicios REST e intercambio JSON |
| Hibernate Validator | Validación de solicitudes |
| REST Client | Comunicación con el servicio de países |
| SmallRye OpenAPI / Swagger UI | Documentación y consulta de la API |
| JUnit, Mockito y REST Assured | Pruebas automatizadas |
| Maven Wrapper | Compilación y ejecución |

## Requisitos para ejecutar el proyecto

Antes de iniciar, asegúrate de tener instalado:

- JDK 25.
- Docker Desktop o Docker Engine.
- Git, si vas a clonar el repositorio.

No es necesario instalar Maven por separado, ya que el proyecto incluye Maven Wrapper.

## Configuración

La aplicación utiliza variables de entorno para conectarse a PostgreSQL y al servicio externo de países.

| Variable | Valor predeterminado | Descripción |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/customers` | URL de conexión a PostgreSQL |
| `DB_USERNAME` | `customers` | Usuario de la base de datos |
| `DB_PASSWORD` | `customers` | Contraseña local de PostgreSQL |
| `DB_NAME` | `customers` | Nombre de la base de datos para Docker Compose |
| `DB_PORT` | `5432` | Puerto de PostgreSQL |
| `HTTP_PORT` | `8080` | Puerto de la API |
| `COUNTRIES_API_TOKEN` | Sin valor | Token Bearer para consultar el servicio de países |
| `COUNTRIES_API_URL` | `https://api.restcountries.com/countries/v5` | URL base del servicio de países |

`COUNTRIES_API_TOKEN` es necesario para realizar operaciones que deban consultar el servicio externo. No incluyas el token real en el repositorio ni lo compartas públicamente.

Puedes utilizar el archivo `.env.example` como referencia para preparar tu configuración local. Docker Compose puede leer un archivo `.env`; para ejecutar la aplicación Java, las variables deben estar disponibles en el entorno desde el que se inicia el proceso.

### Configuración en PowerShell

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/customers"
$env:DB_USERNAME = "customers"
$env:DB_PASSWORD = "customers"
$env:COUNTRIES_API_TOKEN = "tu-token"
```

### Configuración en Linux o macOS

```bash
export DB_URL="jdbc:postgresql://localhost:5432/customers"
export DB_USERNAME="customers"
export DB_PASSWORD="customers"
export COUNTRIES_API_TOKEN="tu-token"
```

## Iniciar la base de datos

Desde la carpeta raíz del proyecto, ejecuta:

```bash
docker compose up -d
```

Puedes comprobar que el contenedor está activo con:

```bash
docker compose ps
```

Para consultar los registros de PostgreSQL:

```bash
docker compose logs -f postgres
```

Para detener el contenedor sin borrar la información:

```bash
docker compose down
```

Si necesitas eliminar también los datos almacenados en el volumen local:

```bash
docker compose down -v
```

Ten en cuenta que este último comando elimina los datos de la base de datos local.

## Ejecutar la aplicación

Con PostgreSQL en funcionamiento y las variables de entorno configuradas, inicia Quarkus en modo desarrollo.

En Windows:

```powershell
.\mvnw.cmd quarkus:dev
```

En Linux o macOS:

```bash
./mvnw quarkus:dev
```

La aplicación estará disponible en:

- **API:** `http://localhost:8080/api/v1/customers`
- **Swagger UI:** `http://localhost:8080/q/swagger-ui/`
- **OpenAPI:** `http://localhost:8080/q/openapi`

Flyway aplica las migraciones al iniciar la aplicación. No es necesario crear manualmente las tablas.

## Endpoints disponibles

La API utiliza la ruta base `/api/v1/customers`.

| Método | Ruta | Descripción |
|---|---|---|
| `POST` | `/api/v1/customers` | Registrar un cliente |
| `GET` | `/api/v1/customers` | Consultar todos los clientes |
| `GET` | `/api/v1/customers?country=DO` | Consultar clientes por país |
| `GET` | `/api/v1/customers/{id}` | Consultar un cliente por ID |
| `PATCH` | `/api/v1/customers/{id}` | Actualizar datos permitidos |
| `DELETE` | `/api/v1/customers/{id}` | Eliminar un cliente |

### Registrar un cliente

Ejemplo de solicitud:

```bash
curl -X POST "http://localhost:8080/api/v1/customers" \
  -H "Content-Type: application/json" \
  -d '{
    "firstName": "Laura",
    "secondName": "Sofía",
    "firstLastName": "Gómez",
    "secondLastName": "Pérez",
    "email": "laura.gomez@example.com",
    "address": "Calle Mayor 12, Madrid",
    "phone": "+34 612 345 678",
    "country": "ES"
  }'
```

El servidor valida los datos, consulta el gentilicio y guarda el cliente. El identificador y el gentilicio aparecen en la respuesta.

### Consultar clientes

```bash
curl "http://localhost:8080/api/v1/customers"
```

### Filtrar por país

El país se indica mediante su código ISO 3166-1 alpha-2:

```bash
curl "http://localhost:8080/api/v1/customers?country=DO"
```

### Consultar un cliente

```bash
curl "http://localhost:8080/api/v1/customers/1"
```

### Actualizar un cliente

La actualización es parcial. Solo se pueden modificar el correo, la dirección, el teléfono y el país. Los campos que no se incluyan permanecen sin cambios.

```bash
curl -X PATCH "http://localhost:8080/api/v1/customers/1" \
  -H "Content-Type: application/json" \
  -d '{
    "email": "laura.nuevo@example.com",
    "phone": "+1 809 555 0100"
  }'
```

Si se cambia el país, la aplicación vuelve a consultar el servicio externo para obtener el nuevo gentilicio.

### Eliminar un cliente

```bash
curl -i -X DELETE "http://localhost:8080/api/v1/customers/1"
```

Cuando la eliminación se realiza correctamente, la API responde con `204 No Content`.

## Datos y validaciones

Los campos obligatorios no pueden estar vacíos. El segundo nombre y el segundo apellido son opcionales.

Algunas reglas aplicadas por la API:

- El correo debe tener un formato válido y no puede repetirse.
- El correo se normaliza a minúsculas.
- El código de país se normaliza a mayúsculas y debe tener dos letras.
- Los espacios al principio y al final de los valores se eliminan.
- El identificador y el gentilicio no pueden establecerse desde la solicitud de creación.
- En una actualización, solo se aceptan los campos indicados en la sección anterior.

Los errores se devuelven en formato JSON. Por ejemplo:

```json
{
  "timestamp": "2026-12-24T15:30:00Z",
  "status": 409,
  "error": "EMAIL_ALREADY_EXISTS",
  "message": "A customer with the same email already exists",
  "path": "/api/v1/customers"
}
```

Entre las respuestas que puede devolver la API se encuentran:

| Código HTTP | Situación |
|---|---|
| `200` | Consulta o actualización realizada |
| `201` | Cliente creado |
| `204` | Cliente eliminado |
| `400` | Datos de entrada inválidos |
| `404` | Cliente o recurso no encontrado |
| `409` | Correo duplicado o conflicto de integridad |
| `415` | Tipo de contenido no soportado |
| `422` | País inválido o gentilicio no disponible |
| `503` | Servicio externo de países no disponible |

## Consulta del gentilicio

Para obtener el gentilicio se utiliza Countries API v5. La aplicación envía el código de país y consulta el servicio externo; no mantiene una lista local de países ni sustituye la respuesta con valores inventados.

Cuando el proveedor devuelve el gentilicio en español, se utiliza ese valor. Si no está disponible, se intenta utilizar la forma masculina en inglés que devuelve el mismo servicio. Si ninguno de los dos valores está disponible, la operación se rechaza.

Se han configurado tiempos máximos de espera para la comunicación. Ante fallos transitorios —como un timeout, un problema de conexión o una respuesta HTTP 5xx— se permite un único reintento adicional. Los errores permanentes, como una solicitud inválida o un país inexistente, no se reintentan.

Si el servicio continúa sin responder, el cliente no se guarda. Del mismo modo, si se está cambiando el país de un cliente y la consulta falla, los demás cambios enviados en esa misma solicitud tampoco se aplican.

## Pruebas

Las pruebas automatizadas cubren las operaciones de la API, las validaciones, las reglas de negocio, la persistencia y la comunicación con el servicio externo.

Para ejecutarlas se necesita Docker en funcionamiento, ya que las pruebas de integración utilizan una instancia aislada de PostgreSQL. No hace falta un token real ni conexión a internet: el servicio de países se simula durante las pruebas.

Ejecutar la suite completa:

En Windows:

```powershell
.\mvnw.cmd clean verify
```

En Linux o macOS:

```bash
./mvnw clean verify
```

Para ejecutar únicamente las pruebas:

```bash
./mvnw test
```

## Organización del proyecto

El código está organizado por responsabilidades para facilitar su lectura y mantenimiento:

| Paquete | Responsabilidad |
|---|---|
| `resource` | Recibe las solicitudes HTTP y construye las respuestas |
| `service` | Contiene las reglas de negocio |
| `repository` | Gestiona el acceso a PostgreSQL |
| `entity` | Define los datos que se almacenan |
| `dto` | Define los datos de entrada y salida de la API |
| `client` | Se comunica con el servicio externo de países |
| `mapper` | Convierte entre los modelos utilizados por la aplicación |
| `exception` | Gestiona los errores de la aplicación |
| `config` | Agrupa la configuración específica |

Las migraciones de base de datos se encuentran en `src/main/resources/db/migration`.

## Alcance

Esta entrega se centra en la API REST de gestión de clientes y en los requisitos funcionales de la prueba. No incluye interfaz gráfica, autenticación ni autorización, ya que no forman parte del alcance definido.

Los diversos digramas pueden ser localizado en la carpeta docs.