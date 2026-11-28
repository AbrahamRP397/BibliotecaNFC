# LibroNFC

Aplicación Android nativa en Kotlin para consultar el catálogo de la biblioteca y gestionar préstamos y devoluciones con etiquetas NFC. Incluye perfiles separados para alumnos y administración, una API Spring Boot conectada a MySQL en Railway, portadas compartidas entre dispositivos, recordatorios locales y una función de recomendación llamada **Lectura Sorpresa**.

## Estructura del proyecto

- `app/src/main/java/.../data`: acceso local con Room y comunicación con la API mediante Retrofit/Gson.
- `app/src/main/java/.../presentation`: estado de interfaz, operaciones y lógica de presentación.
- `app/src/main/java/.../ui`: pantallas Compose, componentes y navegación por rol.
- `backend/src/main/java/.../controller`: endpoints HTTP.
- `backend/src/main/java/.../dto`: datos de entrada y salida de la API.
- `backend/src/main/java/.../service`: reglas de negocio.
- `backend/src/main/java/.../repository`: consultas y persistencia JDBC.
- `backend/src/main/java/.../config`: seguridad y configuración.
- `backend/src/main/resources/db/migration`: migraciones versionadas de Flyway.

## Perfiles y funciones

**Alumno:** consulta y busca libros, revisa sus préstamos y utiliza el lector NFC del teléfono para solicitar o devolver un libro. En Inicio puede pedir una **Lectura Sorpresa** con un botón o agitando el teléfono. La sugerencia elige un libro disponible y prioriza una categoría que aún no haya explorado según su historial; si no hay una categoría nueva, busca un título que no haya pedido antes.

**Administrador:** administra el catálogo; puede registrar libros y, al editarlos, cambiar título, autor, categoría y portada, además de vincular etiquetas NFC; administra cuentas de alumnos y consulta historiales. No puede solicitar ni devolver libros desde la aplicación. El sistema impide desactivar a un alumno mientras tenga préstamos pendientes, tanto al usar la opción de desactivación como al editar su estado; la API devuelve un conflicto con una explicación para registrar primero la devolución.

Cada préstamo dura 14 días. Desde el momento en que vence un préstamo activo, la API bloquea nuevas solicitudes del mismo alumno y explica qué libro debe devolver. La sanción no desactiva la cuenta ni impide registrar la devolución; al devolver el libro, se pueden solicitar libros nuevamente. No se aplican multas monetarias.

El NFC se usa únicamente con etiquetas de libros; el inicio de sesión requiere usuario o matrícula y contraseña. Las cuentas desactivadas conservan su historial, pero ya no pueden iniciar sesión.

## Portadas de libros

Al agregar un libro, administración puede seleccionar una imagen desde documentos/archivos o tomar una foto; una X en la vista previa descarta la imagen antes de guardar. En el formulario de edición puede cambiar los datos bibliográficos, reemplazar la portada o tocar la X de la imagen actual para quitarla; el cambio se aplica al guardar. Android reduce y comprime las imágenes antes de enviarlas; el backend acepta JPEG o PNG de hasta 2 MiB y guarda los bytes y el tipo de contenido en MySQL. Los listados del catálogo no incluyen esos bytes: cada dispositivo autorizado consulta la portada por el API, por lo que la imagen persiste y se comparte entre dispositivos. Si un libro no tiene imagen, se muestra una portada decorativa.

La cámara usa `TakePicture` y `FileProvider` con una ruta de caché restringida, siguiendo el patrón del ejemplo docente `CamaraApp`; para archivos se usa el selector nativo de Android `OpenDocument`.

No se solicitan permisos generales de cámara ni almacenamiento: la cámara del sistema escribe en el archivo temporal autorizado por `FileProvider`, y el selector concede acceso solo al archivo que la persona elige. El permiso adicional de notificaciones se solicita únicamente cuando se activa esa función en Android 13 o posterior.

## Ajustes y recordatorios

La pestaña **Ajustes** permite cambiar entre tema claro y oscuro. La preferencia se guarda en SharedPreferences del dispositivo, siguiendo el ejemplo `PruebaPersistencia` del profesor; no se escribe en Room ni en MySQL. Los alumnos pueden activar recordatorios locales con WorkManager para sus préstamos: uno aproximadamente un día antes y otro al llegar la fecha límite. Android 13 o posterior pide permiso de notificaciones cuando el usuario activa la opción. Como Android administra cuándo ejecuta el trabajo en segundo plano, la entrega puede retrasarse; no son notificaciones push del servidor y se actualizan cuando la app sincroniza los préstamos.

## Ejecutar el backend localmente

Instala Java 17 o posterior. Desde una terminal:

```bash
cd backend
./mvnw test
./mvnw spring-boot:run
```

El servidor escucha en `http://localhost:8080`; `GET /api/health` no requiere autenticación. En local usa H2 y carga libros de demostración. La guía de MySQL/Railway, configuración y endpoints está en [`backend/README.md`](backend/README.md).

## Abrir y ejecutar Android Studio

Abre la carpeta raíz del proyecto en Android Studio. Se requiere Android SDK 37 (o la versión correspondiente al `compileSdk` configurado). La URL HTTPS pública indicada por el usuario está configurada por defecto en `gradle.properties`. Para sobrescribirla al compilar, por ejemplo para usar el emulador Android contra un backend local:

```bash
./gradlew :app:assembleDebug -PlibronfcApiBaseUrl=http://10.0.2.2:8080/
```

HTTP solo está permitido para `10.0.2.2` (emulador local); otras direcciones deben usar HTTPS. La app Android se comunica con la API, nunca directamente con MySQL. No se pudo compilar ni generar un APK en este entorno porque no tiene Android SDK (`ANDROID_HOME`/`ANDROID_SDK_ROOT`); falta sincronizar y compilar en Android Studio, y probar NFC, cámara, selección de archivos, movimiento y carga de portadas en un teléfono compatible.

## Cuentas y datos

En Railway se configura una cuenta de administrador y una cuenta inicial de prueba de alumno mediante variables de entorno privadas. La gestión de alumnos permite registrar más cuentas desde la aplicación; se requiere matrícula, nombre y contraseña inicial de al menos 12 caracteres. Las contraseñas se almacenan cifradas con BCrypt. El alumno configurado por variables se crea en la tabla de alumnos si aún no existe.

La app conserva una copia local del catálogo para consulta, pero las acciones protegidas y la sincronización requieren conexión. No se deben usar todavía datos personales o credenciales institucionales reales sin revisar las políticas de privacidad, recuperación de contraseña, copias de seguridad y control de acceso.

Después de iniciar sesión, la app puede recordar el acceso en ese dispositivo. El usuario y la contraseña se guardan cifrados con AES-GCM, con una llave protegida por Android Keystore; el archivo está en el espacio privado excluido de respaldos. Al cerrar sesión, se elimina. Al volver a abrir la app, se intenta validar la sesión con el API; si no hay conexión, se abre el catálogo local y se indica que la app está sin conexión.
