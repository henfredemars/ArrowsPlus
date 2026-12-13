# Build environment only. The project directory is mounted at /project.
FROM eclipse-temurin:25-jdk

# World-writable Gradle home so a named volume mounted here is usable by any UID.
RUN mkdir /gradle-home && chmod 777 /gradle-home
ENV GRADLE_USER_HOME=/gradle-home
WORKDIR /project
