// Jenkins pipeline for teams that run Meteor's checks on their own Jenkins.
// GitHub Actions runs the same stages for the public repository.
//
// Needs an agent with JDK 21, Node 22 and Docker.

pipeline {
    agent any

    options {
        timeout(time: 60, unit: 'MINUTES')
        timestamps()
        disableConcurrentBuilds()
        buildDiscarder(logRotator(numToKeepStr: '20'))
    }

    environment {
        TRIVY_IMAGE = 'aquasec/trivy:0.77.0'
        ZAP_IMAGE = 'zaproxy/zap-stable:2.17.0'
        MODULES = 'meteor-api meteor-runner meteor-gateway meteor-web'
    }

    stages {
        stage('Build and test') {
            steps {
                sh './mvnw -B -ntp verify'
            }
            post {
                always {
                    junit allowEmptyResults: true, testResults: '**/target/surefire-reports/*.xml'
                }
            }
        }

        stage('Mutation tests') {
            steps {
                sh './mvnw -B -ntp -pl meteor-core -am -Pmutation verify'
            }
            post {
                always {
                    archiveArtifacts allowEmptyArchive: true, artifacts: 'meteor-core/target/pit-reports/**'
                }
            }
        }

        stage('Web app') {
            steps {
                dir('meteor-web') {
                    sh 'npm ci --no-audit --no-fund'
                    sh 'npx ng test --watch=false'
                    sh 'npx ng build'
                }
            }
        }

        stage('Images') {
            steps {
                sh '''
                    for module in $MODULES; do
                      docker build -f "$module/Dockerfile" -t "meteor/$module:$BUILD_NUMBER" .
                    done
                '''
            }
        }

        stage('Trivy') {
            steps {
                sh '''
                    docker run --rm -v "$PWD:/src:ro" "$TRIVY_IMAGE" fs --scanners vuln,secret,misconfig \
                      --severity HIGH,CRITICAL --ignore-unfixed --skip-dirs /src/meteor-web/node_modules --skip-files '**/pom.xml' --exit-code 1 /src
                    for module in $MODULES; do
                      docker run --rm -v /var/run/docker.sock:/var/run/docker.sock "$TRIVY_IMAGE" image \
                        --severity CRITICAL --ignore-unfixed --exit-code 1 "meteor/$module:$BUILD_NUMBER"
                    done
                '''
            }
        }

        stage('ZAP api scan') {
            steps {
                sh '''
                    export POSTGRES_PASSWORD="$(openssl rand -hex 16)"
                    docker compose -p "meteor-$BUILD_NUMBER" up -d --build --wait api
                    mkdir -p zap && chmod 777 zap
                    docker run --rm --network "meteor-${BUILD_NUMBER}_default" -v "$PWD/zap:/zap/wrk:rw" "$ZAP_IMAGE" \
                      zap-api-scan.py -t http://api:8080/v3/api-docs -f openapi -r report.html -I
                '''
            }
            post {
                always {
                    archiveArtifacts allowEmptyArchive: true, artifacts: 'zap/**'
                    sh 'docker compose -p "meteor-$BUILD_NUMBER" down -v || true'
                }
            }
        }
    }
}
