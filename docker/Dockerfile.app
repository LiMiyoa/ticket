# 通用应用镜像：jar 已在宿主机用 mvn package 构建好
# 用法见 docker/README.md
FROM eclipse-temurin:17-jre-jammy

LABEL description="campus-ticket-platform service image"

ARG JAR_FILE
ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-Xms256m -Xmx512m -Duser.timezone=Asia/Shanghai"

WORKDIR /app
COPY ${JAR_FILE} /app/app.jar

EXPOSE 8080
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
