// ============================================================
// Jenkins pipeline - BookStore UI suite (production-style).
// Built by the Multibranch Pipeline job "bookstore-multibranch".
// Explained in Jenkins-Guide.md, Lesson 9D.
//
//   feature branches : Compile + Smoke tests (@smoke)         fast feedback
//   main             : Compile + Full regression              the real gate
//   main, nightly    : Full regression, ~21:00                catches changes outside the code
//   any branch       : Build with Parameters + TAGS           runs exactly that
//
// The GitHub Actions twin is .github/workflows/ci.yml (pull-request checks).
// ============================================================

// Runs a command with the right shell for the agent: sh on Linux/macOS,
// bat on Windows. Lets the same Jenkinsfile run on any agent.
def runCmd(String command) {
    if (isUnix()) {
        sh command
    } else {
        bat command
    }
}

// Runs the test command with the DemoQA login injected as the environment
// variables ConfigReader reads. Values are masked (****) in the log.
def runTests(String command) {
    withCredentials([usernamePassword(credentialsId: 'demoqa-login',
                                      usernameVariable: 'BOOKSTORE_USERNAME',
                                      passwordVariable: 'BOOKSTORE_PASSWORD')]) {
        runCmd(command)
    }
}

// Base URL of each test environment. At work these would be different hosts,
// e.g. https://qa.bookstore.company.com and https://staging.bookstore.company.com.
// DemoQA has one environment, so both point to it - the mechanism is what matters.
def baseUrlFor(String env) {
    switch (env) {
        case 'qa':      return 'https://demoqa.com'
        case 'staging': return 'https://demoqa.com'
        default:        error("Unknown ENV '${env}' - use qa or staging")
    }
}

// Decides WHICH scenarios run - one rule, used by every test stage.
//   TAGS filled in   -> exactly those tags         (on-demand / custom run)
//   main branch      -> everything that's finished (full regression)
//   any other branch -> the smoke set              (fast feedback)
// @wip and @disabled are always excluded.
def suiteTags() {
    String custom = (params.TAGS ?: '').trim()
    if (custom)                    return "(${custom}) and not @wip and not @disabled"
    if (env.BRANCH_NAME == 'main') return 'not @wip and not @disabled'
    return '(@smoke) and not @wip and not @disabled'
}

// Emails the team about a build that needs attention.
// SMTP server, login and recipients come from Manage Jenkins > System (Extended E-mail Notification),
// so no address or password is in this public repo.
def sendBuildEmail(String status) {
    emailext(
        to:      '$DEFAULT_RECIPIENTS',
        subject: "${status}: ${env.JOB_NAME} #${env.BUILD_NUMBER}",
        body:    """${status}: ${env.JOB_NAME} #${env.BUILD_NUMBER}

Branch:    ${env.BRANCH_NAME}
Ran:       ${currentBuild.description ?: '-'}
Duration:  ${currentBuild.durationString.replace(' and counting', '')}
Tests:     \${TEST_COUNTS, var="total"} total, \${TEST_COUNTS, var="fail"} failed

Failed tests:
\${FAILED_TESTS}

Build:            ${env.BUILD_URL}
Console log:      ${env.BUILD_URL}console
Test results:     ${env.BUILD_URL}testReport/
Cucumber report:  ${env.BUILD_URL}cucumber-html-reports/overview-features.html
"""
    )
}


