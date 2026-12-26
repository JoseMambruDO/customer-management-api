# Validaciones y reglas de negocio

Este documento resume las reglas que intervienen en las operaciones de clientes. La intención es explicar el comportamiento de la API sin repetir cada detalle técnico de las clases o de la base de datos.

## Datos requeridos

Al registrar un cliente, se solicitan primer nombre, primer apellido, correo, dirección, teléfono y país. El segundo nombre y el segundo apellido son opcionales.

El identificador y el gentilicio no se reciben como datos de entrada: el primero lo genera la base de datos y el segundo se obtiene mediante Countries API v5.

| Campo | Regla |
|---|---|
| `firstName` | Obligatorio, máximo 100 caracteres. |
| `secondName` | Opcional, máximo 100 caracteres. |
| `firstLastName` | Obligatorio, máximo 100 caracteres. |
| `secondLastName` | Opcional, máximo 100 caracteres. |
| `email` | Obligatorio, formato de correo válido, máximo 254 caracteres y único. |
| `address` | Obligatorio, máximo 255 caracteres. |
| `phone` | Obligatorio, máximo 30 caracteres. |
| `country` | Obligatorio, dos letras según el formato ISO 3166-1 alpha-2. |

## Normalización de datos

Antes de validar y procesar la solicitud, la aplicación normaliza los campos de texto. El correo se convierte a minúsculas y el código de país a mayúsculas. Los espacios al inicio y al final se eliminan; los valores opcionales vacíos se convierten en `null`.

## Registro de un cliente

```mermaid
flowchart TD
    A[Recibir solicitud de creación] --> B[Normalizar y validar datos]
    B --> C{¿Datos válidos?}
    C -->|No| E[Responder 400]
    C -->|Sí| D{¿Correo registrado?}
    D -->|Sí| F[Responder 409]
    D -->|No| G[Consultar gentilicio]
    G --> H{¿Se obtuvo gentilicio?}
    H -->|No| I[Responder error del país o proveedor]
    H -->|Sí| J[Guardar cliente]
    J --> K[Responder 201 Created]
```

La aplicación comprueba si el correo ya existe antes de consultar el servicio externo. Si está disponible, solicita el gentilicio y guarda el cliente. La base de datos también protege la unicidad del correo mediante una restricción `UNIQUE`.

## Código de país y gentilicio

El país se recibe como código ISO 3166-1 alpha-2, por ejemplo `DO`. La aplicación valida el formato de dos letras mayúsculas. Esa comprobación de formato no confirma por sí sola que el país exista.

Para obtener el gentilicio se consulta Countries API v5. Se utiliza primero el valor español (`demonyms.spa.m`) y, si no está disponible, se contempla el valor inglés (`demonyms.eng.m`). El gentilicio se almacena en el registro del cliente.

La consulta externa se realiza al crear un cliente y cuando se modifica su país. Las operaciones de consulta no vuelven a solicitar el gentilicio.

## Actualización parcial

La operación `PATCH /api/v1/customers/{id}` permite modificar `email`, `address`, `phone` y `country`. Los campos omitidos conservan sus valores actuales.

Si la solicitud incluye `country`, la aplicación consulta el nuevo gentilicio y actualiza ambos valores. Enviar un campo modificable con `null` o vacío no equivale a omitirlo: se valida y puede producir un error de solicitud.

## Consulta y eliminación

- `GET /api/v1/customers` devuelve la lista de clientes.
- `GET /api/v1/customers?country=XX` filtra por el código de país. El filtro se normaliza y debe cumplir el formato de dos letras; no consulta Countries API.
- `GET /api/v1/customers/{id}` devuelve el cliente solicitado o un error `404` si no existe.
- `DELETE /api/v1/customers/{id}` elimina el registro y responde `204 No Content` cuando la operación termina correctamente.

## Respuestas habituales

| Situación | Respuesta |
|---|---|
| Solicitud inválida o datos que no pasan validación | `400 Bad Request` |
| Cliente no encontrado | `404 Not Found` |
| Correo ya registrado | `409 Conflict` |
| Código de país con formato válido, pero país no encontrado por el proveedor | `422 Unprocessable Entity` |
| País encontrado, pero sin gentilicio utilizable | `422 Unprocessable Entity` |
| Servicio externo no disponible o fallo no recuperable | `503 Service Unavailable` |
| Cliente creado correctamente | `201 Created` |
| Consulta o actualización correcta | `200 OK` |
| Eliminación correcta | `204 No Content` |

Los errores se devuelven mediante el formato común `ApiError`.
