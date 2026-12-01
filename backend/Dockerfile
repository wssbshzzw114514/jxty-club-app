# 后端容器化（上云预留，v1 本地开发不依赖）
# 构建：docker build -t jxty-club-backend ./backend
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -q dependency:go-offline
COPY src ./src
COPY db ./db
RUN mvn -q -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /src/target/*.jar app.jar
# db/ 里的 SQL 需要随镜像带上（sql.init 默认读 file:./db/*.sql）
COPY --from=build /src/db ./db
ENV TZ=Asia/Shanghai
EXPOSE 8888
# 必填：JWT_SECRET（>=32字节）；上云把 DB_URL 指向 MySQL 8
ENTRYPOINT ["java","-jar","/app/app.jar"]
