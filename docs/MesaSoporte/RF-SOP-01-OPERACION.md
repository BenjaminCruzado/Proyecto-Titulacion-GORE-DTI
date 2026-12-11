# RF-SOP-01 — operación y corte controlado

## Configuración local

La ingesta automática permanece deshabilitada por defecto. Antes de probarla, autoriza la cuenta Gmail de Soporte en el backend local por el flujo OAuth existente y confirma `GET /api/support/gmail/status`. Las credenciales OAuth, el refresh token y la clave AES no se guardan en este documento ni en Git.

Configura en el entorno del proceso Spring Boot:

```text
SUPPORT_GMAIL_ENABLED=true
SUPPORT_GMAIL_INGESTION_ENABLED=false
SUPPORT_GMAIL_OWN_ADDRESSES=<cuenta del backend>,<identidad histórica Apps Script verificada>
SUPPORT_GMAIL_GROUP_ADDRESS=soporte@gorearaucania.cl
```

No actives `SUPPORT_GMAIL_INGESTION_ENABLED` mientras Apps Script siga procesando la bandeja. Usa un PostgreSQL efímero/aislado para las pruebas de desarrollo. Flyway aplica V46 cuando se inicia Spring Boot, por lo que no apuntes el backend local a una base compartida sin autorización y respaldo de la conciliación.

## Reconciliar Apps Script

Prepara un manifiesto a partir de la hoja técnica de metadatos Gmail y del historial de tickets. Para cada correo previamente procesado, incluye el Gmail Message ID, su Thread ID (si no está disponible, el backend lo consulta con Gmail API) y el código TK histórico cuando pueda determinarse inequívocamente. No edites ni ejecutes Apps Script para preparar el archivo.

Primero envía una simulación, autenticado como PersonalDTI y con token CSRF:

```http
POST /api/support/tickets/ingestion/reconciliation
Content-Type: application/json

{"apply":false,"messages":[
  {"gmailMessageId":"ID_GMAIL","gmailThreadId":"ID_HILO","ticketCode":"TK260701"}
]}
```

Revisa el resumen devuelto. La aplicación de la misma lista usa `"apply":true`; se guardan IDs históricos como ignorados/suprimidos y se actualiza el máximo del contador por cada código mensual válido. El endpoint acepta hasta 5.000 IDs por petición y procesa la aplicación en fragmentos idempotentes. Los hilos sin ticket PostgreSQL asociado quedan suprimidos frente a la creación automática para que un mensaje antiguo no origine otro ticket.

Si varias entradas del mismo hilo proponen asociaciones distintas, no debe aplicarse el manifiesto hasta resolver la discrepancia. Los códigos del manifiesto se deben comparar con los tickets de PostgreSQL; la secuencia conserva el máximo tanto de la base como de los códigos históricos suministrados.

## Activación

1. Mantén `SUPPORT_GMAIL_INGESTION_ENABLED=false` durante la preparación y las pruebas aisladas.
2. Verifica `GET /api/support/tickets/ingestion/status`, los conteos de la simulación y la aplicación de la conciliación en la base aislada.
3. Para el corte productivo, pausa Apps Script y confirma que dejó de procesar correos antes de iniciar el escritor backend.
4. Habilita el scheduler solo en el entorno objetivo después de la conciliación y con el listado explícito de direcciones propias verificado.
5. Para revertir, deshabilita primero el scheduler backend; solo después se puede reanudar Apps Script.

El scheduler nunca cambia etiquetas, estados de lectura ni elimina mensajes Gmail. Procesa solamente mensajes individuales que aún tengan `MesaSoporte/Pendiente`; el Thread ID se usa para asociar la conversación, no para importar mensajes históricos no etiquetados.

## API del módulo

- `GET /api/support/tickets?page=0&size=20&q=&estado=`: listado y filtros.
- `GET /api/support/tickets/{id}`: datos del ticket y conversaciones Gmail asociadas.
- `GET /api/support/tickets/{id}/messages?page=0&size=50`: mensajes cronológicos con cuerpo completo.
- `GET /api/support/tickets/ingestion/status`: configuración operacional resumida, sin secretos.
- `POST /api/support/tickets/ingestion/reconciliation`: previsualizar o aplicar el manifiesto Apps Script.

Los endpoints de tickets requieren PersonalDTI. Las operaciones POST mantienen CSRF habilitado. El listado y el detalle Angular están en `/mesa-soporte` y `/mesa-soporte/tickets/:id`.
