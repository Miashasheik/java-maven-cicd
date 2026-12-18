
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

stage('Rolling Deploy') {
    steps {
        sh '''
            set -eu

            IMAGE="$DOCKER_IMAGE:$BUILD_NUMBER"
            CONFIG="$WORKSPACE/deploy/nginx.conf"

            docker pull "$IMAGE"

            # Generate Nginx configuration with one or two active backends.
            write_nginx_config() {
                BACKEND1="$1"
                BACKEND2="${2:-}"

                {
                    echo "upstream task_manager {"
                    echo "    least_conn;"
                    echo "    server 127.0.0.1:${BACKEND1};"

                    if [ -n "$BACKEND2" ]; then
                        echo "    server 127.0.0.1:${BACKEND2};"
                    fi

                    echo "}"

                    cat <<'NGINX'

            server {
                listen 80;

                location / {
                    proxy_pass http://task_manager;
                    proxy_next_upstream error timeout invalid_header http_502 http_503 http_504;
                    proxy_next_upstream_tries 2;

                    proxy_set_header Host $host;
                    proxy_set_header X-Real-IP $remote_addr;
                    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
                }
            }
            NGINX
                } > "$CONFIG"
            }

            # Start Nginx or safely reload its configuration.
            apply_nginx_config() {
                if docker ps --format '{{.Names}}' |
                    grep -Fxq 'task-manager-nginx'; then

                    docker exec task-manager-nginx nginx -t
                    docker exec task-manager-nginx nginx -s reload

                else
                    docker run -d \
                        --restart unless-stopped \
                        --name task-manager-nginx \
                        --network host \
                        -v "$CONFIG:/etc/nginx/conf.d/default.conf:ro" \
                        nginx:alpine

                    docker exec task-manager-nginx nginx -t
                fi
            }

            # Deploy one application instance and check its health.
            deploy_slot() {
                NAME="$1"
                PORT="$2"

                echo "Deploying $IMAGE to $NAME"

                docker rm -f "$NAME" >/dev/null 2>&1 || true

                docker run -d \
                    --restart unless-stopped \
                    --name "$NAME" \
                    -p "127.0.0.1:${PORT}:8080" \
                    "$IMAGE"

                HEALTHY=0

                for ATTEMPT in $(seq 1 30); do
                    if curl -fsS "http://127.0.0.1:${PORT}/" >/dev/null; then
                        HEALTHY=1
                        break
                    fi

                    echo "Waiting for $NAME..."
                    sleep 2
                done

                if [ "$HEALTHY" -ne 1 ]; then
                    echo "ERROR: $NAME failed health check"
                    docker logs "$NAME" || true
                    return 1
                fi

                echo "$NAME is healthy"
            }

            # FIRST DEPLOYMENT: preserve the existing application on port 8080.
            if ! docker ps --format '{{.Names}}' |
                grep -Fxq 'task-manager-nginx'; then

                echo "Initial migration to Nginx"

                deploy_slot task-manager-1 8081

                # Switch public traffic to the first healthy instance.
                write_nginx_config 8081
                apply_nginx_config

                # First instance serves traffic while second starts.
                deploy_slot task-manager-2 8082

                write_nginx_config 8081 8082
                apply_nginx_config

            else

                echo "Rolling update of existing application"

                # Remove instance 1 from traffic.
                write_nginx_config 8082
                apply_nginx_config

                # Replace instance 1 while instance 2 serves traffic.
                deploy_slot task-manager-1 8081

                # Return both healthy instances to traffic.
                write_nginx_config 8081 8082
                apply_nginx_config

                # Remove instance 2 from traffic.
                write_nginx_config 8081
                apply_nginx_config

                # Replace instance 2 while instance 1 serves traffic.
                deploy_slot task-manager-2 8082

                # Restore load balancing.
                write_nginx_config 8081 8082
                apply_nginx_config
            fi

            # Verify public-facing reverse proxy.
            curl -fsS http://127.0.0.1/ >/dev/null

            # Remove old single-container deployment only after Nginx works.
            docker rm -f task-manager >/dev/null 2>&1 || true

            echo "Rolling deployment completed successfully"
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

