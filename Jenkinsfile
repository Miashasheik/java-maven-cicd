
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

                    docker pull "$IMAGE"

                    deploy_slot() {
                        NAME="$1"
                        PORT="$2"

                        echo "Deploying $IMAGE to $NAME on port $PORT"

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

                            echo "Waiting for $NAME to become healthy..."
                            sleep 2
                        done

                        if [ "$HEALTHY" -ne 1 ]; then
                            echo "$NAME health check failed"
                            docker logs "$NAME" || true
                            exit 1
                        fi

                        echo "$NAME is healthy"
                    }

                    # Update first instance while second continues serving.
                    deploy_slot task-manager-1 8081

                    # Update second instance while first continues serving.
                    deploy_slot task-manager-2 8082

                    # Validate Nginx configuration.
                    docker pull nginx:alpine

                    docker run --rm \
                        --network host \
                        -v "$WORKSPACE/deploy/nginx.conf:/etc/nginx/conf.d/default.conf:ro" \
                        nginx:alpine nginx -t

                    # Start Nginx for the first deployment,
                    # or reload its configuration if already running.
                    if docker ps --format '{{.Names}}' |
                        grep -Fxq 'task-manager-nginx'; then

                        docker exec task-manager-nginx nginx -t
                        docker exec task-manager-nginx nginx -s reload

                    else
                        docker rm -f task-manager-nginx >/dev/null 2>&1 || true

                        docker run -d \
                            --restart unless-stopped \
                            --name task-manager-nginx \
                            --network host \
                            -v "$WORKSPACE/deploy/nginx.conf:/etc/nginx/conf.d/default.conf:ro" \
                            nginx:alpine
                    fi

                    # Verify the reverse proxy.
                    HEALTHY=0

                    for ATTEMPT in $(seq 1 30); do
                        if curl -fsS http://127.0.0.1/ >/dev/null; then
                            HEALTHY=1
                            break
                        fi

                        echo "Waiting for Nginx..."
                        sleep 2
                    done

                    if [ "$HEALTHY" -ne 1 ]; then
                        echo "Nginx health check failed"
                        docker logs task-manager-nginx || true
                        exit 1
                    fi

                    echo "Nginx is healthy"

                    # Remove the previous single-container deployment.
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
