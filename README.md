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

Abre la carpeta raíz del proyecto en Android Studio y configura el Android SDK 37 o compatible con el `compileSdk` del proyecto. Gradle usa por defecto `http://10.0.2.2:8080/`, la dirección del host vista desde un emulador Android. Inicia el backend antes de acceder para habilitar la sincronización REST.

Para probar en un teléfono físico, configura como `libronfcApiBaseUrl` la dirección HTTPS pública del backend o, durante una prueba local, la dirección LAN de la computadora que ejecuta Spring Boot, por ejemplo:

```bash
./gradlew :app:assembleDebug -PlibronfcApiBaseUrl=http://192.168.1.25:8080/
```

Sustituye la dirección de ejemplo por la URL correcta. La app Android debe comunicarse con la API, nunca directamente con MySQL. La configuración de desarrollo permite HTTP claro; al desplegar el backend en una red real debe usarse HTTPS.

El entorno donde se generó el código no tiene `ANDROID_HOME`/`ANDROID_SDK_ROOT` ni Android SDK. Además, `./gradlew :app:assembleDebug` se detuvo al resolver la toolchain Java porque Gradle indicó que la instalación disponible no proporciona la capacidad `JAVA_COMPILER`. Por eso no se generó ni probó un APK aquí. La lectura/escritura NFC requiere teléfono compatible y etiquetas NDEF; el emulador no reemplaza esa validación física.

## Flujos implementados

El alumno puede consultar sus préstamos, buscar y filtrar libros, abrir el historial y escanear una etiqueta para solicitar o devolver un libro. El administrador puede ver métricas, registrar y eliminar títulos, vincular etiquetas NFC y revisar préstamos activos/históricos. El detalle de cada operación NFC se confirma en pantalla antes de registrar el préstamo o la devolución.

Las etiquetas de libros usan `LIBRO:<id>` y las credenciales demo usan `ALUMNO:<matrícula>`. Una sacudida vuelve a consultar catálogo e historial desde Spring Boot; si no hay conexión, la interfaz conserva Room como caché local. Las altas, bajas y transacciones requieren conexión y no se aplican si el servidor no responde. Si una etiqueta se escribió físicamente sin conexión, la asociación queda solo en la caché Room. El historial completo llega desde el backend; en frío y sin red Room solo puede reconstruir préstamos activos a partir del catálogo y no conserva la fecha original de préstamo.

El login permite entrar con identificador y rol de demostración. No valida contraseñas ni protege la API; por ello no debe usarse para información real. La persistencia real está disponible al conectar MySQL, pero aún se requiere autenticación segura y control de acceso antes de usar información personal real.
