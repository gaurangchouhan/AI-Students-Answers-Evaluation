FROM ubuntu:22.04

# Install Java + MySQL + tools
RUN apt-get update && apt-get install -y \
    openjdk-11-jdk \
    mysql-server \
    wget \
    && rm -rf /var/lib/apt/lists/*

# Set MySQL root password
RUN service mysql start && \
    mysql -e "ALTER USER 'root'@'localhost' IDENTIFIED WITH mysql_native_password BY 'root'; FLUSH PRIVILEGES;"

# Copy SQL file
COPY init.sql /init.sql

# Initialize database
RUN service mysql start && \
    mysql -u root -proot < /init.sql

# Install Tomcat
RUN wget https://archive.apache.org/dist/tomcat/tomcat-9/v9.0.85/bin/apache-tomcat-9.0.85.tar.gz && \
    tar -xzf apache-tomcat-9.0.85.tar.gz && \
    mv apache-tomcat-9.0.85 /opt/tomcat

# Remove default apps
RUN rm -rf /opt/tomcat/webapps/*

# Copy WAR file
COPY target/AnswerEvaluationSystem-1.0-SNAPSHOT.war /opt/tomcat/webapps/ROOT.war

# Expose port
EXPOSE 8080

# Start MySQL + Tomcat
CMD service mysql start && /opt/tomcat/bin/catalina.sh run