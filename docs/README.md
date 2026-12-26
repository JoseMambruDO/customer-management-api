# Documentación técnica

Esta sección explica cómo está organizada **Customer Management API**, cómo se procesan las operaciones principales y cómo se guarda la información de los clientes.

Los diagramas están escritos en Mermaid para que GitHub los muestre directamente en los archivos Markdown. De esta forma no depender de servicios de terceros, y tener el proyecto documentado en Github.

## Documentos

| Tema | Documento | Qué encontrarás |
|---|---|---|
| Arquitectura | [Vista general](architecture/architecture-overview.md) | Componentes principales y comunicación entre ellos. |
| Arquitectura | [Flujos de ejecución](architecture/sequence-diagram.md) | Secuencia de las operaciones principales de la API. |
| Base de datos | [Modelo de datos](database/entity-relationship.md) | Tabla `customers`, campos y restricciones. |
| Diseño de software | [Clases principales](design/class-diagram.md) | Responsabilidades y dependencias entre clases. |
| Reglas de negocio | [Validaciones y operaciones](business-rules/business-flows.md) | Reglas aplicadas al crear, consultar, actualizar y eliminar clientes. |

## Alcance

La documentación se limita a las funcionalidades presentes en el proyecto: gestión de clientes, persistencia en PostgreSQL y consulta del gentilicio mediante el servicio externo configurado. 

[Volver al README principal](../README.md)
