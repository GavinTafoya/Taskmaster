#!/usr/bin/env bash
set -e

# Parse command line arguments
while getopts h:i: flag
do
    case "${flag}" in
        h) HOST=${OPTARG};;
        i) KEY=${OPTARG};;
    esac
done

if [ -z "$HOST" ] || [ -z "$KEY" ]; then
    echo "Usage: ./deploy.sh -h <PUBLIC-IP> -i <PATH-TO-KEY>"
    exit 1
fi

echo "1. Building the code locally..."
./mvnw clean package -DskipTests

echo "2. Copying code to server..."
ssh -i "$KEY" -o StrictHostKeyChecking=no ubuntu@$HOST "rm -f /opt/taskmaster/*.jar"
scp -i "$KEY" -o StrictHostKeyChecking=no -o ServerAliveInterval=15 -o ServerAliveCountMax=3 target/*.jar ubuntu@$HOST:/opt/taskmaster/
scp -i "$KEY" -o StrictHostKeyChecking=no -o ServerAliveInterval=15 -o ServerAliveCountMax=3 -r deploy ubuntu@$HOST:/opt/taskmaster/

echo "3. Restarting service..."
ssh -i "$KEY" -o StrictHostKeyChecking=no -o ServerAliveInterval=15 -o ServerAliveCountMax=3 ubuntu@$HOST << 'EOF'
    echo "Updating Nginx config..."
    sudo cp /opt/taskmaster/deploy/nginx-taskmaster.conf /etc/nginx/sites-available/taskmaster
    sudo nginx -t && sudo systemctl reload nginx
    echo "Updating systemd file..."
    sudo cp /opt/taskmaster/deploy/taskmaster.service /etc/systemd/system/ || true
    sudo systemctl daemon-reload
    sudo systemctl enable taskmaster
    echo "Restarting taskmaster service..."
    sudo systemctl restart taskmaster
EOF

echo "4. Waiting for app to start..."
sleep 15

echo "5. Checking health..."
# Modify this URL if you have a specific /api/health endpoint
STATUS=$(curl -s -o /dev/null -w "%{http_code}" http://$HOST/login)

if [ "$STATUS" = "200" ]; then
    echo "✅ Deploy successful! App is running at http://$HOST/"
else
    echo "❌ Deploy failed. HTTP status: $STATUS"
    exit 1
fi