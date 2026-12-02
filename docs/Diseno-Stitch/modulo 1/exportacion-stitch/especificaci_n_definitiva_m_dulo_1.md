# Especificación Técnica y de Diseño Definitiva — Módulo 1 (GORE DTI Civic System)
**Plataforma de Gestión DTI — Gobierno Regional de La Araucanía**  
*Módulo 1: Ficha Unificada del Funcionario, Solicitudes Recibidas y Flujo de Autenticación*  
*Versión: 1.0 Definitiva (Cierre de Especificación de Diseño y Frontend)*

---

## 1. Resumen Ejecutivo y Alcance del Módulo 1

El **Módulo 1** consolida la gestión y consulta de los colaboradores del Gobierno Regional de La Araucanía, integrando la trazabilidad de accesos y equipamiento institucional, la recepción y preparación técnica de solicitudes remitidas por el sistema externo Janis, y el flujo de acceso y activación de credenciales institucionales.

### Principios Rectores de Fidelidad Técnica
1. **Separación de Responsabilidades Frontend vs Backend:** La interfaz y los componentes Angular reflejan la información almacenada y las acciones disponibles. La seguridad en frontend (guards, directivas de visualización) controla navegación y experiencia de usuario, pero **no sustituye la autorización, validación y control de acceso del backend**.
2. **Realidad de Persistencia en Solicitudes:** El backend actual recibe y persiste el JSON remitido por Janis en la entidad `solicitud_ficha`. La interfaz modela la homologación técnica, la revisión de perfiles y la vista del resultado (Snapshot), pero **la persistencia de decisiones intermedias (progreso), la aprobación formal y el guardado inmutable de snapshots se documentan como funcionalidades pendientes de implementación** en el backend.
3. **Respeto a la Arquitectura Angular Existente:** Esta especificación no reemplaza ni reescribe la arquitectura actual del proyecto. Se adapta a los servicios, modelos, enrutamiento y estructura modular ya construidos, evitando duplicaciones.
4. **Claridad sobre Elementos Demostrativos:** Toda funcionalidad, dato o indicador que sirva como apoyo visual en el prototipo y no cuente con un servicio de soporte directo se declara expresamente como demostrativo.

---

## 2. Inventario Definitivo de Rutas y Pantallas (8 Pantallas)

| # | Ruta Angular | Título de Pantalla | Tipo de Shell / Layout | Perfil Permitido | Propósito Funcional |
|---|---|---|---|---|---|
| 1 | `/login` | **Inicio de Sesión** | Público Institucional (Centrado) | No autenticado | Ingreso a la plataforma mediante identificador institucional y contraseña. |
| 2 | `/crear-password` | **Crear Contraseña** | Público Institucional (Centrado) | Credencial provisoria / 1er ingreso | Activación y definición de clave institucional con criterios de robustez recomendados. |
| 3 | `/funcionarios` | **Directorio de Funcionarios** | App Shell (TopBar + Sidebar) | `PersonalDTI`, `Practicante` | Búsqueda, filtrado por división y listado paginado del personal del GORE. |
| 4 | `/funcionarios/:id` | **Ficha del Funcionario - Detalle Unificado** | App Shell (TopBar + Sidebar) | `PersonalDTI` (edita accesos), `Practicante` (solo lectura) | Vista detallada en 3 pestañas: Datos Generales, Accesos Institucionales y Equipamiento. |
| 5 | `/funcionarios/:id/accesos/historial` | **Historial de Accesos Institucionales** | App Shell (TopBar + Sidebar) | Exclusivo `PersonalDTI` | Auditoría cronológica de modificaciones de perfiles, diferenciando edición directa vs solicitud formal. |
| 6 | `/funcionarios/:id/activos/historial` | **Historial de Activos y Equipamiento** | App Shell (TopBar + Sidebar) | Exclusivo `PersonalDTI` | Trazabilidad histórica de equipamiento asignado y devuelto con actas y series. |
| 7 | `/solicitudes` | **Bandeja de Solicitudes Recibidas** | App Shell (TopBar + Sidebar) | Exclusivo `PersonalDTI` | Control y filtrado de solicitudes remitidas por Janis (`Habilitación`, `Modificación`, `Deshabilitación`). |
| 8 | `/solicitudes/:id` | **Detalle y Preparación de Solicitud** | App Shell (TopBar + Sidebar) | Exclusivo `PersonalDTI` | Comparativa de datos crudos de Janis vs decisiones DTI, modal JSON y vista demostrativa de Snapshot. |

