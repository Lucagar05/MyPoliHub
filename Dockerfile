FROM eclipse-temurin:17-jdk
WORKDIR /app
COPY . .
RUN javac src/*.java -d out
CMD ["java", "-cp", "out", "Main"]
