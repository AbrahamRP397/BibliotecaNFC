# LibroNFC API

API de Spring Boot 4.2.0 y Java 17. Usa JDBC para la persistencia, Flyway para versionar el esquema, H2 para desarrollo/pruebas y MySQL para Railway.

## Estructura

- `controller`: endpoints de catálogo, copias, préstamos y alumnos.
- `dto`: objetos de entrada y salida de API.
- `service`: reglas y validaciones de negocio.
- `repository`: consultas JDBC y persistencia.
- `config`: seguridad y configuración de la aplicación.
- `src/main/resources/db/migration`: migraciones Flyway: `V1` crea libros y préstamos; `V2` agrega cuentas de alumnos; `V3` agrega imágenes; `V4` agrega `returned_by`; `V5` introduce copias físicas y enlaza el historial sin fusionar títulos; `V6` agrega condición y observaciones de devolución, dejando esos campos nulos para el historial previo; `V7` agrega cuentas individuales de personal en `staff_accounts`.

## Ejecutar y probar localmente

Se requiere Java 17 o posterior. Desde esta carpeta:

```bash
./mvnw test
./mvnw spring-boot:run
```

El servidor escucha en `http://localhost:8080`. `GET /api/health` puede consultarse sin autenticación. En local se usa H2 en memoria, que se reinicia al detener el servidor. En una base nueva hay que proporcionar `LIBRONFC_ADMIN_USERNAME` y `LIBRONFC_ADMIN_PASSWORD` para crear la primera cuenta ADMIN; el servidor falla con un mensaje claro si todavía no hay ADMIN y falta alguna de las dos. Las cuentas son persistentes, no existen credenciales demo predeterminadas en código. Las pruebas usan cuentas sintéticas independientes definidas en `src/test/resources/application.properties`.

## Railway y MySQL

La configuración previamente establecida conecta el backend con el servicio MySQL de Railway mediante variables privadas. Al desplegar esta versión, Flyway ejecuta migraciones aditivas pendientes sin sustituir la estructura existente. `V5` crea una copia por cada fila previa de `books`, copia su NFC y estado, y enlaza los préstamos históricos sin alterar snapshots; no fusiona títulos duplicados. `V6` agrega los campos de auditoría de condición sin inventar datos para movimientos anteriores. `V7` añade `staff_accounts` sin modificar alumnos ni el historial. La configuración del perfil Railway usa `MEDIUMBLOB` para el binario de portada.

En el servicio del backend deben existir `SPRING_PROFILES_ACTIVE=railway` y referencias al host/puerto/base de datos/usuario/contraseña del servicio MySQL (`MYSQLHOST`, `MYSQLPORT`, `MYSQLDATABASE`, `MYSQLUSER`, `MYSQLPASSWORD`). Solo para instalar la primera cuenta ADMIN, si no hay ninguna en la base, configura estas dos variables bootstrap:

```text
LIBRONFC_ADMIN_USERNAME
LIBRONFC_ADMIN_PASSWORD
```

Las variables `LIBRONFC_ADMIN_*` se usan solo para crear el primer ADMIN; cuando ya existe al menos un registro ADMIN en `staff_accounts`, se ignoran y la app inicia aunque estén ausentes. Pueden permanecer en Railway, pero no reemplazan ni restablecen una cuenta existente. Después del bootstrap, los ADMIN crean otras cuentas ADMIN o LIBRARIAN desde la app. No se necesitan variables por persona. `LIBRONFC_LIBRARIAN_USERNAME/PASSWORD` son opcionales y, si ambas están definidas, pueden crear un primer bibliotecario; `LIBRONFC_STUDENT_USERNAME/PASSWORD` son opcionales para insertar un alumno inicial de prueba si la matrícula no existe. Ninguna variable bootstrap vuelve a activar cuentas desactivadas ni es fuente de verdad de cuentas ya guardadas. Las contraseñas deben tener al menos 12 caracteres y se almacenan con BCrypt. No guardes secretos reales en el repositorio ni los compartas por chat. La desactivación de alumnos es lógica: conserva el historial y bloquea el acceso. Si el alumno tiene préstamos sin devolver, la API rechaza la desactivación con HTTP 409.