---

## 3. Matriz de Roles, Seguridad y Permisos

### 3.1. Diferenciación de Responsabilidades
* **Frontend (Angular):** Los `CanActivateFn` (o `RoleGuard`) y directivas estructurales (`*appHasRole`) gestionan la navegación, ocultan opciones en el menú lateral y deshabilitan botones de acción para prevenir estados de error en la experiencia del usuario.
* **Backend (API REST / NestJS / Spring / Express):** Cada endpoint valida de forma obligatoria el token JWT, los claims de rol y los permisos específicos del recurso. Si un usuario intenta enviar una petición a una ruta restringida saltándose la interfaz, el backend responderá con el código HTTP correspondiente (`401 Unauthorized` o `403 Forbidden`).

### 3.2. Matriz de Capacidades por Perfil

| Pantalla / Funcionalidad | Rol `PersonalDTI` | Rol `Practicante` | Comportamiento en Frontend para Practicante | Comportamiento en Backend |
|---|---|---|---|---|
| **Directorio de Funcionarios** | Consulta y búsqueda | Consulta y búsqueda | Acceso completo a la tabla y filtros. | Permite `GET /funcionarios`. |
| **Ficha: Datos Generales** | Consulta | Consulta | Solo lectura (sin opciones de edición). | Permite `GET /funcionarios/:id`. |
| **Ficha: Accesos Institucionales** | Consulta y Edición | Solo lectura | Oculta botones "Editar accesos" y switches de activación. | Valida rol en `PUT/PATCH /funcionarios/:id/accesos`. |
| **Ficha: Equipamiento** | Consulta de inventario | Consulta de inventario | Solo lectura (no existe asignación/devolución). | Permite `GET /funcionarios/:id/activos`. |
| **Historial de Accesos** | Acceso total | **Sin acceso** | Enlace oculto; acceso directo por URL redirige a `/funcionarios`. | Retorna `403 Forbidden` en endpoint de auditoría. |
| **Historial de Activos** | Acceso total | **Sin acceso** | Enlace oculto; acceso directo por URL redirige a `/funcionarios`. | Retorna `403 Forbidden` en endpoint de auditoría. |
| **Bandeja de Solicitudes** | Gestión y preparación | **Sin acceso** | Opción oculta del Sidebar; ruta protegida por guard. | Retorna `403 Forbidden` en endpoints de solicitudes. |
| **Detalle de Solicitud** | Revisión y preparación | **Sin acceso** | Ruta protegida por guard. | Retorna `403 Forbidden`. |

---

## 4. Estado de Implementación: Existente, Demostrativo y Pendiente

Para garantizar una integración transparente con el equipo de desarrollo, se categoriza rigurosamente cada elemento del Módulo 1:

### A. Funcionalidades Existentes (Respaldadas por el Sistema Actual)
1. **Almacenamiento de Solicitudes Janis:** Recepción y persistencia del payload JSON estructurado en la tabla/entidad `solicitud_ficha`.
2. **Listado de Funcionarios:** Consulta básica del directorio institucional con filtros por texto y unidad.
3. **Ficha de Consulta:** Despliegue de datos de identificación del funcionario, unidades organizacionales y cuentas institucionales registradas.
4. **Mecanismo de Autenticación Base:** Inicio de sesión mediante credencial institucional y validación de contraseña.

### B. Elementos Demostrativos (Modelados en la Interfaz para Prototipado y Validación Visual)
1. **Conmutador de Perfil Demostrativo:** Selector en cabecera (`PersonalDTI` vs `Practicante`) para verificar la adaptación de permisos sin requerir cambio de sesión real.
2. **Badge de Solicitudes Pendientes (14):** Indicador visual en la navegación lateral que simula la carga de trabajo pendiente del operador.
3. **Propuesta de Correo (`@gorearaucania.cl`):** Algoritmo de frontend que sugiere alias a partir de nombres y apellidos homologados (no conectado a Google Admin).
4. **Datos de Auditoría en Historiales:** Registros de ejemplo que ilustran la distinción visual entre *Edición directa* vs *Solicitud formal*, y *Asignación* vs *Devolución*.
5. **Indicador de Robustez en Contraseña:** Evaluación de complejidad ejecutada en el cliente mediante expresiones regulares para guiar al usuario.

