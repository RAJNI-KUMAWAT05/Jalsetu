FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /workspace
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw dependency:go-offline -B
COPY src src
RUN ./mvnw package -DskipTests -B

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S jalsetu && adduser -S jalsetu -G jalsetu
COPY --from=build /workspace/target/*.jar app.jar
RUN mkdir -p /app/uploads && chown -R jalsetu:jalsetu /app
USER jalsetu
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
