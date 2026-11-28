# LibroNFC API

API REST con Spring Boot 4.2.0 y Java 17. Los libros y movimientos se persisten con JDBC; Flyway crea y versiona el esquema. Para desarrollo local se usa H2 en memoria. En Railway se usa MySQL.

## Ejecutar localmente

Desde esta carpeta, con Java 17 o posterior:

```bash
./mvnw test
./mvnw spring-boot:run
```

El servidor escucha en `http://localhost:8080`; `GET /api/health` permite comprobarlo. H2 se reinicia al detener la app y se carga con los libros demo en el primer inicio. Las migraciones están en `src/main/resources/db/migration`.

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

No pegues ni guardes contraseñas en el repositorio, README, Android o este chat. Railway resuelve las referencias de variables al ejecutar el servicio. El perfil `railway` arma la URL JDBC privada y Flyway aplica las migraciones al iniciar.

La app Android debe apuntar por HTTPS al dominio público del backend, no a MySQL. Configura la URL de la API en el build Android como se explica en el README principal. Mantén la base de datos en la red privada de Railway; no es necesario habilitar su TCP Proxy para que el backend se conecte.

## Endpoints

- `POST /api/auth/login` con `{ "identifier": "A2026001", "role": "STUDENT" }` devuelve sesión de demostración. No valida contraseña ni identidad real.
- `GET /api/books` y `GET /api/books/{id}` consultan el catálogo sin exponer matrícula ni fecha límite del prestatario.
- `POST /api/books` con `title`, `author` y `category` registra un libro.
- `PUT /api/books/{id}/tag` con `tagPayload` vincula `LIBRO:{id}` a un libro.
- `DELETE /api/books/{id}` elimina un libro cuando no tiene préstamo activo; el historial conserva el título y autor como fotografía del movimiento.
- `GET /api/loans` devuelve el historial; `?borrowerId=A2026001` filtra por matrícula.
- `POST /api/loans` con `bookId` y `borrowerId` registra un préstamo por 14 días.
- `POST /api/loans/return` con `bookId`, `borrowerId` y `role` registra la devolución.

## Límites de demostración

La persistencia ahora sobrevive a reinicios cuando se usa Railway MySQL, pero el login y los roles siguen sin autenticación/autorización de producción. La consulta de préstamos tampoco está protegida por sesión; no almacenes datos personales reales ni publiques el servicio para uso real hasta añadir identidad y control de acceso seguros. Railway administra el servicio MySQL y la infraestructura indicada en su plantilla, pero el esquema, consultas y datos siguen siendo responsabilidad del proyecto. Activa y prueba backups antes de depender de la base para información importante.
