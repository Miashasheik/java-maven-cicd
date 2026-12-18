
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
                    CONFIG="$WORKSPACE/deploy/nginx-runtime.conf"

                    docker pull "$IMAGE"

                    # Generate complete host Nginx configuration.
                    write_nginx_config() {
                        PORT1="$1"
                        PORT2="${2:-}"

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

    upstream task_manager {
        least_conn;
NGINX

                            echo "        server 127.0.0.1:${PORT1};"

                            if [ -n "$PORT2" ]; then
                                echo "        server 127.0.0.1:${PORT2};"
                            fi

                            cat <<'NGINX'
    }

    server {
        listen 80 default_server;
        listen [::]:80 default_server;
        server_name _;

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
            }

    server {
        listen 80 default_server;
        listen [::]:80 default_server;
        server_name _;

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
                    }

                    # Install configuration safely and reload Nginx.
                    apply_nginx_config() {
                        sudo -n cp -a /etc/nginx/nginx.conf \
                            /etc/nginx/nginx.conf.backup

                        sudo -n install -m 644 "$CONFIG" \
                            /etc/nginx/nginx.conf

                        if ! sudo -n nginx -t; then
                            sudo -n cp -a /etc/nginx/nginx.conf.backup \
                                /etc/nginx/nginx.conf
                            exit 1
                        fi

                        sudo -n systemctl reload nginx
                    }

                    # Start new version and check application health.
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
                            if curl -fsS "http://127.0.0.1:${PORT}/" \
                                >/dev/null; then
                                HEALTHY=1
                                break
                            fi

                            echo "Waiting for $NAME..."
                            sleep 2
                        done

                        if [ "$HEALTHY" -ne 1 ]; then
                            echo "Health check failed for $NAME"
                            docker logs "$NAME" || true
                            return 1
                        fi

                        echo "$NAME is healthy"
                    }

                    # FIRST DEPLOYMENT / MIGRATION
                    if ! docker inspect task-manager-2 >/dev/null 2>&1; then

                        echo "Starting initial migration to Nginx"

                        # Start first instance while old app remains running.
                        deploy_slot task-manager-1 8081

                        # Route public traffic to first healthy instance.
                        write_nginx_config 8081
                        apply_nginx_config

                        # Start second instance.
                        deploy_slot task-manager-2 8082

                        # Enable load balancing.
                        write_nginx_config 8081 8082
                        apply_nginx_config

                    else

                        echo "Starting rolling update"

                        # Drain instance 1.
                        write_nginx_config 8082
                        apply_nginx_config

                        # Update instance 1.
                        deploy_slot task-manager-1 8081

                        # Bring instance 1 back into traffic.
                        write_nginx_config 8081 8082
                        apply_nginx_config

                        # Drain instance 2.
                        write_nginx_config 8081
                        apply_nginx_config

                        # Update instance 2.
                        deploy_slot task-manager-2 8082

                        # Restore both instances.
                        write_nginx_config 8081 8082
                        apply_nginx_config
                    fi

                    # Verify Nginx and application.
                    curl -fsS http://127.0.0.1/ >/dev/null

                    # Remove previous standalone application.
                    docker rm -f task-manager >/dev/null 2>&1 || true

                    echo "Rolling deployment successful"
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

    
