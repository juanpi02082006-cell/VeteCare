# VetCare Santander: imagen para cualquier plataforma con Docker (Render, Railway, un servidor propio...).
# En producción se usa Clever Cloud, que compila con Maven sin Docker (ver docs/adr/ADR-004-despliegue-clever-cloud.md).
#
#   docker build -t vetcare .
#   docker run -p 8080:8080 vetcare                         # con H2 dentro del contenedor
#   docker run -p 8080:8080 -e DB_URL=jdbc:mysql://HOST:3306/VetCareDB -e DB_USERNAME=... -e DB_PASSWORD=... vetcare

# 1) Compilación
FROM maven:3.9.9-eclipse-temurin-21 AS compilacion
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q clean package -DskipTests

# 2) Ejecución: solo el JRE y el JAR
FROM eclipse-temurin:21-jre
WORKDIR /app
ENV TZ=America/Bogota \
    PORT=8080 \
    JAVA_OPTS="-XX:MaxRAMPercentage=75"
RUN useradd --system --uid 1001 vetcare
COPY --from=compilacion /app/target/Vetecare-*.jar app.jar
USER vetcare
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