### C. Funcionalidades Pendientes de Implementación (Requieren Desarrollo Backend Futuro)
1. **Persistencia de Decisiones DTI (Guardado de Progreso):** Creación del modelo y endpoint para guardar el borrador de homologaciones y decisiones tomadas en una solicitud sin cerrarla.
2. **Flujo de Aprobación Formal y Consolidación:** Lógica de backend para transicionar el estado de la solicitud de `En Proceso` a `Procesada` o `Rechazado`, actualizando los registros institucionales correspondientes.
3. **Persistencia de Snapshot Inmutable:** Tabla o campo JSON que almacene la fotografía exacta de cómo quedó resuelta la solicitud al momento del cierre (datos Janis originales vs decisiones DTI finales).
4. **Validaciones Externas Automatizadas:** Integraciones con Registro Civil, consola de Google Workspace o LDAP para alta automática (actualmente no contempladas en el alcance).

---

## 5. Sistema Visual y Tokens de Diseño (`GORE DTI Civic System`)

El sistema visual responde a criterios de **sobriedad institucional, alta legibilidad y jerarquía cívica**, utilizando Tailwind CSS sobre tokens estandarizados:

### 5.1. Paleta de Colores
* **Primario Institucional:** `#0F294A` (`bg-slate-900` / Navy Cívico) — Encabezados, App Shell, barras superiores y títulos de máxima jerarquía.
* **Cobalto Interactivo / Acción:** `#1D5BD8` (`bg-blue-600` / Primario Interactivo) — Botones de acción principal, pestañas activas, enlaces y foco accesible.
* **Cobalto Hover / Activo:** `#1748A8` (`bg-blue-700`) — Estados de interacción.
* **Fondo Superficie Cívica:** `#F8F9FF` (`bg-slate-50` / Superficie General) — Fondo global de la aplicación.
* **Contenedores y Tarjetas:** `#FFFFFF` (`bg-white`) con borde perimetral `#E2E8F0` (`border-slate-200`) y sombra sutil `shadow-sm`.
* **Semántica de Estados:**
  * **Éxito / Procesada:** Fondo `#ECFDF5`, texto `#059669`, borde `#A7F3D0`.
  * **Pendiente / Atención:** Fondo `#FFFBEB`, texto `#D97706`, borde `#FDE68A`.
  * **En Proceso DTI:** Fondo `#EFF6FF`, texto `#1D5BD8`, borde `#BFDBFE`.
  * **Rechazado / Error:** Fondo `#FEF2F2`, texto `#DC2626`, borde `#FECACA`.

### 5.2. Tipografía y Escala
* **Fuente Primaria:** `Plus Jakarta Sans`, sans-serif (pesos 400, 500, 600, 700).
* **Monoespaciada:** `ui-monospace`, `SFMono-Regular`, `Consolas`, monospace (para RUTs, códigos `SOL-2024-xxxx`, códigos Methasys `MET-xxxx` y payload JSON).
* **Escala Tipográfica:**
  * `H1` (Títulos de página): `text-2xl font-bold tracking-tight text-slate-900`
  * `H2` (Títulos de sección): `text-lg font-semibold text-slate-800`
  * `Body`: `text-sm font-normal text-slate-700`
  * `Caption / Labels`: `text-xs font-medium text-slate-500 uppercase tracking-wider`

---

## 6. Arquitectura Frontend Angular (Adaptación sin Reemplazo)

Para respetar el código y la arquitectura ya desarrollada en el proyecto Angular, la integración del diseño visual se efectúa respetando la estructura existente de módulos o standalone components:

