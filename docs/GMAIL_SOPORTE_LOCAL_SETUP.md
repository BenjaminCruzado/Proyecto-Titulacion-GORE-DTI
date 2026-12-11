# Gmail API para Soporte (prueba local)

Esta integración es independiente de `GmailApiService` y de Google Drive. Solo se habilita cuando `SUPPORT_GMAIL_ENABLED=true`. El token de renovación se cifra con AES-256-GCM y se guarda en `support_gmail_oauth_credential`; no agregues credenciales reales a archivos versionados.

## Google Cloud Console

1. Usa el proyecto Google Cloud y el cliente OAuth dedicado de Gmail Soporte que ya utiliza el backend; no crees ni reemplaces el cliente.
2. Confirma que Gmail API está habilitada y que la pantalla de consentimiento permite a la cuenta institucional. Si el tipo de usuario es externo y la app está en Testing, la cuenta debe estar agregada como usuario de prueba.
3. Conserva las credenciales y redirect URI existentes. Para ejecución local directa el callback es `http://localhost:8080/api/support/gmail/callback`.
4. Los scopes solicitados por backend son `gmail.readonly`, `gmail.send` y `gmail.modify`. El último ya debe estar habilitado en el cliente OAuth existente. No habilites delegación de dominio.

Google Workspace puede bloquear el OAuth o exigir aprobación administrativa. No solicites delegación de dominio para esta prueba individual.

## Sincronización de etiquetas Mesa de Soporte (V53)

La sincronización está separada de la ingesta y de las notificaciones, y permanece **deshabilitada** salvo que se configure explícitamente `SUPPORT_GMAIL_LABEL_SYNC_ENABLED=true`. Compose y `application.yml` usan `false` como valor predeterminado. No habilites el indicador hasta completar los pasos siguientes en una base de desarrollo aislada.

1. En Gmail, crea manualmente estas cuatro etiquetas con estos nombres exactos: `MesaSoporte/Pendiente`, `MesaSoporte/Procesado`, `MesaSoporte/Resuelto` y `MesaSoporte/Descartado`. La API no crea etiquetas.
2. Google Cloud ya debe tener aprobado `https://www.googleapis.com/auth/gmail.modify` para el cliente OAuth existente. No crees otro cliente ni cambies callback, buzón, secreto o clave de cifrado.
3. Con `SUPPORT_GMAIL_ENABLED=true`, inicia sesión como PersonalDTI y abre `GET /api/support/gmail/connect` en el navegador. Autoriza la misma cuenta de `SUPPORT_GMAIL_MAILBOX` y acepta los permisos solicitados. El callback verifica state, buzón y que Google concedió `gmail.modify`; si Google no concede el alcance o no entrega un refresh token utilizable, conserva la credencial cifrada existente y no activa la sincronización.
4. Comprueba `GET /api/support/gmail/status`. El callback solo guarda la credencial después de verificar el alcance ampliado. Si Google no entrega un refresh token nuevo, revisa los consentimientos de la cuenta y vuelve a ejecutar `/api/support/gmail/connect`; no borres credenciales directamente de PostgreSQL.
5. Revisa en el entorno local `GET /api/support/tickets/ingestion/label-sync` para observar la fase de reconciliación, progreso, errores y conteos de cola. La primera reconciliación se ejecuta en lotes en segundo plano y solo consulta mensajes entrantes procesados que ya están asociados a tickets en PostgreSQL; no barre el buzón.
6. En `GET /api/support/tickets/ingestion/review` y en la sección **Correos por revisar** de Mesa de Soporte puedes revisar errores y conversaciones históricas. Cada decisión manual queda en el historial de revisión. El cuerpo se presenta como texto escapado.
7. Habilita `SUPPORT_GMAIL_LABEL_SYNC_ENABLED=true` solo en el entorno de prueba ya preparado. Reinicia/recrea únicamente el backend para cargar el valor. En producción debe permanecer apagada hasta conciliar Apps Script y aprobar el corte.

Una transición actualiza en PostgreSQL el ticket y la etiqueta deseada por mensaje, en la misma transacción. La cola lleva generaciones y leases; si el estado cambia mientras Gmail está fuera de servicio o una petición antigua está en vuelo, el trabajador vuelve a aplicar el destino más reciente. Solo modifica los cuatro IDs de etiquetas de Soporte para cada mensaje entrante elegible, preservando INBOX, SPAM y etiquetas ajenas. Mensajes salientes nunca se encolan.

La etiqueta correspondiente es `MesaSoporte/Procesado` para Nuevo y En Progreso, `MesaSoporte/Resuelto` para Resuelto y `MesaSoporte/Descartado` para Descartado. Un correo ignorado pierde las etiquetas de Soporte, pero no recibe Descartado. Mensajes fallidos y pendientes de revisión conservan Pendiente mientras esperan reintento o decisión.

## Variables locales

Define estas variables en el entorno del proceso Spring Boot, sin guardarlas en Git:

- `SUPPORT_GMAIL_ENABLED=true`
- `SUPPORT_GMAIL_CLIENT_ID` y `SUPPORT_GMAIL_CLIENT_SECRET`: cliente OAuth creado para esta integración.
- `SUPPORT_GMAIL_REDIRECT_URI`: debe coincidir con el URI registrado en Google Cloud.
- `SUPPORT_GMAIL_MAILBOX`: correo institucional exacto que se conectará.
- `SUPPORT_GMAIL_TOKEN_ENCRYPTION_KEY`: clave Base64 de 32 bytes, exclusiva de Soporte.

Para generar una clave con Java 21:

```powershell
jshell
```

```java
System.out.println(java.util.Base64.getEncoder().encodeToString(java.security.SecureRandom.getInstanceStrong().generateSeed(32)));
```

La migración `V45__create_support_gmail_oauth_credential.sql` debe aplicarse únicamente a la base local de desarrollo antes de autorizar. No ejecutes migraciones en bases compartidas o de producción como parte de esta guía.

## Autorizar y probar

Inicia sesión en la aplicación con un usuario PersonalDTI y visita `GET /api/support/gmail/connect`. Google mostrará la cuenta; acepta los permisos con la cuenta configurada en `SUPPORT_GMAIL_MAILBOX`. El callback confirma la autorización, y `GET /api/support/gmail/status` permite comprobar el estado.

Luego prueba `GET /api/support/gmail/messages?limit=5` (máximo 20 mensajes recibidos en Inbox). Para un envío individual, realiza `POST /api/support/gmail/send` con CSRF válido:

```json
{"recipient":"destino@example.org","subject":"Prueba Gmail API","body":"Mensaje de prueba."}
```

La API no marca, modifica ni elimina mensajes recibidos. No registra cuerpos, tokens ni secretos en logs. El estado OAuth temporal vive en memoria; reiniciar el backend durante la autorización requiere iniciar el flujo otra vez.
