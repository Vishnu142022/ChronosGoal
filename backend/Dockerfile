FROM maven:3.9-eclipse-temurin-17 AS build

WORKDIR /workspace
COPY pom.xml .
RUN mvn -B -f pom.xml -Dmaven.wagon.http.retryHandler.count=10 dependency:go-offline

COPY src ./src
RUN mvn -B -f pom.xml -Dmaven.wagon.http.retryHandler.count=10 clean package -DskipTests

FROM tomcat:10.1-jdk17

COPY --from=build /workspace/target/discipline-os-backend.war \
    /usr/local/tomcat/webapps/discipline-os-backend.war

EXPOSE 8080
