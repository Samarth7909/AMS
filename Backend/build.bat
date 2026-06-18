@echo off
set "JAVA_HOME=C:\Program Files\Java\jdk-21.0.10"
set "MVN=C:\Program Files\apache\apache-maven-3.9.9\apache-maven\src\bin\mvn.cmd"
echo Using JAVA_HOME=%JAVA_HOME%
"%MVN%" compile -f "%~dp0pom.xml"
