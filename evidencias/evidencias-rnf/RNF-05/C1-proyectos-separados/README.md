# C1 — Proyectos separados y comunicación HTTP

La separación se comprueba en la estructura del repositorio. Angular se encuentra en [`frontend/`](../../../../../frontend/) y Spring Boot en [`backend/`](../../../../../backend/).

Como ejemplo de comunicación HTTP, [`ActivoApiService`](../../../../../frontend/src/app/features/activos/services/activo-api.service.ts) usa Angular `HttpClient` para consumir rutas `/api/activos`. El backend expone esas rutas desde [`ActivoController`](../../../../../backend/src/main/java/cl/gorearaucania/dti/modules/activo/controller/ActivoController.java), cuyo prefijo es `/api/activos`.

No se requiere captura de pantalla para este criterio. Los archivos fuente enlazados constituyen la evidencia directa.