La app Android usa el dominio HTTPS público del backend; el servicio de API se conecta a MySQL por la red privada de Railway. No es necesario exponer MySQL mediante TCP Proxy. El proyecto raíz ya incluye como URL Android el dominio que el usuario proporcionó; se puede cambiar con `libronfcApiBaseUrl` para pruebas.

## Autenticación y permisos

Todas las rutas excepto `GET /api/health` requieren HTTP Basic. El cliente envía su identificador y contraseña como usuario/contraseña Basic; el backend infiere el rol de la cuenta. El endpoint único `POST /api/auth/login` recibe el identificador en el cuerpo y comprueba que coincida con la identidad autenticada, por ejemplo `{"identifier":"A2026001"}`; un campo `role` se rechaza, no selecciona ni cambia el rol. Las credenciales deben corresponder a una cuenta activa. En producción, las conexiones deben usar HTTPS. Para recordar la sesión, Android guarda las credenciales cifradas con AES-GCM en el espacio privado del dispositivo, con una llave protegida por Android Keystore; no se guardan como texto claro ni se incluyen en respaldos.

| Operación | ADMIN | LIBRARIAN | STUDENT |
|---|---:|---:|---:|
| `POST /api/auth/login` con HTTP Basic | Sí | Sí | Sí |
| Consultar catálogo e imágenes | Sí | Sí | Sí |
| Crear, editar, etiquetar o eliminar títulos/copias; escribir/eliminar portada | Sí | Sí | No |
| Consultar historial de préstamos | Todo el historial | Todo el historial (filtro opcional `borrowerId`) | Solo el propio historial |
| `POST /api/loans` solicitar préstamo | No | No | Sí, solo para sí mismo |
| `POST /api/loans/return` cerrar préstamo al recibir físicamente una copia | No | Sí | No |
| `/api/students` consultar y administrar alumnos | Sí | Sí | No |
| `/api/staff` consultar y administrar cuentas ADMIN/LIBRARIAN | Sí | No | No |