pipeline {

    // Any free executor. In a company: agent { label 'windows && chrome' }.
    agent any

    // JDK and Maven registered under these names in Manage Jenkins > Tools.
    tools {
        jdk   'jdk-21'
        maven 'maven-3.9.9'
    }

    // "Build with Parameters". Automatic builds use the defaults:
    // TAGS empty = the branch's default suite.
    parameters {
        string(name: 'TAGS', defaultValue: '',
               description: 'Leave EMPTY for the default suite (smoke on feature branches, full regression on main). Or enter a Cucumber tag expression to run exactly that, e.g. @books, @negative, "@books and not @negative". @wip and @disabled are always excluded.')
        choice(name: 'BROWSER', choices: ['chrome', 'edge', 'firefox'],
               description: 'Browser to run in. firefox only if it is installed.')
        choice(name: 'ENV', choices: ['qa', 'staging'],
               description: 'Test environment the suite runs against.')
        booleanParam(name: 'CROSS_BROWSER', defaultValue: false,
               description: 'Run the selected suite (smoke / full regression / TAGS) in Chrome AND Edge in parallel, instead of only in BROWSER. Runs automatically every night on main.')
        booleanParam(name: 'SHARDED', defaultValue: false,
                       description: 'Run the full suite split into parallel shards (books / login), one executor each.')
        booleanParam(name: 'HEADLESS', defaultValue: true,
               description: 'Untick to watch the browser.')
    }

    // Read by ConfigReader (BOOKSTORE_*). EXCLUDED_TAGS is reused by every
    // test stage, so unfinished (@wip) and parked (@disabled) scenarios never run.
    environment {
        BOOKSTORE_BROWSER    = "${params.BROWSER}"
        BOOKSTORE_HEADLESS   = "${params.HEADLESS}"
        EXCLUDED_TAGS        = 'not @wip and not @disabled'
        BOOKSTORE_BASEURL    = "${baseUrlFor(params.ENV)}"
        BOOKSTORE_LOGINURL   = "${baseUrlFor(params.ENV)}/login"
        BOOKSTORE_BOOKSURL   = "${baseUrlFor(params.ENV)}/books"
        BOOKSTORE_PROFILEURL = "${baseUrlFor(params.ENV)}/profile"
    }

    options {
        timeout(time: 30, unit: 'MINUTES')                    // stop a hung build
        buildDiscarder(logRotator(numToKeepStr: '20',          // keep 20 builds...
                                  artifactNumToKeepStr: '10')) // ...but reports for 10
        disableConcurrentBuilds(abortPrevious: true)          // new commit cancels the outdated build
        timestamps()                                          // time on every log line
    }

    // Nightly full regression on main only. Commits are detected by branch
    // indexing (webhooks in a company), so there is no pollSCM.
    triggers {
        cron(env.BRANCH_NAME == 'main' ? 'H 21 * * *' : '')
    }

    stages {

        stage('Build info') {
            steps {
                echo "Branch: ${env.BRANCH_NAME} | Build: #${env.BUILD_NUMBER} | Commit: ${env.GIT_COMMIT}"
                echo "Browser: ${params.BROWSER} | Headless: ${params.HEADLESS} | TAGS: '${params.TAGS}'"
                echo "ENV: ${params.ENV} -> ${env.BOOKSTORE_BASEURL}"
                runCmd('java -version')
                runCmd('mvn -v')
            }
        }

        // Compile errors fail HERE, so a red "Test" stage always means tests.
        stage('Compile') {
            steps {
                runCmd('mvn -B -ntp clean test-compile')
            }
        }

        // Feature branches: a few key scenarios, minutes of feedback.
        stage('Smoke tests') {
            when {
                allOf {
                    not { branch 'main' }
                    expression { return (params.TAGS ?: '').trim() == '' }
                    expression { return !params.CROSS_BROWSER }              // NEW: cross-browser replaces me
                    not { triggeredBy 'TimerTrigger' }                       // NEW: nightly uses the matrix
                    expression { return !params.SHARDED }                    // sharded stage added to ensure smoke tests doesn't run twice as sharded can be run on any branch and main
                }
            }
//             environment {
//                 CUCUMBER_FILTER_TAGS = "(@smoke) and ${env.EXCLUDED_TAGS}"
//             }
            steps {
                script { env.CUCUMBER_FILTER_TAGS = suiteTags() }
                script { currentBuild.description = "smoke | ${params.ENV} | ${params.BROWSER}" }
                echo "Running: ${env.CUCUMBER_FILTER_TAGS}"
                //runCmd('mvn -B -ntp test')
                runTests('mvn -B -ntp test -Dmaven.test.failure.ignore=true')
            }
            post {
                always {
                    junit testResults: 'target/surefire-reports/TEST-*.xml', allowEmptyResults: true
                }
            }
        }

        // main (after every merge, and nightly): everything that is finished.
        stage('Full regression') {
            when {
                allOf {
                    branch 'main'
                    expression { return (params.TAGS ?: '').trim() == '' }
                    expression { return !params.CROSS_BROWSER }               // NEW: cross-browser replaces me
                    not { triggeredBy 'TimerTrigger' }                        // NEW: nightly uses the matrix
                    expression { return !params.SHARDED }                     // NEW: the sharded stage replaces me
                }
            }
//             environment {
//                 CUCUMBER_FILTER_TAGS = "${env.EXCLUDED_TAGS}"
//             }
            steps {
                script { env.CUCUMBER_FILTER_TAGS = suiteTags() }
                script { currentBuild.description = "regression | ${params.ENV} | ${params.BROWSER}" }
                echo "Running: ${env.CUCUMBER_FILTER_TAGS}"
                //runCmd('mvn -B -ntp test')
                runTests('mvn -B -ntp test -Dmaven.test.failure.ignore=true')
            }
            post {
                always {
                    junit testResults: 'target/surefire-reports/TEST-*.xml', allowEmptyResults: true
                }
            }
        }

        // Full suite split into slices that run at the same time, one workspace each.
        stage('Regression (sharded)') {
            when {
                allOf {
                    expression { return params.SHARDED }
                    expression { return (params.TAGS ?: '').trim() == '' }   // full suite only
                    expression { return !params.CROSS_BROWSER }              // one fan-out at a time
                    not { triggeredBy 'TimerTrigger' }                       // nightly = cross-browser
                }
            }
            matrix {
                axes {
                    axis {
                        name 'SHARD'
                        values 'books', 'login'
                    }
                }
                agent any
                stages {
                    stage('Run shard') {
                        tools { jdk 'jdk-21'; maven 'maven-3.9.9' }
                        environment {
                            CUCUMBER_FEATURES    = "classpath:features/${SHARD}.feature"
                            CUCUMBER_FILTER_TAGS = "${env.EXCLUDED_TAGS}"
                        }
                        steps {
                            echo "Shard: ${SHARD} -> ${env.CUCUMBER_FEATURES}"
                            runTests('mvn -B -ntp clean test -Dmaven.test.failure.ignore=true')
                        }
                        post {
                            always {
                                junit testResults: 'target/surefire-reports/TEST-*.xml', allowEmptyResults: true
                                stash name: "cucumber-${SHARD}", includes: 'target/cucumber-reports/*.json', allowEmpty: true
                            }
                            cleanup { deleteDir() }
                        }
                    }
                }
            }
        }

        // Any branch, when someone fills in TAGS: run exactly that.
        stage('Custom run') {
            when {
                allOf {
                    expression { return (params.TAGS ?: '').trim() != '' }
                    expression { return !params.CROSS_BROWSER }
                    not { triggeredBy 'TimerTrigger' }
//                  sharded stage only runs with TAGS empty and Custom run only
//                  with TAGS filled in — they can never both run.
                }
            }
//             environment {
//                 CUCUMBER_FILTER_TAGS = "(${params.TAGS}) and ${env.EXCLUDED_TAGS}"
//             }
            steps {
                script { env.CUCUMBER_FILTER_TAGS = suiteTags() }
                script { currentBuild.description = "custom: ${params.TAGS} | ${params.ENV} | ${params.BROWSER}" }
                echo "Running: ${env.CUCUMBER_FILTER_TAGS}"
                //runCmd('mvn -B -ntp test')
                runTests('mvn -B -ntp test -Dmaven.test.failure.ignore=true')
            }
            post {
                always {
                    junit testResults: 'target/surefire-reports/TEST-*.xml', allowEmptyResults: true
                }
            }
        }

            // Same suite in every supported browser, in parallel.
            // Runs nightly on main (full regression x all browsers) or when CROSS_BROWSER is ticked.
            stage('Cross-browser') {
                when {
                    anyOf {
                        expression { params.CROSS_BROWSER }
                        allOf {
                            branch 'main'
                            triggeredBy 'TimerTrigger'          // started by the nightly cron
                        }
                    }
                }
                matrix {
                    axes {
                        axis {
                            name 'BROWSER_AXIS'
                            values 'chrome', 'edge'
                        }
                    }
                    agent any
                    stages {
                        stage('Run') {
                            tools {
                                jdk 'jdk-21';
                                maven 'maven-3.9.9'
                            }
                            environment {
                                BOOKSTORE_BROWSER = "${BROWSER_AXIS}"
                            }
                            steps {
                                script {
                                    env.CUCUMBER_FILTER_TAGS = suiteTags()
                                    currentBuild.description = "cross-browser | ${params.ENV} | chrome+edge"
                                }
                                echo "Cross-browser: ${BROWSER_AXIS} | ${env.CUCUMBER_FILTER_TAGS}"
                                runTests('mvn -B -ntp clean test -Dmaven.test.failure.ignore=true')
                            }
                            post {
                                always{
                                    junit testResults: 'target/surefire-reports/TEST-*.xml', allowEmptyResults: true
                                    stash name: "allure-${BROWSER_AXIS}", includes: 'target/allure-results/**', allowEmpty: true
                                    stash name: "cucumber-${BROWSER_AXIS}", includes: 'target/cucumber-reports/*.json', allowEmpty: true
                                }
                                cleanup { deleteDir() }
                            }
                        }
                    }
                }
            }

        // Re-runs only the scenarios that failed above. Passed-on-rerun = flaky:
        // the build stays UNSTABLE (junit keeps the first failure) so it gets looked at.
        stage('Rerun failed') {
            when {
               expression {
                      fileExists('target/rerun/failed_scenarios.txt') &&
                      readFile('target/rerun/failed_scenarios.txt').trim() != ''
                   }
               }
            steps {
                echo "Re-running: ${readFile('target/rerun/failed_scenarios.txt').trim()}"
                runTests('mvn -B -ntp test -Dmaven.test.failure.ignore=true -Dsuite.file=testng-rerun.xml')
                }
            post {
                 always {
                     junit testResults: 'target/surefire-reports/TEST-*.xml', allowEmptyResults: true
                    }
                 }
            }
    }

    post {
        // Evidence - even (especially) when tests fail.
        always {
            //junit testResults: 'target/surefire-reports/TEST-*.xml', allowEmptyResults: true
            // Sharded builds: bring every shard's cucumber.json back into the main workspace.
            script {
                if (params.SHARDED) {
                    for (s in ['books', 'login']) {                      // same list as the SHARD axis
                        dir("target/cucumber-reports/shards/${s}") {
                            try {
                                unstash "cucumber-${s}"
                            } catch (err) {
                                echo "No Cucumber report from shard ${s}"
                            }
                        }
                    }
                }
                if (params.CROSS_BROWSER || currentBuild.getBuildCauses('hudson.triggers.TimerTrigger$TimerTriggerCause')) {
                    env.MATRIX_RAN = 'true'
                    for (b in ['chrome', 'edge']) {                      // same list as the BROWSER_AXIS values
                        try {
                            unstash "allure-${b}"
                        } catch (err) {
                            echo "No Allure results from ${b}"
                        }
                        dir("target/cucumber-reports/browsers/${b}") {       // NEW: one folder per browser
                            try {
                                unstash "cucumber-${b}"
                            } catch (err) {
                                    echo "No Cucumber report from ${b}"
                            }
                        }
                    }
                }
            }
            cucumber fileIncludePattern: '**/cucumber*.json',
                     jsonReportDirectory: 'target/cucumber-reports',
                     reportTitle: 'BookStore Automation',
                     mergeFeaturesWithRetest: env.MATRIX_RAN != 'true',
                     trendsLimit: 20
            allure includeProperties: false, jdk: '', results: [[path: 'target/allure-results']]
            archiveArtifacts artifacts: 'target/cucumber-reports/**', allowEmptyArchive: true
        }
        success {
            echo 'All selected scenarios passed.'
        }
        failure {
            //echo "Build failed - ${env.BUILD_URL} : read Console Output from the first ERROR, then Cucumber reports."
            echo "FAILURE - the pipeline broke (compile, tools, agent). Read Console Output from the first ERROR: ${env.BUILD_URL}console"
            sendBuildEmail('FAILURE (pipeline broken)')
        }
        unstable {
            echo "UNSTABLE - tests failed, the pipeline itself is fine. Triage: ${env.BUILD_URL}testReport/"
            sendBuildEmail('UNSTABLE (tests failed)')
        }
        // In a team these two would send an email / Teams message.
        fixed {
            echo 'FIXED: green again after a failure.'
            sendBuildEmail('FIXED (back to green)')
        }
        regression {
            echo 'REGRESSION: this branch was green and is now failing.'
        }
        // Last of all: empty the workspace so the next build starts clean.
        cleanup {
            deleteDir()
        }
    }
}