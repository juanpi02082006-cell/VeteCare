# ADR-004: Despliegue en Clever Cloud en lugar de Render

**Estado:** aceptada · **Fecha:** 2026-12-01

## Contexto
El plan de trabajo preveía empaquetar la aplicación en Docker y publicarla en Render. Durante el Sprint 2 se publicó
en Clever Cloud, donde el equipo ya tenía cuenta, créditos y bases MySQL administradas.

## Decisión
- Producción en **Clever Cloud**: app Java + Maven (zona Montreal, instancia nano) en <https://vetcare-santander.cleverapps.io>.
- Base de datos **MySQL DEV** de Clever Cloud vinculada a la app. Spring la lee de las variables `MYSQL_ADDON_*`
  mediante el perfil `clevercloud` (`application-clevercloud.properties`), sin credenciales en el repositorio.
- Variables: `CC_JAVA_VERSION=21`, `CC_MAVEN_BUILD_GOAL=clean package -DskipTests`, `CC_JAR_PATH=target/*.jar`,
  `SPRING_PROFILES_ACTIVE=clevercloud`, `TZ=America/Bogota`.
- `server.forward-headers-strategy=framework` para que las redirecciones conserven `https://`.
- Se mantiene un **`Dockerfile`** multi-etapa en la raíz para cumplir el plan y poder publicar en Render u otra plataforma
  con Docker si hiciera falta.

## Consecuencias
- Publicar cambios: commit y `clever deploy`. Clever Cloud compila con Maven en su propio servidor.
- El plan DEV de MySQL admite pocas conexiones: el pool de Hikari se limita a 3.
- Sin la variable `TZ`, el servidor trabajaría en UTC y las validaciones de fechas de las citas se correrían 5 horas.
