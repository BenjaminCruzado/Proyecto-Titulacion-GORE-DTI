# RNF-03 — Tiempo de respuesta del sistema

Se evaluó el tiempo de respuesta de dos operaciones del inventario de activos. La prueba envía solicitudes HTTP al endpoint real del controlador de activos, ejecutado en un servidor Spring Boot local y conectado a PostgreSQL 16 mediante Testcontainers.

## Ejecución reproducible

Desde la raíz del repositorio, con Docker disponible:

```powershell
mvn -f backend/pom.xml "-Dtest=ActivoStockResponseTimeIntegrationTest" test
```

El ensayo ejecuta cinco solicitudes de calentamiento, que se descartan, y luego registra treinta solicitudes secuenciales por operación. El tiempo se mide desde el envío HTTP hasta la recepción completa del cuerpo de respuesta. Se calcula la mediana y el percentil 95 usando el método de rango más cercano. La prueba falla si el máximo o el p95 exceden 2.000 ms.

## Resultados de esta ejecución

| Operación medida | Muestras | Mediana | p95 | Máximo | Resultado frente a 2 s |
|---|---:|---:|---:|---:|---|
| Consulta del stock, `GET /api/activos/stock?page=0&size=20` | 30 | 26,497 ms | 36,450 ms | 37,728 ms | Cumple en este ensayo |
| Búsqueda filtrada, `GET /api/activos/stock?q=EquipoPerf&page=0&size=20` | 30 | 21,007 ms | 24,715 ms | 26,111 ms | Cumple en este ensayo |

El conjunto de prueba contiene 120 activos ficticios y usa paginación de 20 elementos. La prueba pasó el 16-12-2026 con OpenJDK 21.0.13, Windows 11 Home Single Language, PostgreSQL 16.16 en un contenedor Docker y Spring Boot con servidor HTTP en un puerto local. El código base correspondía a la rama `prototipo6`, `HEAD` `4ac5ecd`, más los cambios locales de la prueba.

## Evidencia

- [`C1-consulta-stock/README.md`](C1-consulta-stock/README.md) describe la evidencia del criterio de consulta.
- [`C2-busqueda-filtrada/README.md`](C2-busqueda-filtrada/README.md) describe la evidencia del criterio de búsqueda y filtrado.
- [`resultados/mediciones-rnf03.csv`](resultados/mediciones-rnf03.csv) conserva las 60 mediciones individuales y los resúmenes calculados.
- [`resultados/reporte-junit.txt`](resultados/reporte-junit.txt) y [`resultados/reporte-junit.xml`](resultados/reporte-junit.xml) son los reportes de ejecución de Maven Surefire.
- El XML conserva la salida de prueba, con la contraseña temporal generada automáticamente por Spring ocultada.

## Alcance y limitaciones

La medición cubre el tiempo de respuesta de la API y la recepción del cuerpo HTTP en una conexión de bucle local. No mide el tiempo de renderizado en el navegador ni el rendimiento en la red local real del DTI. Además, el ensayo usa un conjunto sintético de 120 activos y una configuración aislada de autenticación para medir la ruta de consulta. Por tanto, estos resultados son evidencia controlada del endpoint y no bastan por sí solos para afirmar el cumplimiento de 2 segundos en la infraestructura institucional o con volúmenes productivos. Para esa afirmación se debe repetir la medición desde un cliente conectado por la red local y con la configuración desplegada.

