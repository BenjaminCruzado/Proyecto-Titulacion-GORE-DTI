# Consulta de solicitudes recibidas

## Alcance

Los `GET` consultan solicitudes y progreso. El progreso de preparación se guarda en `solicitud_ficha.datos_json_preparacion`, separado del JSON original `datos_json_recibidos`. Solo el nuevo `POST /{id}/aprobar` aplica la preparación a las tablas definitivas, dentro de una transacción. La recepción de Janis continúa en `POST /api/solicitudes-ficha` y mantiene el encabezado `X-Janis-Secret` y su comportamiento idempotente.

## Endpoints

- `GET /api/solicitudes-ficha?page=0&size=20&q=ACC&tipo=Habilitacion`
- `GET /api/solicitudes-ficha/{id}`
- `GET /api/solicitudes-ficha/{id}/progreso`
- `PUT /api/solicitudes-ficha/{id}/progreso`
- `POST /api/solicitudes-ficha/{id}/aprobar` (sin cuerpo; usa exclusivamente el progreso guardado)
- `GET /api/funcionarios/validar-identificadores?rut=...&correoInstitucional=...`

La página acepta `q` opcional (código, RUT o nombre), `tipo` opcional (`Habilitacion`, `Modificacion` o `Deshabilitacion`), `page` desde cero y `size` entre 1 y 100. Si se omite `tipo`, se incluyen todos los tipos.

El detalle entrega `datosJsonRecibidos` como JSON estructurado. Los metadatos de lista/detalle —ID, código, tipo, estado y fecha de recepción— provienen de las columnas de `solicitud_ficha`.

El GET de progreso responde `404` si aún no existe una preparación guardada. El PUT recibe `{ "datosJsonPreparacion": { ... } }` y sobrescribe la columna de preparación de esa solicitud; no modifica `datos_json_recibidos` ni inicia aprobación. No permite cambios cuando la solicitud está `Procesada` o `Rechazado`.

El endpoint de aprobación solo procesa solicitudes `Habilitacion` en estado `Pendiente` o `En Proceso`. La petición no acepta datos de preparación; el backend bloquea la solicitud, vuelve a validar el progreso y los catálogos, crea el funcionario, accesos y grupos aprobados, registra la auditoría y cambia a `Procesada` en una única transacción. Modificación y Deshabilitación permanecen consultables y permiten guardar progreso, pero no aprobarse.

## Seguridad

El proyecto no implementa autenticación de usuarios DTI. Los GET, PUT de progreso y POST de aprobación siguen el comportamiento general del backend y no tienen autenticación DTI. `X-Janis-Secret` protege únicamente la recepción POST exacta de Janis; no es una credencial para Angular ni se requiere para consultar, guardar progreso o aprobar.

Esta configuración está destinada al entorno de desarrollo y pruebas. Mantener el backend en una red de desarrollo restringida; no publicar estos endpoints en Internet mientras no exista autenticación/autorización DTI u otro control de acceso en la infraestructura.

## Pruebas manuales

Iniciar el backend con el comando habitual y PostgreSQL local en ejecución. No se necesita una variable adicional para las consultas. Luego probar en Insomnia:

```text
GET http://localhost:8080/api/solicitudes-ficha?page=0&size=20
GET http://localhost:8080/api/solicitudes-ficha?page=0&size=20&tipo=Modificacion
GET http://localhost:8080/api/solicitudes-ficha?page=0&size=20&q=ACC-20261109
GET http://localhost:8080/api/solicitudes-ficha/1
GET http://localhost:8080/api/funcionarios/validar-identificadores?rut=99000001-8&correoInstitucional=persona%40gore.cl
PUT http://localhost:8080/api/solicitudes-ficha/1/progreso
POST http://localhost:8080/api/solicitudes-ficha/1/aprobar
```

Para probar la aprobación, primero guarda el progreso mediante el PUT. La aprobación no acepta cuerpo y debe rechazarse con `409` si el tipo no es Habilitación, la solicitud ya fue procesada, falta progreso o no se cumplen las validaciones. Usa únicamente datos y catálogos válidos del entorno de desarrollo: una aprobación exitosa crea registros definitivos.

La lista devuelve una página con `contenido`, `pagina`, `tamano`, `totalElementos` y `totalPaginas`. Cada elemento contiene `idSolicitud`, `codigoSolicitud`, `tipoSolicitud`, `rutFuncionario`, `nombreFuncionario`, `estadoSolicitud` y `fechaRecepcion`. El detalle contiene los metadatos y `datosJsonRecibidos`.

Después, iniciar Angular desde `frontend` con `npm start`; el proxy `/api` debe apuntar al backend local. La pantalla `http://localhost:4200/solicitudes` consulta la API real. No se incluyen datos de demostración.
