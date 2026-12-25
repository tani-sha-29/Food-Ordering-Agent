FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn -q clean package -DskipTests

FROM eclipse-temurin:21-jre
COPY --from=build /app/target/twiggy-genie-0.1.0.jar app.jar
CMD ["java","-Xmx300m","-XX:+UseSerialGC","-jar","app.jar"]