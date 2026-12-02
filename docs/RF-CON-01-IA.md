# RF-CON-01 — proveedor de análisis documental

## Selección técnica

La integración usa **GroqCloud Inference API** mediante su interfaz compatible con OpenAI Chat Completions. El adaptador Java vive detrás de `DocumentAiProvider`; el modelo predeterminado es `qwen/qwen3.8-27b` y se cambia con `GROQ_MODEL`. La llamada usa modo JSON, temperatura cero y el backend valida la forma JSON y las referencias de evidencia antes de guardar propuestas.

Se elige como ruta inicial de desarrollo porque Groq publica un plan de inferencia gratuito (no solo créditos temporales) y ofrece un API HTTP integrable con Java. El modelo Qwen indicado admite texto e imágenes, contexto publicado de 131K tokens y modo JSON; esta implementación envía texto por lotes pequeños y conserva el OCR/extracción local ya existente. No se envían archivos originales ni imágenes a Groq en esta versión. El límite real aplicable debe consultarse en el panel del proyecto; las cuotas dependen de modelo, organización y plan, y el servicio puede devolver 429. No se codifica una cuota fija como garantía.

| Alternativa | API y documentos | Costo/cuota | Privacidad y limitaciones | Evaluación |
|---|---|---|---|---|
| **GroqCloud Inference** | API compatible con OpenAI; modelos de texto y visión; Qwen documenta texto/imagen y modo JSON. El sistema envía texto que extrajo localmente. | Plan gratuito publicado, con límites por modelo y organización sujetos a cambio. El Developer plan es pago por uso. | Groq declara que no retiene por defecto datos de inferencia, pero puede retener entradas/salidas hasta 30 días para confiabilidad/abuso; los datos se alojan en EE. UU. y se puede solicitar Zero Data Retention mediante sus controles. Requiere revisión institucional antes de transmitir documentos de contratación. | **Seleccionado para desarrollo**: API simple, gratuidad verificable y adaptador reemplazable. No se presenta como cuota garantizada ni aprobación para documentos sensibles. |
| **Gemini Developer API — Free Tier** | API, procesamiento de documentos y modelos multimodales disponibles; se integra mediante HTTP/SDK. | Algunos modelos ofrecen uso sin cobro dentro de cuotas Free Tier; exceder el límite requiere plan pagado. | La tabla oficial de precios indica que los datos del Free Tier se usan para mejorar productos; no se debe enviar información personal o sensible bajo ese esquema. | No seleccionado para expedientes institucionales en plan gratuito por la condición de uso de datos. |
| **Ollama local** | API local compatible con clientes HTTP y modelos descargables; el análisis ocurre en infraestructura administrada por el proyecto. | Sin tarifa por token del proveedor; requiere cómputo, almacenamiento y operación local. | Mantiene el documento dentro del entorno local si el modelo y las llamadas no usan funciones cloud. Calidad, velocidad, contexto y licencias varían por modelo y hardware; no hay hardware servidor validado en este proyecto. | Alternativa de privacidad o continuidad. Requiere decidir modelo, capacidad de despliegue y licencias antes de declararla lista para producción. |

## Privacidad y operación

- La clave se configura fuera del repositorio mediante `GROQ_API_KEY`; no se envía al navegador ni se incluye en logs intencionalmente.
- `GROQ_MODEL` permite sustituir el modelo dentro de Groq; `GROQ_BASE_URL` permite apuntar el adaptador a un endpoint compatible para facilitar un futuro proveedor/local.
- La extracción de PDF, DOCX, imágenes y OCR permanece local. El texto se envía a la API en fragmentos secuenciales de hasta 10.000 caracteres para no enviar una carpeta completa en una petición. El recorte evita exceder contextos modestos, pero la salida se debe contrastar con el documento original.
- El plan gratuito puede cambiar y tiene límites dinámicos; el código no reintenta indefinidamente ni recurre a un plan de pago. Configurar una clave y verificar el plan/cuotas es responsabilidad de la operación del entorno.
- Antes de usar expedientes reales, el DTI debe validar la transferencia de texto a un servicio externo, el tratamiento de datos y la residencia en EE. UU. **[COMPLETAR CON BITÁCORA DTI / aprobación institucional]**.

## Configuración

Añadir `GROQ_API_KEY` al entorno del proceso backend (por ejemplo, al archivo local de variables ignorado por Git que use Docker Compose) y opcionalmente `GROQ_MODEL`/`GROQ_BASE_URL`. No copiar la clave a este documento, al frontend ni al repositorio.

## Ejecuciones incrementales, reintentos y cambios de registros

- Flyway V17–V19 agregan progreso, estados de terminación parcial, límite de intentos y auditoría de cambios por campo; no alteran migraciones previas.
- `POST /api/expedientes/analisis` encola el trabajo y responde con un identificador persistido. `GET /api/expedientes/analisis/{id}` devuelve estado y documento actual. El frontend consulta el progreso.
- Al reiniciar el backend, una ejecución que estaba activa queda como `ERROR`; su mismo identificador se puede reintentar con `POST /api/expedientes/analisis/{id}/reintentar`. El reintento usa el texto extraído persistido y salta documentos cuyo hash ya fue analizado. El reintento es manual desde el historial; el backend no lo reanuda automáticamente.
- En las pruebas del servicio, un estado JDBC compartido entre dos instancias del servicio simuló el reinicio: dos documentos iniciales hicieron dos llamadas; la segunda ejecución, con el mismo ID Drive y nombre cambiado, hizo cero. Otra secuencia hizo tres llamadas para dos documentos modificados y uno nuevo; el documento estable y el omitido no llegaron al proveedor. Esta evidencia es una prueba automatizada con proveedor simulado y estado JDBC falso, no una llamada real a Groq ni una prueba de reinicio con PostgreSQL.
- Si un número de licitación o contrato coincide con un registro oficial, la propuesta guarda el vínculo y las diferencias con valores, evidencia y decisiones pendientes. La confirmación llama `editarLicitacion` o `editarContrato` dentro de la transacción de confirmación; una coincidencia sin cambios se marca confirmada sin crear duplicado. `expediente_cambio_campo` registra valores y decisiones, y `GET /api/expedientes/propuestas/{id}/historial-cambios` los expone al propietario.

