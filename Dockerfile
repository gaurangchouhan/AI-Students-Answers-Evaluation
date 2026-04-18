FROM ubuntu:22.04

# Install Java + MySQL + tools
RUN apt-get update && apt-get install -y \
    openjdk-11-jdk \
    mysql-server \
    wget \
    && rm -rf /var/lib/apt/lists/*

# Set MySQL root password (no interactive prompt)
RUN echo "mysql-server mysql-server/root_password password gc_brother" | debconf-set-selections
RUN echo "mysql-server mysql-server/root_password_again password gc_brother" | debconf-set-selections

# Copy SQL file
COPY init.sql /init.sql

# Install Tomcat
RUN wget https://archive.apache.org/dist/tomcat/tomcat-9/v9.0.85/bin/apache-tomcat-9.0.85.tar.gz && \
    tar -xvf apache-tomcat-9.0.85.tar.gz && \
    mv apache-tomcat-9.0.85 /opt/tomcat

# Remove default apps
RUN rm -rf /opt/tomcat/webapps/*

# Copy WAR
COPY target/AnswerEvaluationSystem-1.0-SNAPSHOT.war /opt/tomcat/webapps/ROOT.war

EXPOSE 8080

# Start script (VERY IMPORTANT)
CMD service mysql start && \
    sleep 10 && \
    mysql -u root -proot < /init.sql && \
    /opt/tomcat/bin/catalina.sh run