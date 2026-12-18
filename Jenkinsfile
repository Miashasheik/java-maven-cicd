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
                    echo "Checking Java version"
                    java -version

                    echo "Checking Java compiler"
                    javac -version

                    echo "JAVA_HOME:"
                    echo $JAVA_HOME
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
                    if [ -n "$SONAR_AUTH_TOKEN" ]; then
                    echo "SONAR_AUTH_TOKEN is available"
                 else
                    echo "SONAR_AUTH_TOKEN is EMPTY"
                    fi
            '''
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
                    sh 'echo "$DOCKER_PASS" | docker login -u "$DOCKER_USER" --password-stdin'
                }
            }
        }

        stage('Docker Push') {
            steps {
                sh 'docker push $DOCKER_IMAGE:$BUILD_NUMBER'
            }
        }

        stage('Docker Deploy') {
            steps {
                sh '''
            docker stop task-manager || true
            docker rm task-manager || true

            docker pull $DOCKER_IMAGE:$BUILD_NUMBER

            docker run -d \
                --restart unless-stopped \
                --name task-manager \
                -p 8080:8080 \
                $DOCKER_IMAGE:$BUILD_NUMBER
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
