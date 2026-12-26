# Source this before building:  source env.sh
PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]:-$0}")" && pwd)"
export JAVA_HOME="${PROJECT_ROOT}/tools/jdk-21.0.13.1+2/Contents/Home"
export PATH="${JAVA_HOME}/bin:${PATH}"
export GRADLE_USER_HOME="${PROJECT_ROOT}/.gradle-home"