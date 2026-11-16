#!/usr/bin/env bash
die() {
    echo "ERROR: $1" >&2
    exit 1
}

REQUIRED_JAVA_MAJOR=17

PROJECT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$PROJECT_DIR"


# java check
command java -version >/dev/null 2>&1 \
    || die "Java is not installed. Get it from https://www.java.com (version ${REQUIRED_JAVA_MAJOR} or newer)."

JAVA_VERSION_STRING=$(java -version 2>&1 | awk -F '"' '/version/ {print $2}')
JAVA_MAJOR_VERSION=$(echo "$JAVA_VERSION_STRING" | awk -F. '{print $1}')
if [ "$JAVA_MAJOR_VERSION" -lt "$REQUIRED_JAVA_MAJOR" ]; then
    die "Java version $REQUIRED_JAVA_MAJOR or newer is required. Found version $JAVA_VERSION_STRING."
fi


# maven check
if [ ! -f "./mvnw" ]; then
    die "Maven wrapper (./mvnw) not found. Are you in the right directory?"
fi

chmod +x ./mvnw

./mvnw clean package -DskipTests || die "Build failed."


#db check
pg_isready -q || echo "Warning: Local PostgreSQL not detected"

SPRING_PROFILES="default" # Default profile

if [ -f "./seckey.pem" ]; then #open SSH tunnel to EC2 database
    echo "Opening SSH tunnel to EC2 database..."
    ssh -N -o StrictHostKeyChecking=no -i ./seckey.pem -L 5433:localhost:5432 ubuntu@32.185.224.45 & TUNNEL_PID=$!
    trap "echo 'Closing SSH tunnel...'; kill $TUNNEL_PID 2>/dev/null" EXIT
    sleep 2
else # no SSH key found, use H2 database
    echo "Notice: ./seckey.pem not found. Skipping SSH tunnel."
    echo "Using H2 in-memory database fallback."
    SPRING_PROFILES="h2"
fi

#jar check
JAR_FILE=$(ls target/*.jar 2>/dev/null | head -n 1)

echo ""
echo "===================================================="
echo "Application starting!"
echo "URL: http://localhost:8080"
echo "===================================================="
echo ""

# Start the application
java -jar "$JAR_FILE" --spring.profiles.active="$SPRING_PROFILES"