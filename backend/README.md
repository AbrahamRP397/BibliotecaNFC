# LibroNFC API

API de Spring Boot 4.2.0 y Java 17. Usa JDBC para la persistencia, Flyway para versionar el esquema, H2 para desarrollo/pruebas y MySQL para Railway.

## Estructura

- `controller`: endpoints de libros, préstamos y alumnos.
- `dto`: objetos de entrada y salida de API.
- `service`: reglas y validaciones de negocio.
- `repository`: consultas JDBC y persistencia.
- `config`: seguridad y configuración de la aplicación.
- `src/main/resources/db/migration`: esquema Flyway. `V1` crea libros y préstamos; `V2` agrega cuentas de alumnos; `V3` agrega el almacenamiento de portadas.

## Ejecutar y probar localmente

Se requiere Java 17 o posterior. Desde esta carpeta:

```bash
./mvnw test
./mvnw spring-boot:run
```

El servidor escucha en `http://localhost:8080`. `GET /api/health` puede consultarse sin autenticación. En local se usa H2 en memoria, que se reinicia al detener el servidor. Si no defines variables de cuenta, se habilitan dos cuentas de demostración solo locales: administrador `admin` / `LocalOnlyAdmin_ChangeMe123!` y alumno `A2026001` / `LocalOnlyStudent_ChangeMe123!`. No uses estos valores en Railway ni con datos reales.

## Railway y MySQL

La configuración previamente establecida por el usuario conecta el backend con el servicio MySQL de Railway mediante variables privadas. Al desplegar esta versión, Flyway ejecuta las migraciones pendientes sin sustituir la estructura de libros y préstamos. La migración V3 agrega los campos de imagen; la configuración del perfil Railway usa `MEDIUMBLOB` para el binario de la portada.

En el servicio del backend deben existir `SPRING_PROFILES_ACTIVE=railway`, referencias al host/puerto/base de datos/usuario/contraseña del servicio MySQL (`MYSQLHOST`, `MYSQLPORT`, `MYSQLDATABASE`, `MYSQLUSER`, `MYSQLPASSWORD`) y estas variables de cuenta de prueba:

```text
LIBRONFC_ADMIN_USERNAME
LIBRONFC_ADMIN_PASSWORD
LIBRONFC_STUDENT_USERNAME
LIBRONFC_STUDENT_PASSWORD
```

Las contraseñas deben ser privadas, únicas y de al menos 12 caracteres. No las guardes en el repositorio ni las compartas por chat. La cuenta de alumno de prueba indicada por las variables se inserta como “Alumno de prueba” únicamente si la matrícula todavía no existe; las cuentas adicionales se crean desde el panel administrativo. La desactivación es lógica: conserva el historial y bloquea el acceso. Si el alumno tiene uno o más préstamos sin devolver, la API rechaza la desactivación con HTTP 409, ya sea por `DELETE /api/students/{matricula}` o por `PUT` con `active=false`.

La app Android usa el dominio HTTPS público del backend; el servicio de API se conecta a MySQL por la red privada de Railway. No es necesario exponer MySQL mediante TCP Proxy. El proyecto raíz ya incluye como URL Android el dominio que el usuario proporcionó; se puede cambiar con `libronfcApiBaseUrl` para pruebas.

## Endpoints y permisos

Todas las rutas excepto `GET /api/health` requieren HTTP Basic. En producción, las conexiones deben usar HTTPS. Las credenciales deben corresponder a una cuenta activa. Para recordar la sesión, Android guarda las credenciales cifradas con AES-GCM en el espacio privado del dispositivo, con una llave protegida por Android Keystore; no se guardan como texto claro ni se incluyen en respaldos. Al cerrar sesión, se elimina el registro local.

- `POST /api/auth/login`: requiere HTTP Basic; el identificador y rol del cuerpo deben coincidir con la cuenta autenticada.
- `GET /api/books` y `GET /api/books/{id}`: alumno y administrador. Las respuestas de catálogo no incluyen los bytes de las portadas.
- `POST /api/books`, `PUT /api/books/{id}`, `PUT /api/books/{id}/tag` y `DELETE /api/books/{id}`: solo administrador. La actualización requiere título, autor y categoría.
- `PUT /api/books/{id}/image`: solo administrador; recibe una parte multipart llamada `file`. Admite JPEG y PNG válidos de hasta 2 MiB y persiste la imagen en MySQL.
- `DELETE /api/books/{id}/image`: solo administrador; elimina la portada sin quitar el libro ni modificar sus préstamos.
- `GET /api/books/{id}/image`: alumno y administrador autenticados; entrega el binario con su tipo de contenido. Responde 404 si el libro no tiene portada.
- `GET /api/loans`: el administrador consulta el historial; un alumno solo recibe sus propios movimientos.
- `POST /api/loans`: solo alumno autenticado. La identidad del prestatario se deriva de la autenticación. Si el alumno tiene un préstamo activo cuyo vencimiento ya llegó, la API responde HTTP 409 y no permite una nueva solicitud.
- `POST /api/loans/return`: solo alumno autenticado. La devolución sigue permitida aunque el préstamo haya vencido; una vez registrada, se levanta la retención para futuras solicitudes. El administrador no puede solicitar ni devolver libros.
- `/api/students`: solo administrador. `GET /api/students` admite búsqueda opcional `query`; `GET /api/students/{matricula}` consulta una cuenta; `POST` crea alumno; `PUT /{matricula}` actualiza nombre/estado y puede restablecer contraseña; `DELETE /{matricula}` desactiva la cuenta, sujeto a la regla de préstamos pendientes.

La contraseña inicial de un alumno debe tener al menos 12 caracteres. No se devuelve ni se almacena en texto claro: se cifra con BCrypt.

## Pruebas

Las pruebas automatizadas cubren autenticación, permisos y edición de libros, préstamos y alumnos, aislamiento de movimientos, bloqueo al vencimiento y devolución posterior, y carga/consulta/eliminación de imágenes con MIME, tamaño y permisos. Deben repetirse después de cada cambio del backend con `./mvnw test`.

## Antes de usar información real

Las cuentas y la base actuales son para pruebas. Antes de incorporar datos escolares reales, hay que revisar privacidad, recuperación y rotación de contraseñas, permisos institucionales y copias de seguridad; también debe probarse el despliegue actualizado en Railway. No se debe incluir información personal real en ejemplos, registros ni repositorios.
