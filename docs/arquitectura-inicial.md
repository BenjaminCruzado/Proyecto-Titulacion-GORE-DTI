# Arquitectura inicial

## Backend
Paquete raíz: cl.gorearaucania.dti. config/ aloja configuración transversal; common/ componentes compartidos cuando sean necesarios; security/ queda reservado para autenticación y autorización. modules/ contiene funcionario, activo, contrato, solicitud e induccion, cada uno con controller, dto, entity, repository y service.

La autenticación definitiva dependerá de los mecanismos institucionales que se definan. No se presume JWT ni proveedor de identidad.

## Frontend
Se conserva el estilo standalone predeterminado por Angular CLI. core/ reserva guards, interceptors y servicios transversales; shared/ componentes y modelos comunes; layout/ composición visual; features/ dominios funcionales. No se agregan pantallas ni servicios simulados.

## Base de datos y secretos
Se conserva database/ íntegra. Compose obtiene GORE_DTI_APP_PASSWORD del archivo .env local fuera de OneDrive; Spring lee la variable de entorno del proceso. No se guardan contraseñas en el repositorio. Hibernate usa ddl-auto: none. No se incorporan Flyway ni Liquibase porque aún no hay un modelo acordado.

En PowerShell, define la variable solo en la sesión actual sustituyendo el marcador localmente:

    $env:GORE_DTI_APP_PASSWORD = '<valor configurado localmente>'

No pegues el valor en la documentación ni en un archivo versionado.

## Inicio
- Base: docker compose -f database/compose.yaml up -d desde la raíz. No uses down -v; conserva gore_dti_postgres_data.
- Backend: mvn -f backend/pom.xml spring-boot:run con la variable disponible.
- Frontend: npm install y npm start dentro de frontend/.

## Pendiente
Definir requisitos y permisos institucionales, contratos y validaciones API, modelo relacional, autenticación, funcionalidades, migraciones, pruebas y despliegue.