- `GET /api/books` y `GET /api/books/{bookId}`: catálogo visible a los tres roles; devuelve `id`, `title`, `author`, `category`, `totalCopies` y `availableCopies`, además de los campos legacy `tagPayload=null` y `available=(availableCopies>0)`. No incluye bytes de portada.
- `POST /api/books`, `PUT /api/books/{bookId}`, `PUT /api/books/{bookId}/tag` (alias legacy) y `DELETE /api/books/{bookId}`: ADMIN y LIBRARIAN. Crear un título también crea su primera copia disponible sin etiqueta; editar requiere título, autor y categoría. Un título con préstamos históricos se retira lógicamente para mantener el historial.
- `POST /api/books/{bookId}/copies`, `PUT /api/copies/{copyId}/tag` y `DELETE /api/copies/{copyId}`: ADMIN y LIBRARIAN. `GET /api/books/{bookId}/copies` está permitido a ADMIN/LIBRARIAN. `GET /api/copies/{copyId}` y `GET /api/copies/by-tag?tagPayload=...` están disponibles a los tres roles autenticados. Cada payload NFC asignado tiene que ser único y coincidir con `EJEMPLAR:<copyId>`. Una copia prestada no se puede eliminar; una copia con préstamos históricos se retira sin borrar el vínculo histórico.
- `PUT /api/books/{bookId}/image` y `DELETE /api/books/{bookId}/image`: ADMIN y LIBRARIAN. La carga recibe una parte multipart llamada `file`, admite JPEG y PNG válidos de hasta 2 MiB y persiste la imagen en MySQL.
- `GET /api/books/{bookId}/image`: cualquiera de los tres roles autenticados; entrega el binario con su tipo de contenido. Responde 404 si el libro no tiene portada.
- `GET /api/loans`: ADMIN y LIBRARIAN consultan el historial; STUDENT solo recibe sus propios movimientos y no puede especificar la identidad de otro prestatario.
- `POST /api/loans`: solo STUDENT. El cuerpo actual es `{"copyId":42,"borrowerId":"A2026001"}`; `borrowerId` es opcional y, si se envía, debe coincidir con la cuenta autenticada. El servidor deriva al prestatario de HTTP Basic, verifica que la copia exista y esté disponible. Si el alumno tiene un préstamo activo vencido, responde HTTP 409 e impide otra solicitud. La respuesta incluye `copyId`, `bookId`, snapshots del título/autor y datos del préstamo.
- `POST /api/loans/return`: solo LIBRARIAN. Envía `{"copyId":42,"conditionStatus":"GOOD","observations":"Sin daños visibles"}` o `{"copyId":42,"conditionStatus":"DAMAGED","observations":"Manchado y esquina doblada"}`. `conditionStatus` admite solo `GOOD` o `DAMAGED`; para `DAMAGED` se exige una descripción no vacía. Para `GOOD`, la nota es opcional. Las observaciones admiten hasta 1000 caracteres. El backend busca el préstamo activo de la copia, identifica su prestatario y registra `returnedAtMillis`, `returnedBy`, `conditionStatus` y `observations` en la misma transacción que libera únicamente esa copia. Los campos nuevos quedan nulos en préstamos anteriores a V6. ADMIN y STUDENT no pueden cerrar préstamos.
- `/api/students`: ADMIN y LIBRARIAN. `GET /api/students` admite búsqueda opcional `query`; `GET /api/students/{matricula}` consulta una cuenta; `POST` crea alumno; `PUT /{matricula}` actualiza nombre/estado y puede restablecer contraseña; `DELETE /{matricula}` desactiva la cuenta, sujeto a la regla de préstamos pendientes. El servidor impide desactivar a quien tenga préstamos sin devolver.
- `/api/staff`: solo ADMIN. `POST /api/staff` crea una cuenta con `{"username":"biblioteca","fullName":"Nombre completo","role":"LIBRARIAN","password":"contraseña de al menos 12 caracteres"}`; admite los roles `ADMIN` y `LIBRARIAN`, normaliza el usuario a minúsculas y rechaza duplicados entre personal y matrícula. `GET /api/staff` lista `id`, `username`, `fullName`, `role`, `active` y `createdAtMillis`, nunca hashes. `PUT /api/staff/{username}` permite cambiar `fullName`, `active` y opcionalmente `newPassword`; no cambia usuario ni rol. La baja es lógica, y nunca se puede desactivar al último ADMIN activo.

La contraseña inicial de un alumno debe tener al menos 12 caracteres. No se devuelve ni se almacena en texto claro: se cifra con BCrypt.

## Pruebas

Las pruebas automatizadas cubren backfill de V5/V6 desde el esquema anterior, préstamos separados entre copias del mismo título, devolución que conserva el prestatario y libera únicamente la copia correcta, payload NFC único, autenticación de los tres roles y rechazo de selector de rol, creación/login/administración de varias cuentas staff, aislamiento por rol, unicidad frente a matrículas, bootstrap idempotente, protección del último ADMIN activo, seguridad de catálogo/alumnos/préstamos, validación y auditoría de estado/observaciones (`returnedBy` incluido), y carga/consulta/eliminación de imágenes con MIME, tamaño y permisos. Deben repetirse después de cada cambio del backend con `./mvnw test`.

## Antes de usar información real

Las cuentas y la base actuales son para pruebas. Antes de incorporar datos escolares reales, hay que revisar privacidad, recuperación y rotación de contraseñas, permisos institucionales y copias de seguridad; también debe probarse el despliegue actualizado en Railway. No se debe incluir información personal real en ejemplos, registros ni repositorios.
