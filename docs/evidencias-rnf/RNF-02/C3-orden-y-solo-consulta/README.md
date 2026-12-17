# C3 — Orden cronológico y consulta sin edición/eliminación

`HistorialActivoRepositoryTest` comprueba que la consulta ordena los eventos desde el más reciente al más antiguo, con el identificador como desempate. `HistorialActivoControllerTest` comprueba que el endpoint de historial rechaza operaciones HTTP PUT y DELETE, ya que solo expone consulta.

Ejecutar desde la raíz del repositorio con:

```powershell
mvn -f backend/pom.xml "-Dtest=HistorialActivoRepositoryTest,HistorialActivoControllerTest" test
```

Los reportes JUnit están guardados en esta carpeta. La imagen `captura-historial-activo.png` muestra la vista con los datos personales anonimizados, varios eventos en orden descendente y sin controles de edición o eliminación.
