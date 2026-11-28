# Estado de LibroNFC

- [x] **Acceso por rol y sesión demo:** la pantalla permite elegir Alumno o Admin, ingresar identificador o usar credencial NFC; Android solicita una sesión demo a `/api/auth/login` y conserva modo Room cuando el servidor no responde. La contraseña no se envía ni valida; no se valida identidad real.
- [x] **Panel del alumno:** muestra libros prestados, accesos a catálogo y escaneo, además de abrir su historial.
- [x] **Panel de administración:** muestra el resumen del catálogo y accesos para administrar libros y préstamos.
- [x] **Catálogo y detalle operativo:** búsqueda por título/autor/categoría, filtros de categoría y disponibilidad, alta/eliminación para Admin, y vinculación de etiquetas NFC.
- [x] **Préstamo/devolución NFC:** lee `LIBRO:<id>`, muestra el libro detectado, exige confirmación visible y registra el movimiento mediante API. Si no hay red, Room mantiene la lectura pero la transacción no se confirma ni altera localmente.
- [x] **Historial/gestión de préstamos:** alumno consulta sus movimientos; Admin filtra préstamos activos/devueltos/todos y puede iniciar el flujo NFC de devolución.
- [x] **Sensor de movimiento:** sacudir el teléfono vuelve a sincronizar catálogo e historial; cuando no hay red se mantiene la información Room y se informa del modo local.
- [x] **Persistencia backend:** JDBC guarda libros y préstamos; Flyway versiona el esquema. H2 se usa para desarrollo local y pruebas; el perfil `railway` configura MySQL mediante variables del servicio Railway.
- [x] **Datos demo:** un inicializador idempotente inserta libros y un préstamo de ejemplo una sola vez en una base vacía.
- [x] **Despliegue backend:** Dockerfile Java 17 y documentación de configuración privada de variables Railway incluidos.
- [x] **Integración Android REST:** Retrofit/Gson conecta las pantallas con Spring Boot; Room conserva una copia local del catálogo. Las altas, bajas y transacciones fallidas por red no se aplican; una etiqueta ya escrita físicamente puede quedar vinculada solo en la caché. El historial completo requiere sincronización con el servidor.
- [ ] **Configuración real de Railway:** crear el servicio MySQL y el servicio API, seleccionar el perfil `railway` y añadir referencias de variables privadas según `backend/README.md`. No compartir la contraseña en el repositorio ni el chat.
- [ ] **Seguridad para datos reales:** autenticación, autorización por rol/matrícula y protección de los endpoints de préstamos antes de usar datos personales.
- [ ] **Verificación en Android Studio/dispositivo:** ejecutar con Android SDK 37, iniciar Spring Boot, probar sincronización en emulador y probar lectura/escritura física NFC. En este entorno faltan `ANDROID_HOME`/`ANDROID_SDK_ROOT` y el SDK; además, `:app:assembleDebug` quedó bloqueado al resolver la capacidad `JAVA_COMPILER` de la toolchain de Gradle. No se generó APK ni se validó hardware.
