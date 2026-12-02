# Configuración local de Google Drive OAuth

La integración Drive utiliza credenciales separadas de Gmail. No agregues valores reales a archivos versionados.

## Variables requeridas

- `GOOGLE_DRIVE_CLIENT_ID` y `GOOGLE_DRIVE_CLIENT_SECRET`: cliente OAuth web existente, en `database/.env.google-drive` (archivo ignorado por Git).
- `GOOGLE_DRIVE_REDIRECT_URI`: callback acorde a la modalidad. El perfil local usa `http://localhost:4200/api/integraciones/google-drive/callback`; Compose completo usa `http://localhost:8081/api/integraciones/google-drive/callback`.
- `GOOGLE_DRIVE_ROOT_FOLDER_ID`: ID institucional configurado por defecto como `1CrpjSBSaWqByXoX5nWNDhNEek3jENpPB`.
- `GOOGLE_DRIVE_TOKEN_ENCRYPTION_KEY`: clave Base64 de exactamente 32 bytes para AES-256-GCM. Mantenerla fuera de Git y respaldarla de forma segura: perderla hace ilegibles los refresh tokens persistidos.

Genera la clave una vez con Java 21 y guárdala en el archivo local ignorado `database/.env.google-drive` como `GOOGLE_DRIVE_TOKEN_ENCRYPTION_KEY=<salida>`:

```powershell
jshell
```

En JShell:

```java
System.out.println(java.util.Base64.getEncoder().encodeToString(java.security.SecureRandom.getInstanceStrong().generateSeed(32)));
/exit
```

No regeneres la clave mientras existan credenciales cifradas. Para el backend arrancado con `docker compose run`, se carga el mismo `env_file` que en Compose completo. En ejecución directa de Spring, exporta las variables al entorno del proceso.

El callback debe estar autorizado exactamente en el cliente OAuth de Google Cloud. El callback de desarrollo vuelve al backend mediante el proxy Angular de `localhost:4200`; en Compose, Nginx de `localhost:8081` proxifica al servicio `backend:8080`.

## OCR local con Tesseract

El backend Docker instala Tesseract y el modelo de español (`spa`) en su imagen de ejecución. No se envían documentos a servicios externos. Si Spring Boot se ejecuta directamente en Windows, instala Tesseract 5 desde [los instaladores de UB Mannheim](https://github.com/UB-Mannheim/tesseract/wiki), selecciona los datos de idioma español y agrega `C:\Program Files\Tesseract-OCR` a `PATH`. Si lo instalas en otra ubicación, define `GOOGLE_DRIVE_OCR_EXECUTABLE` con la ruta completa a `tesseract.exe`. Verifica en PowerShell:

```powershell
tesseract --version
tesseract --list-langs
```

La lista debe incluir `spa`. Instala el paquete/dato de idioma español junto con Tesseract si no aparece. Configuración opcional para OCR:

Si ejecutas el backend dentro de Docker, no instales el binario de Windows: el contenedor ya incorpora el ejecutable Linux y el modelo `spa`. La instalación de Windows solo se requiere al ejecutar Spring Boot directamente en Windows.

- `GOOGLE_DRIVE_OCR_LANGUAGE=spa` (o `spa+eng`).
- `GOOGLE_DRIVE_OCR_DPI=250` (se limita a 100–400 DPI).
- `GOOGLE_DRIVE_OCR_PAGE_TIMEOUT_MILLIS=12000`.
- `GOOGLE_DRIVE_OCR_MAX_PAGES=200`.
- `GOOGLE_DRIVE_OCR_MIN_PAGE_TEXT_CHARS=20`.
- `GOOGLE_DRIVE_OCR_MAX_IMAGE_PIXELS=25000000`.

Los PDF se extraen página a página: PDFBox conserva el texto digital y solo se renderizan las páginas con texto insuficiente. PNG y JPG se validan por contenido y dimensiones antes de invocar Tesseract. El resultado marca el origen `DIGITAL` u `OCR` por página; una página OCR fallida no descarta el texto de las demás. El binario local de Tesseract debe estar disponible también en el contenedor donde se ejecute Spring Boot.