### 6.1. Estructura de Directorios Recomendada (No Invasiva)
```text
src/app/
├── core/                         # Ya existente: Auth, interceptores, guards de navegación
│   ├── guards/
│   │   ├── auth.guard.ts         # Protección de autenticación
│   │   └── role.guard.ts         # Protección por rol (PersonalDTI vs Practicante)
│   └── services/
│       └── auth.service.ts       # Gestión de credenciales y roles
│
├── shared/                       # Ya existente: Componentes visuales transversales
│   ├── components/
│   │   ├── button/               # Botones primarios, secundarios, peligro
│   │   ├── badge/                # Indicadores de estado semánticos
│   │   ├── pagination/           # Paginador institucional
│   │   ├── modal/                # Base para diálogos accesibles
│   │   └── data-table/           # Tablas con cabeceras estilizadas
│   └── pipes/
│       ├── format-rut.pipe.ts    # Formateo visual de RUT (00.000.000-0)
│       └── text-highlight.pipe.ts
│
└── features/                     # Módulos o carpetas de funcionalidad
    ├── auth/                     # Flujo público
    │   ├── login/                # LoginComponent (/login)
    │   └── crear-password/       # CrearPasswordComponent (/crear-password)
    │
    ├── funcionarios/             # Módulo de colaboradores
    │   ├── directorio/           # DirectorioFuncionariosComponent (/funcionarios)
    │   ├── ficha/                # FichaFuncionarioComponent (/funcionarios/:id)
    │   │   ├── tab-datos/        # Subvista Datos Generales
    │   │   ├── tab-accesos/      # Subvista Accesos Institucionales
    │   │   └── tab-activos/      # Subvista Equipamiento Asignado
    │   ├── historial-accesos/    # HistorialAccesosComponent (/funcionarios/:id/accesos/historial)
    │   └── historial-activos/    # HistorialActivosComponent (/funcionarios/:id/activos/historial)
    │
    └── solicitudes/              # Módulo de solicitudes Janis
        ├── bandeja/              # BandejaSolicitudesComponent (/solicitudes)
        └── detalle/              # DetalleSolicitudComponent (/solicitudes/:id)
            ├── components/
            │   ├── modal-json/   # Modal visor de JSON Janis
            │   └── snapshot/     # Vista demostrativa de resultado (Snapshot)
            └── services/         # Servicios de consulta de solicitudes
```

### 6.2. Directrices de Implementación Frontend
1. **No Duplicar Interfaces:** Reutilizar los modelos ya definidos para `Funcionario`, `Acceso`, `Activo` y `SolicitudFicha`.
2. **Transformación Visual vía Pipes:** No mutar los objetos del backend para alterar mayúsculas o tildes; utilizar pipes de formato (`uppercase`, `rutFormat`, etc.) en el template.
3. **Manejo de Errores HTTP:**
   * `403 Forbidden` capturado por interceptor global: muestra toast informativo y redirige al dashboard.
   * `404 Not Found` en ficha o solicitud: presenta un estado vacío limpio con botón de retorno.

---

## 7. Detalle de Componentes y Comportamiento de las 8 Pantallas

### 7.1. `/login` — Inicio de Sesión
* **Layout:** Centrado institucional con tarjeta elevada, sin barra lateral ni menús de operador.
* **Campos:** Identificador institucional (usuario o credencial autorizada) y Contraseña institucional.
* **Interacciones:** Alternancia de visualización de contraseña mediante botón interactivo de ojo; validación al enviar.
* **Estados:** Alerta contextual superior cuando las credenciales no son reconocidas o el usuario no está activo.

### 7.2. `/crear-password` — Crear Contraseña
* **Layout:** Centrado institucional coordinado con `/login`.
* **Identificación del Usuario:** Tarjeta superior informativa con el nombre y RUT del funcionario que está configurando su clave.
* **Campos:** *Nueva contraseña* y *Confirmar nueva contraseña*, ambos con alternancia de visibilidad independiente.
* **Reglas:** Checklist informativo de criterios de robustez recomendados (longitud, caracteres especiales, números) y medidor dinámico en cliente.
* **Navegación:** Botón primario de envío y enlace de retorno seguro a `/login`.

### 7.3. `/funcionarios` — Directorio de Funcionarios
* **Layout:** App Shell persistente (TopBar oscura `#0F294A` + Sidebar clara `#F8F9FF`).
* **Header Operativo:** Búsqueda rápida por nombre/RUT y selector de división/departamento.
* **Tabla Principal:** Columnas: *Funcionario (Nombre y Correo)*, *RUT*, *División / Unidad*, *Cargo Methasys*, *Estado*, *Acciones*.
* **Permisos:** Visible para `PersonalDTI` y `Practicante`.

