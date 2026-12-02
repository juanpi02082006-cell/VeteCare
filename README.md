# VetCare Santander 1.0.0

Plataforma web para una clínica veterinaria con componente de Sistema de Soporte a Decisiones.
Proyecto de Programación en Java (B193), Universitaria Tecnológica de Santander.

**En línea:** <https://vetcare-santander.cleverapps.io>

## Qué hace cada rol

| Rol | Módulos |
|---|---|
| Administrador | Usuarios, tablero SSD con gráficas, reportes en Excel y PDF, propietarios, mascotas y citas |
| Recepcionista | Propietarios, mascotas y citas (día, semana y próximas, sin cruces de horario) |
| Veterinario | Agenda, consultas con productos usados, historial con información de la raza, vacunas con refuerzo y buscador de razas |
| Auxiliar de inventario | Productos, entradas y salidas, y alertas de stock crítico y vencimientos |
| Propietario | Sus mascotas, sus citas y el carnet de vacunación en PDF con código QR |

## Ejecutar

Desde Spring Tools: clic derecho en el proyecto → **Run As → Spring Boot App**.
Desde la terminal: `mvnw spring-boot:run` (Windows: `mvnw.cmd spring-boot:run`).

Abrir <http://localhost:8080>.

Con Docker: `docker build -t vetcare .` y `docker run -p 8080:8080 vetcare`.

## Cuentas de demostración

Todas usan la contraseña **`12345`** (datos ficticios).

| Rol | Correo |
|---|---|
| Administrador | `admin@vetcare.com` |
| Veterinario | `veterinario@vetcare.com` (Dra. Valentina Ortiz) |
| Veterinario | `veterinario2@vetcare.com` (Dr. Mateo Rincón) |
| Recepcionista | `recepcion@vetcare.com` |
| Auxiliar de inventario | `inventario@vetcare.com` |
| Propietario | `carlos.ruiz@correo.com` |

## Despliegue en Clever Cloud

App Java + Maven en Montreal, base MySQL DEV vinculada y perfil `clevercloud` (ver [ADR-004](docs/adr/ADR-004-despliegue-clever-cloud.md)).

Variables configuradas: `CC_JAVA_VERSION=21`, `CC_MAVEN_BUILD_GOAL=clean package -DskipTests`, `CC_JAR_PATH=target/*.jar`,
`SPRING_PROFILES_ACTIVE=clevercloud` y `TZ=America/Bogota`. Las credenciales de MySQL las inyecta Clever Cloud (`MYSQL_ADDON_*`).

Para publicar cambios: commit y `clever deploy` desde la carpeta del proyecto.

API de razas: TheDogAPI y TheCatAPI exigen una clave gratuita (<https://thedogapi.com>, <https://thecatapi.com>).
Se configuran con `clever env set DOG_API_KEY ...` y `clever env set CAT_API_KEY ...`. Sin claves, la ficha muestra
"Información de raza no disponible" y el resto de la aplicación funciona igual.

## Base de datos

Sin configuración, usa H2 guardado en `./data` (la consola está en `/h2-console`, solo para el administrador;
URL `jdbc:h2:file:./data/vetcaredb`, usuario `sa`, sin contraseña).

Para MySQL, definir las variables de entorno:

```
DB_URL=jdbc:mysql://HOST:3306/VetCareDB?useSSL=true&serverTimezone=America/Bogota
DB_USERNAME=...
DB_PASSWORD=...
```

## Pruebas

`mvnw test`: 49 pruebas de los criterios de aceptación de los tres sprints. Las de la API de razas no usan internet.

## Datos de demostración

Se cargan solos al arrancar, cada sprint por separado y solo si sus datos no existen:

- **Sprint 1:** 5 usuarios, 5 propietarios y 10 mascotas.
- **Sprint 2:** un segundo veterinario, 12 citas (8 atendidas con consulta, 1 cancelada y 3 programadas, dos de ellas para hoy),
  10 vacunas con refuerzos vencidos, próximos y al día, y 10 productos (2 con stock crítico, 1 vencido y 1 por vencer).
- **Sprint 3:** 16 citas de los últimos meses, para que el tablero muestre tendencias.

Para empezar de cero, detener la aplicación y borrar la carpeta `data/`.

## Documentos SDD

- [Constitución](specs/constitution.md)
- [Especificación v1.0](specs/spec.md)
- [Plan técnico](specs/plan.md)
- [Tareas y matriz de trazabilidad de los tres sprints](specs/tasks.md)
- [Decisiones de arquitectura (ADR-001 a ADR-005)](docs/adr/)
- [Bitácora de uso de IA](docs/bitacora-ia.md)
