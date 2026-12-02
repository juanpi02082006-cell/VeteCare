# VetCare Santander 1.0.0

Plataforma web para una clínica veterinaria con componente de **Sistema de Soporte a Decisiones (SSD)**.
Reúne propietarios, mascotas, citas, consultas, vacunas e inventario, y con esos datos genera indicadores, alertas y reportes.

**En línea:** <https://vetcare-santander.cleverapps.io>

![Página de inicio de VetCare Santander](docs/capturas/landing.jpg)

Proyecto de **Programación en Java (B193)**, Universitaria Tecnológica de Santander, Bucaramanga, 2026.
Equipo: Juan David Jaimes Herrera y Juan Manuel Hernández Arias · Docente: Julián Barney Jaimes Rincón.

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

## Qué hace cada rol

| Rol | Módulos |
|---|---|
| Administrador | Usuarios, tablero SSD con gráficas, reportes en Excel y PDF, propietarios, mascotas y citas |
| Recepcionista | Propietarios, mascotas y citas (día, semana y próximas, sin cruces de horario ni fechas pasadas) |
| Veterinario | Agenda, consultas con productos usados, historial con información de la raza, vacunas con refuerzo automático y buscador de razas |
| Auxiliar de inventario | Productos, entradas y salidas sin stock negativo, y alertas de stock crítico y vencimientos |
| Propietario | Sus mascotas, sus citas y el carnet de vacunación en PDF con código QR |

## APIs y librerías novedosas

| API / librería | Uso en VetCare |
|---|---|
| **TheDogAPI y TheCatAPI** (API REST externa) | Imagen e información de la raza en el historial de la mascota y en el buscador de razas. Se consultan con `RestClient`, con 5 s de espera máxima. |
| **Chart.js** | Gráficas del tablero SSD: citas por mes y por veterinario. |
| **Apache POI** | Reportes en Excel (.xlsx). |
| **OpenPDF** | Reportes en PDF y carnet de vacunación. |
| **ZXing** | Código QR del carnet, que abre una ficha pública sin datos personales. |

**Base:** Java 21, Spring Boot 4, Spring Data JPA, Spring Security con BCrypt, Thymeleaf, Bootstrap 5 y MySQL.

## Estructura de carpetas

Arquitectura MVC **sin capa Service** (condición del curso): los controladores trabajan directamente con los repositorios.

```
Vetecare/
├── pom.xml                         Dependencias y versión (Maven)
├── Dockerfile                      Imagen para desplegar con Docker
├── mvnw, mvnw.cmd                  Maven Wrapper (compila sin instalar Maven)
│
├── src/main/java/com/Vetecare/app/
│   ├── VetecareApplication.java    Punto de entrada de Spring Boot
│   ├── model/                      Entidades JPA y enumeraciones: Usuario, Propietario, Mascota, Cita,
│   │                               Consulta, DetalleConsulta, Vacuna, Producto, MovimientoInventario, Rol...
│   ├── repository/                 Interfaces JpaRepository con consultas derivadas y @Query
│   ├── controller/                 Rutas web: usuarios, propietarios, mascotas, citas, agenda, consultas,
│   │                               vacunas, inventario, tablero SSD, reportes, mi cuenta, ficha pública y razas
│   ├── config/                     Seguridad por roles (SecurityConfig), datos de demostración (DatosIniciales)
│   │                               y cliente de la API de razas (RazaApiClient)
│   └── util/                       Documentos: genera Excel, PDF y QR (solo formato, sin reglas de negocio)
│
├── src/main/resources/
│   ├── application.properties              Configuración (H2 local o MySQL por variables de entorno)
│   ├── application-clevercloud.properties  Perfil de producción en Clever Cloud
│   ├── templates/                  Vistas Thymeleaf: landing, login, inicio, tablero, reportes y una
│   │                               carpeta por módulo (citas/, consultas/, inventario/, mascotas/, mi-cuenta/...)
│   └── static/css/vetcare.css      Estilos (paleta azul oscuro, azul claro y dorado)
│
├── src/test/java/com/Vetecare/app/ 49 pruebas automáticas, una por criterio de aceptación
│
├── specs/                          Documentos del desarrollo dirigido por especificaciones (SDD)
│   ├── constitution.md             Principios del proyecto
│   ├── spec.md                     12 historias de usuario, requisitos EARS y criterios Given/When/Then
│   ├── plan.md                     Plan técnico: arquitectura, modelo de datos y rutas por rol
│   └── tasks.md                    Tareas de los 3 sprints y matriz de trazabilidad
│
└── docs/
    ├── adr/                        Decisiones de arquitectura (ADR-001 a ADR-005)
    ├── entregables/                Plan de trabajo, documentación del proyecto y guion de uso (Word)
    ├── capturas/                   Imágenes del README
    └── bitacora-ia.md              Registro del uso de inteligencia artificial
```

## Ejecutar

- **Spring Tools:** clic derecho en el proyecto → **Run As → Spring Boot App**.
- **Terminal:** `mvnw spring-boot:run` (Windows: `mvnw.cmd spring-boot:run`).
- **Docker:** `docker build -t vetcare .` y `docker run -p 8080:8080 vetcare`.

Abrir <http://localhost:8080>. Sin configuración usa H2 guardado en `./data`; para empezar de cero, borrar esa carpeta.

Para usar MySQL, definir las variables de entorno:

```
DB_URL=jdbc:mysql://HOST:3306/VetCareDB?useSSL=true&serverTimezone=America/Bogota
DB_USERNAME=...
DB_PASSWORD=...
```

La información de razas necesita claves gratuitas de <https://thedogapi.com> y <https://thecatapi.com> en
`DOG_API_KEY` y `CAT_API_KEY`. Sin ellas, la ficha muestra "Información de raza no disponible" y el resto funciona igual.

## Despliegue en Clever Cloud

App Java + Maven en Montreal con base MySQL DEV vinculada y perfil `clevercloud` (ver [ADR-004](docs/adr/ADR-004-despliegue-clever-cloud.md)).
Variables: `CC_JAVA_VERSION=21`, `CC_MAVEN_BUILD_GOAL=clean package -DskipTests`, `CC_JAR_PATH=target/*.jar`,
`SPRING_PROFILES_ACTIVE=clevercloud`, `TZ=America/Bogota`, `DOG_API_KEY` y `CAT_API_KEY`.
Las credenciales de MySQL las inyecta Clever Cloud (`MYSQL_ADDON_*`). Para publicar cambios: commit y `clever deploy`.

## Pruebas

`mvnw test` ejecuta **49 pruebas**, cada una marcada con el criterio de aceptación que comprueba. Las de la API de razas no usan internet.

## Datos de demostración

Se cargan solos al arrancar si no existen: 6 usuarios, 5 propietarios, 10 mascotas, 28 citas (con historial de los últimos meses
para el tablero), consultas, 10 vacunas con refuerzos vencidos, próximos y al día, y 10 productos con alertas de stock y vencimiento.

## Documentación

- [Constitución](specs/constitution.md) · [Especificación](specs/spec.md) · [Plan técnico](specs/plan.md) · [Tareas y trazabilidad](specs/tasks.md)
- [Decisiones de arquitectura](docs/adr/) · [Bitácora de IA](docs/bitacora-ia.md)
- Entregables en Word: [Plan de trabajo](docs/entregables/VetCare_Santander_Plan_de_Trabajo.docx) ·
  [Documentación del proyecto](docs/entregables/VetCare_Santander_Documentacion_del_Proyecto.docx) ·
  [Guion de uso](docs/entregables/VetCare_Santander_Guion_de_uso.docx)
