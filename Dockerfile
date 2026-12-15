# Imagen de producción del backend de PULSO
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app

# Primero solo lo necesario para descargar dependencias (se cachea entre despliegues)
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -q -B dependency:go-offline

COPY src src
RUN ./mvnw -q -B package -DskipTests

FROM eclipse-temurin:21-jre
# Las reservas se guardan en hora peninsular: el servidor tiene que trabajar en esa zona.
ENV TZ=Europe/Madrid

RUN useradd --system --uid 10001 pulso
USER pulso
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar

EXPOSE 8090
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70", "-Duser.timezone=Europe/Madrid", "-jar", "app.jar"]