## Consolidación documental por proceso (V20–V21)

- V20 agrega `expediente_proceso`, `expediente_proceso_documento` y `expediente_asociacion_manual`; también distingue fuentes internas (`es_consolidada=false`) de propuestas revisables (`es_consolidada=true`). V21 permite relaciones documentales pendientes sin proceso, clasifica `SIN_PROPUESTA` y `ERROR`, y permite más de una relación proceso/documento. No modifica migraciones previas.
- La consolidación agrupa solo por `numeroLicitacionId` explícito con cita textual validada. Los contratos pueden compartir ese identificador con la licitación; sin él, un `numeroContrato` explícito con evidencia identifica un proceso contractual. No se agrupa por proveedor, nombre de servicio o unidad.
- Las propuestas reúnen datos de documentos complementarios por proceso y tipo. Valores iguales conservan todas sus citas; diferencias quedan como `CONTRADICTORIA` con alternativas y evidencias; los campos esperados sin dato quedan como `AUSENTE`. Cada cita conserva ID/nombre Drive, fragmento y página validada cuando se informó.
- Todos los documentos de la ejecución se exponen en `GET /api/expedientes/analisis/{id}/documentos`, incluidos los que no produjeron propuesta y los que fallaron. Los procesados sin propuesta quedan como `PENDIENTE_ASOCIACION` + `SIN_PROPUESTA`, con explicación explícita de que no se descartan; los errores quedan como `ERROR_PROCESAMIENTO` + `ERROR`. Los casos con propuesta pero sin identificación suficiente quedan separados como `AMBIGUO`.
- El endpoint `POST /api/expedientes/{id}/documentos/{fileId}/asociar` permite a PersonalDTI asociar un documento a un proceso identificado del mismo expediente; la asociación es idempotente y se aplica en la siguiente ejecución. Si el documento no generó propuestas, queda asociado documentalmente y aparece en los documentos del proceso sin crear campos ficticios.
- En una ejecución incremental, el texto sin cambios no se envía a IA: se copian sus propuestas fuente más recientes y se consolidan junto con documentos nuevos o modificados. Los documentos desaparecidos conservan historial como eliminados; la detección no borra registros oficiales.
- El proveedor sigue desacoplado por `DocumentAiProvider` y el texto se envía por fragmentos secuenciales de hasta 10.000 caracteres. Los fragmentos de un documento aún se analizan de forma independiente; no se mantiene un resumen semántico compartido entre lotes.
- `ProcessConsolidatorTest` cubre fuentes complementarias, dos licitaciones con proveedor común, contradicciones, casos sin asociación probada, asociación manual y vínculo de contrato a licitación. `RfConsolidationPostgresIntegrationTest` usa PostgreSQL real: aplica V1–V21 desde una base vacía, ejecuta el recorrido de asociación y reanálisis con el servicio recreado, comprueba evidencia, revisión anterior, idempotencia y ausencia de llamadas IA para documentos estables. En una segunda base aplica V1–V19, crea datos históricos, aplica V20 y V21 y comprueba que los registros existentes persisten.
- Verificación de esta entrega: backend 347/347 pruebas con las dos bases PostgreSQL 18.6; `ng build` correcto; suite Angular global 172/174, con dos fallos en pruebas preexistentes de `equipamiento-asignado.component.spec.ts`, fuera de RF-CON-01.

## Límites aún pendientes

- Los documentos sin ninguna propuesta de IA todavía no aparecen como proceso ambiguo seleccionable; la asociación manual parte de un documento que sí generó propuesta.
- No se hizo una prueba manual interactiva en Chrome con una cuenta Drive institucional; el recorrido persistente se probó mediante el servicio backend sobre PostgreSQL real y la pantalla se compiló y probó de forma automatizada.
- La asociación manual queda registrada y se usa en una nueva ejecución, pero no dispara automáticamente una consolidación desde el botón.
- El flujo de diferencias requiere evidencia textual validada y revisión humana; el guardado por campo se prueba con las validaciones existentes, pero el ciclo integral de actualización y su historial todavía no tiene una prueba de integración de base de datos.
- Hay pruebas sintéticas para PDF digital, PDF con páginas OCR simuladas, PDF mixto, DOCX y documentos extensos por lotes. No se ha validado un PDF tabular complejo ni una imagen escaneada real con Tesseract en un entorno institucional.
- No se ha probado la respuesta real de Groq ni el recorrido autenticado de Chrome/Insomnia con una cuenta de prueba autorizada.

## Fuentes consultadas el 24-11-2026

- Groq, [límites de inferencia](https://console.groq.com/docs/rate-limits) y [datos/retención](https://console.groq.com/docs/your-data).
- Groq, [modelos con visión](https://console.groq.com/docs/vision) y [salidas estructuradas](https://console.groq.com/docs/structured-outputs).
- Google, [precios y tratamiento del Free Tier de Gemini API](https://ai.google.dev/gemini-api/docs/pricing).
- Ollama, [ejecución local y requisitos generales](https://ollama.com/download).
