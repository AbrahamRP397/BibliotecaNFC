# LibroNFC API

API REST con Spring Boot 4.2.0 y Java 17. Los libros y movimientos se persisten con JDBC; Flyway crea y versiona el esquema. Para desarrollo local se usa H2 en memoria. En Railway se usa MySQL.

## Ejecutar localmente

Desde esta carpeta, con Java 17 o posterior:

```bash
./mvnw test
./mvnw spring-boot:run
```

El servidor escucha en `http://localhost:8080`; `GET /api/health` permite comprobarlo sin autenticación. H2 se reinicia al detener la app y se carga con los libros demo en el primer inicio. Las migraciones están en `src/main/resources/db/migration`.

En local se crean dos cuentas de prueba si no defines variables: admin `admin` / `LocalOnlyAdmin_ChangeMe123!` y alumno `A2026001` / `LocalOnlyStudent_ChangeMe123!`. Son valores públicos de desarrollo; nunca los uses en Railway ni con datos reales.

## Conectar MySQL de Railway

1. En el mismo proyecto y ambiente de Railway, crea un servicio de base de datos **MySQL** y despliega el backend usando `backend/Dockerfile` (si el repositorio completo es el origen, configura esa ruta como Dockerfile).
2. En las variables del servicio backend agrega `SPRING_PROFILES_ACTIVE=railway`.
3. Crea referencias desde el servicio de API a las variables del servicio MySQL. Si el servicio de la base se llama `MySQL`, usa estos valores; si tiene otro nombre, sustituye ese prefijo:

```text
MYSQLHOST=${{MySQL.MYSQLHOST}}
MYSQLPORT=${{MySQL.MYSQLPORT}}
MYSQLDATABASE=${{MySQL.MYSQLDATABASE}}
MYSQLUSER=${{MySQL.MYSQLUSER}}
MYSQLPASSWORD=${{MySQL.MYSQLPASSWORD}}
```

No pegues ni guardes credenciales de Railway ni contraseñas reales en el repositorio, README, Android o este chat. Railway resuelve las referencias de variables al ejecutar el servicio. El perfil `railway` arma la URL JDBC privada y Flyway aplica las migraciones al iniciar.

4. En **Variables** del servicio API crea estas cuatro variables privadas con nombres de usuario y contraseñas que tú elijas. No envíes sus valores por chat y usa contraseñas distintas de al menos 12 caracteres:

```text
LIBRONFC_ADMIN_USERNAME
LIBRONFC_ADMIN_PASSWORD
LIBRONFC_STUDENT_USERNAME
LIBRONFC_STUDENT_PASSWORD
```

El perfil Railway no arranca si falta alguna. Para esta etapa se configura una cuenta de prueba de administrador y una de alumno; no es todavía un sistema de altas de alumnos desde MySQL. No reutilices cuentas ni contraseñas reales. Antes de datos escolares reales habrá que integrar una fuente de identidad/cuentas administrable y revisar privacidad, rotación de secretos, respaldos y políticas de acceso.

La app Android debe apuntar por HTTPS al dominio público del backend, no a MySQL. No generes el dominio todavía: primero configura las variables, espera el despliegue y verifica el API con las pruebas de abajo. Configura la URL de la API en el build Android como se explica en el README principal. Mantén la base de datos en la red privada de Railway; no es necesario habilitar su TCP Proxy para que el backend se conecte.

## Endpoints

- Excepto `GET /api/health`, las rutas requieren HTTP Basic. En producción debe usarse siempre HTTPS; Android no persiste la contraseña en APK ni en disco, la mantiene solo en memoria durante la sesión y la elimina al cerrar sesión.
- `POST /api/auth/login` con `{ "identifier": "A2026001", "role": "STUDENT" }` además requiere Basic Auth; el identificador y rol del cuerpo deben coincidir con la cuenta validada.
- `GET /api/books` y `GET /api/books/{id}` requieren cuenta de admin o alumno y no exponen la matrícula ni la fecha límite del prestatario.
- `POST /api/books`, `PUT /api/books/{id}/tag` y `DELETE /api/books/{id}` son solo de admin.
- `GET /api/loans` devuelve todos los préstamos solo al admin. El alumno siempre obtiene sus propios movimientos; intentar indicar otra matrícula devuelve 403.
- `POST /api/loans` registra un préstamo por 14 días. El alumno solo puede usar su cuenta autenticada; el admin puede indicar una matrícula para registrar el préstamo.
- `POST /api/loans/return` lleva `{ "bookId": 1 }`; la API toma identidad y rol de Basic Auth, no del cuerpo.

Prueba local con el alumno de desarrollo:

```bash
curl -u 'A2026001:LocalOnlyStudent_ChangeMe123!' \
  -H 'Content-Type: application/json' \
  -d '{"identifier":"A2026001","role":"STUDENT"}' \
  http://localhost:8080/api/auth/login
```

La solicitud sin `-u` debe recibir 401 y un alumno que intente escribir en `/api/books` debe recibir 403. Las pruebas automatizadas verifican login correcto/incorrecto, permisos de admin y aislamiento de préstamos.

## Límites antes del uso real

La autenticación y autorización básica ya protegen el API, pero las dos cuentas configuradas por variables son solo para pruebas; no equivalen a un directorio de cuentas institucional ni a un sistema de recuperación/rotación de contraseñas. La base contiene datos de prueba. No almacenes información escolar real ni abras acceso público hasta desplegar y verificar los secretos, HTTPS, permisos, copias de seguridad y el modelo institucional de cuentas. Railway administra la infraestructura, pero el esquema, consultas y datos siguen siendo responsabilidad del proyecto. Activa y prueba backups antes de depender de la base para información importante.
