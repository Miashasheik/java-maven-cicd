
pipeline {
    agent {
        label 'SAMPLE'
    }

    environment {
        JAVA_HOME = '/usr/lib/jvm/java-21-openjdk-21.0.13.1.2-1.2.el9.x86_64'
        PATH = "${JAVA_HOME}/bin:${env.PATH}"
        DOCKER_IMAGE = 'maahirasheik/task-manager'
    }

    tools {
        maven 'Maven-3'
    }

    
    stages {
        stage('Checkout') {
            steps {
                git branch: 'main',
                    url: 'https://github.com/Miashasheik/java-maven-cicd.git'
            }
        }

        stage('Verify Java') {
            steps {
                sh '''
                    java -version
                    javac -version
                    echo "$JAVA_HOME"
                '''
            }
        }

        stage('Test') {
            steps {
                dir('task-manager') {
                    sh 'mvn test'
                }
            }
        }

        stage('SonarQube Analysis') {
            steps {
                dir('task-manager') {
                    withSonarQubeEnv('SonarQube-Server') {
                        sh '''
                            mvn -B org.sonarsource.scanner.maven:sonar-maven-plugin:sonar \
                                -Dsonar.token="${SONAR_AUTH_TOKEN}" \
                                -Dsonar.projectKey=Task-Manager \
                                -Dsonar.projectName="Task Manager"
                        '''
                    }
                }
            }
        }

        stage('Quality Gate') {
            steps {
                timeout(time: 5, unit: 'MINUTES') {
                    waitForQualityGate abortPipeline: true
                }
            }
        }

        stage('Build') {
            steps {
                dir('task-manager') {
                    sh 'mvn -DskipTests package'
                }
            }
        }

        stage('Docker Build') {
            steps {
                dir('task-manager') {
                    sh 'docker build -t $DOCKER_IMAGE:$BUILD_NUMBER .'
                }
            }
        }

        stage('Docker Hub Login') {
            steps {
                withCredentials([
                    usernamePassword(
                        credentialsId: 'dockerhub-credentials',
                        usernameVariable: 'DOCKER_USER',
                        passwordVariable: 'DOCKER_PASS'
                    )
                ]) {
                    sh '''
                        echo "$DOCKER_PASS" |
                        docker login -u "$DOCKER_USER" --password-stdin
                    '''
                }
            }
        }

        stage('Docker Push') {
            steps {
                sh 'docker push $DOCKER_IMAGE:$BUILD_NUMBER'
            }
        }

        stage('Blue-Green Deploy') {
            steps {
                sh '''
            set -eu

            IMAGE="$DOCKER_IMAGE:$BUILD_NUMBER"
            CONFIG="$WORKSPACE/deploy/nginx-runtime.conf"

            echo "Deploying image: $IMAGE"

            docker pull "$IMAGE"

            # Identify the inactive environment.
            if grep -q 'server 127.0.0.1:8083;' /etc/nginx/nginx.conf; then
                TARGET_NAME="task-manager-1"
                TARGET_PORT="8081"
                TARGET_ENV="BLUE"
            else
                TARGET_NAME="task-manager-green"
                TARGET_PORT="8083"
                TARGET_ENV="GREEN"
            fi

            echo "Target environment: $TARGET_ENV"

            # Deploy the new version to the inactive environment.
            docker rm -f "$TARGET_NAME" >/dev/null 2>&1 || true

            docker run -d \
                --restart unless-stopped \
                --name "$TARGET_NAME" \
                -p "127.0.0.1:${TARGET_PORT}:8080" \
                "$IMAGE"

            # Health check the new application.
            HEALTHY=0

            for ATTEMPT in $(seq 1 30); do
                if curl -fsS "http://127.0.0.1:${TARGET_PORT}/" >/dev/null; then
                    HEALTHY=1
                    break
                fi

                echo "Waiting for $TARGET_ENV..."
                sleep 2
            done

            if [ "$HEALTHY" -ne 1 ]; then
                echo "New environment health check failed"
                docker logs "$TARGET_NAME" || true
                docker rm -f "$TARGET_NAME" >/dev/null 2>&1 || true
                exit 1
            fi

            echo "$TARGET_ENV is healthy"

            # Generate the new Nginx configuration.
            {
                cat <<'NGINX'
user nginx;
worker_processes auto;
error_log /var/log/nginx/error.log;
pid /run/nginx.pid;

events {
    worker_connections 1024;
}

http {
    include /etc/nginx/mime.types;
    default_type application/octet-stream;
    sendfile on;
    keepalive_timeout 65;

    log_format upstreamlog '$remote_addr - $request '
                           'status=$status upstream=$upstream_addr '
                           'upstream_status=$upstream_status';

    upstream task_manager {
NGINX

                echo "        server 127.0.0.1:${TARGET_PORT};"

                cat <<'NGINX'
    }

    server {
        listen 80 default_server;
        listen [::]:80 default_server;
        server_name _;

        access_log /var/log/nginx/task-manager-access.log upstreamlog;

        location / {
            proxy_pass http://task_manager;
            proxy_next_upstream error timeout http_502 http_503 http_504;
            proxy_set_header Host $host;
            proxy_set_header X-Real-IP $remote_addr;
            proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        }
    }
}
NGINX
            } > "$CONFIG"

            # Back up the current live Nginx configuration.
            sudo -n cp -a /etc/nginx/nginx.conf \
                /etc/nginx/nginx.conf.backup

            # Apply the new configuration.
            sudo -n install -m 644 "$CONFIG" /etc/nginx/nginx.conf

            # Validate Nginx before switching traffic.
            if ! sudo -n nginx -t; then
                echo "Nginx validation failed. Restoring previous configuration."

                sudo -n cp -a /etc/nginx/nginx.conf.backup \
                    /etc/nginx/nginx.conf

                exit 1
            fi

            # Reload Nginx to switch traffic.
            if ! sudo -n systemctl reload nginx; then
                echo "Nginx reload failed. Rolling back."

                sudo -n cp -a /etc/nginx/nginx.conf.backup \
                    /etc/nginx/nginx.conf

                sudo -n systemctl reload nginx || true

                exit 1
            fi

            echo "Traffic switched to $TARGET_ENV"

            # Verify the application through Nginx.
            HEALTHY=0

            for ATTEMPT in $(seq 1 10); do
                if curl -fsS http://127.0.0.1/ >/dev/null; then
                    HEALTHY=1
                    break
                fi

                echo "Waiting for Nginx traffic..."
                sleep 2
            done

            # Roll back if traffic verification fails.
            if [ "$HEALTHY" -ne 1 ]; then
                echo "Traffic verification failed. Rolling back!"

                sudo -n cp -a /etc/nginx/nginx.conf.backup \
                    /etc/nginx/nginx.conf

                sudo -n nginx -t
                sudo -n systemctl reload nginx

                exit 1
            fi

            echo "Traffic verification successful"

            # Remove redundant second Blue replica after first Green cutover.
            if [ "$TARGET_ENV" = "GREEN" ]; then
                docker rm -f task-manager-2 >/dev/null 2>&1 || true
            fi

            echo "Blue-Green deployment successful"
            echo "Active environment: $TARGET_ENV"
            echo "Active image: $IMAGE"
        '''
            }
        }
    }
    post {
        always {
            junit 'task-manager/target/surefire-reports/*.xml'
        }

        success {
            archiveArtifacts artifacts: 'task-manager/target/*.jar',
                fingerprint: true
        }
    }
}