### 7.4. `/funcionarios/:id` — Ficha del Funcionario (Detalle Unificado)
* **Cabecera de Ficha:** Resumen del funcionario, avatar, badges de estado y selector de rol de prueba (`PersonalDTI` / `Practicante`).
* **Pestaña 1 (Datos Generales):** Información personal, dependencia jerárquica y cuentas corporativas (Google Workspace, red local).
* **Pestaña 2 (Accesos Institucionales):** Plataformas activas (Methasys, SIGFE, FirmaGob, Transparencia), roles y perfiles asignados. Enlace directo al historial de accesos (solo `PersonalDTI`).
* **Pestaña 3 (Equipamiento Asignado):** Dispositivos asignados (notebooks, monitores, periféricos) con números de serie y fechas de entrega. Enlace al historial de activos (solo `PersonalDTI`).

### 7.5. `/funcionarios/:id/accesos/historial` — Historial de Accesos
* **Estructura:** Línea de tiempo cronológica inversa de eventos de seguridad.
* **Diferenciación Visual de Origen:**
  * Badge Azul/Cobalto para eventos originados por **Aprobación de Solicitud Formal**.
  * Badge Ámbar/Slate para eventos originados por **Edición Directa por Operador DTI**.
* **Detalle del Evento:** Operador responsable, plataforma, perfil modificado y justificación.

### 7.6. `/funcionarios/:id/activos/historial` — Historial de Activos y Equipamiento
* **Estructura:** Línea de tiempo cronológica de movimientos de inventario de hardware.
* **Diferenciación Visual de Movimiento:**
  * Badge Verde para **Asignación de Activo** (con número de acta y serie).
  * Badge Slate/Neutral para **Devolución de Activo** (con motivo y fecha de recepción).
* **Detalle del Evento:** Tipo de hardware, modelo, número de serie y técnico receptor.

### 7.7. `/solicitudes` — Bandeja de Solicitudes Recibidas
* **Métricas Superiores:** Tarjetas sobrias con totales: *Total Recibidas*, *Pendientes*, *En Proceso DTI* y *Procesadas*.
* **Barra de Herramientas:** Buscador por código (`SOL-2024-xxxx`) o nombre, selector por tipo (*Habilitación*, *Modificación*, *Deshabilitación*) y filtro de estado.
* **Tabla de Solicitudes:** Refleja la realidad de los datos crudos recibidos (admite funcionarios con "Sin RUT informado" o nombres no homologados).
* **Acciones:** Botón directo **«Preparar solicitud»** para navegar a `/solicitudes/:id`.

### 7.8. `/solicitudes/:id` — Detalle y Preparación de Solicitud
* **Cabecera Contextual:** Identificador formal (`SOL-2024-xxxx`), estado actual y botones de acción (**«Ver JSON Janis»**, **«Guardar borrador»**, **«Aprobar y guardar»**).
* **Panel Izquierdo (Identidad y Homologación):** Contraste explícito entre los datos crudos recibidos desde Janis y la propuesta de homologación formal DTI (RUT, nombre oficial, sugerencia de correo, cargo del catálogo GORE).
* **Panel Derecho (Recursos y Perfiles):** Secciones para resolución de Sistemas Institucionales (Methasys, SIGFE, FirmaGob), Grupos de Correo y Carpetas Compartidas de Google Drive.
* **Componentes Auxiliares:**
  * **Modal JSON Janis:** Inspección del payload inalterado tal como ingresó a la base de datos, con formato monoespaciado y botón de copiado.
  * **Vista Snapshot (Demostrativa):** Conmutador en cabecera para visualizar cómo se despliega una solicitud una vez finalizada (Bloque 1: Datos Janis, Bloque 2: Decisiones DTI, Bloque 3: Resultado de cierre).

---

## 8. Consideraciones para la Entrega y Cierre del Módulo 1

1. **Alineación Total de Pantallas:** Todas las pantallas han sido armonizadas bajo la tipografía `Plus Jakarta Sans`, radios de curvatura consistentes (`0.5rem` / `rounded-lg`) y la paleta institucional cívica.
2. **Sin Dependencias de Servicios Inexistentes:** Los formularios y selectores están preparados para enlazarse con los servicios actuales de Angular, sin asumir endpoints no documentados.
3. **Cierre de Especificación:** Con este documento, la definición técnica y de diseño del Módulo 1 queda formalmente consolidada para dar paso a la revisión visual integral por parte del usuario.
