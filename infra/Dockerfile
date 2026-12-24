# Uma imagem por aplicação: --build-arg JAR=envios/target/envios-0.1.0.jar. O jar é compilado antes, fora da imagem.
FROM eclipse-temurin:21-jre
ARG JAR
COPY --chmod=444 ${JAR} /app/app.jar
USER 10001
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60 -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
