# Estado de LibroNFC

## Implementado en el proyecto

- [x] Inicio de sesión con usuario/matrícula y contraseña; se retiró el acceso NFC para credenciales.
- [x] Interfaz orientada a usuarios, con mensajes sencillos y opciones diferenciadas por rol.
- [x] El alumno consulta catálogo e historial y solicita o devuelve libros con NFC; el administrador administra libros, alumnos e historial, sin acciones de préstamo o devolución.
- [x] Gestión de alumnos con alta, consulta/búsqueda, edición, restablecimiento de contraseña, desactivación lógica e historial.
- [x] El backend impide desactivar un alumno con préstamos pendientes, tanto por DELETE como al guardar `active=false`; devuelve HTTP 409 con una explicación.
- [x] Las portadas se eligen desde documentos/archivos o se toman con la cámara. Se reducen en Android y se guardan en MySQL; los dispositivos autorizados las consultan por el API.
- [x] Carga de portada con límites y validación de tipo/contenido en backend; los listados del catálogo no incluyen los bytes de imagen.
- [x] Nueva función **Lectura Sorpresa** para alumnos: botón en Inicio o gesto de agitar el teléfono; propone libros disponibles priorizando categorías no exploradas según historial.
- [x] La sesión se recuerda cifrada en el dispositivo con Android Keystore; al cerrar sesión se elimina y, al volver a abrir, se valida con el API.
- [x] Cámara con patrón `TakePicture` y `FileProvider` basado en CamaraApp; selección de archivos con el selector nativo `OpenDocument`.
- [x] Separación de la presentación Android (`data`, `presentation`, `ui`) y del backend (`controller`, `dto`, `service`, `repository`, `config`).
- [x] Autorización backend por rol, persistencia JDBC, BCrypt y migraciones Flyway para cuentas, préstamos y portadas.
- [x] Documentación principal y del backend actualizada.

## Pendiente para la siguiente revisión

- [ ] Abrir el proyecto en Android Studio con Android SDK 37, sincronizar Gradle y compilar/ejecutar la app; el Sandbox no tiene Android SDK, por lo que no fue posible verificar el build Kotlin aquí.
- [ ] Probar en un teléfono compatible la sesión recordada y el cierre de sesión, además de NFC, cámara, selección de documentos, portadas entre dispositivos y Lectura Sorpresa con botón y sensor.
- [ ] Después de subir los cambios al repositorio y desplegarlos en Railway, comprobar las migraciones nuevas, la carga/consulta de portadas, el bloqueo HTTP 409 al desactivar alumnos con préstamos pendientes y los permisos por rol.
- [ ] Antes de usar información escolar real, revisar privacidad, política de contraseñas, recuperación de acceso, permisos institucionales y respaldos de MySQL.
