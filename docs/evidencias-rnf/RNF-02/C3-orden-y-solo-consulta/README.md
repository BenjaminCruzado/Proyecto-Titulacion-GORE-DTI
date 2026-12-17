# C3 — Orden cronológico y consulta sin edición/eliminación

`HistorialActivoRepositoryTest` comprueba que la consulta ordena los eventos desde el más reciente al más antiguo, con el identificador como desempate. `HistorialActivoControllerTest` comprueba que el endpoint de historial rechaza operaciones HTTP PUT y DELETE, ya que solo expone consulta.

Ejecutar desde la raíz del repositorio con:

```powershell
mvn -f backend/pom.xml "-Dtest=HistorialActivoRepositoryTest,HistorialActivoControllerTest" test
```

Los reportes JUnit están guardados en esta carpeta. La captura muestra la vista con datos personales anonimizados, eventos en orden descendente y sin controles de edición o eliminación.

![Historial de activo con datos anonimizados](captura-historial-activo.png)
