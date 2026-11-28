# LibroNFC

Aplicación Android nativa en Kotlin para consultar un catálogo escolar y gestionar préstamos/devoluciones mediante etiquetas NFC. Incluye pantallas para alumno y administrador, historial de préstamos y una API REST Spring Boot. El backend puede ejecutarse localmente con H2 o conectarse a MySQL en Railway mediante variables de entorno.

## Estructura

- `app/`: Android nativo con Jetpack Compose/Material 3, Room, Retrofit/Gson, lector/escritor NDEF y refresco por acelerómetro.
- `backend/`: API Spring Boot 4.2.0, Java 17, JDBC, Flyway y almacenamiento persistente en MySQL para Railway; H2 en memoria para desarrollo.

## Ejecutar el backend localmente

Instala Java 17 o posterior. Desde una terminal:

```bash
cd backend
./mvnw test
./mvnw spring-boot:run
```

El servidor escucha en `http://localhost:8080`. Comprueba disponibilidad con `GET /api/health`. En local usa H2, por lo que sus datos se pierden al apagar la app. En el primer arranque se cargan libros de demostración. Los pasos de Railway/MySQL y sus variables de conexión están en [`backend/README.md`](backend/README.md).

## Ejecutar Android Studio

Abre la carpeta raíz del proyecto en Android Studio y configura el Android SDK 37 o compatible con el `compileSdk` del proyecto. Gradle usa por defecto `http://10.0.2.2:8080/` para desarrollo en emulador; el cleartext se permite únicamente para ese host local. En cualquier otro destino el build exige HTTPS. Inicia el backend antes de acceder para habilitar la sincronización REST.

Para probar en un teléfono físico, configura como `libronfcApiBaseUrl` la dirección HTTPS del backend:

```bash
./gradlew :app:assembleDebug -PlibronfcApiBaseUrl=https://TU-DOMINIO-DEL-API/
```

Sustituye la dirección de ejemplo por la URL HTTPS real cuando el backend esté protegido y probado. La app Android se comunica con la API, nunca directamente con MySQL. El login requiere contraseña; NFC solo lee/rellena la matrícula y no sustituye la autenticación. La app no permite iniciar sesión sin conexión; si la conexión se pierde después de entrar, Room puede conservar datos locales, pero las operaciones protegidas requieren reconexión.

No se pudo compilar ni generar el APK en este entorno porque falta el Android SDK (`ANDROID_HOME`/`ANDROID_SDK_ROOT`). La lectura/escritura NFC también requiere teléfono compatible y etiquetas NDEF; el emulador no reemplaza esa validación física.

## Flujos implementados

El alumno puede consultar sus préstamos, buscar y filtrar libros, abrir el historial y escanear una etiqueta para solicitar o devolver un libro. El administrador puede ver métricas, registrar y eliminar títulos, vincular etiquetas NFC y revisar préstamos activos/históricos. El detalle de cada operación NFC se confirma en pantalla antes de registrar el préstamo o la devolución.

Las etiquetas de libros usan `LIBRO:<id>` y las credenciales NFC de alumno usan `ALUMNO:<matrícula>`. Una sacudida vuelve a consultar catálogo e historial desde Spring Boot; si no hay conexión durante una sesión ya autenticada, la interfaz conserva Room como caché local. Las altas, bajas y transacciones requieren conexión y no se aplican si el servidor no responde. Si una etiqueta se escribió físicamente sin conexión, la asociación queda solo en la caché Room. El historial completo llega desde el backend; en frío y sin red Room solo puede reconstruir préstamos activos a partir del catálogo y no conserva la fecha original de préstamo.

El API usa HTTP Basic sin estado, BCrypt para procesar contraseñas en el servidor y permisos por rol: alumno solo consulta/gestiona sus préstamos y admin administra libros y consulta todo el historial. Railway necesita cuatro variables privadas para una cuenta de prueba por rol. No son cuentas escolares reales ni permiten todavía dar de alta a muchos alumnos; consulta [`backend/README.md`](backend/README.md) y no despliegues datos personales reales.
