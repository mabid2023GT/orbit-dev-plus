plugins {
    java
    id("org.springframework.boot") version "3.4.4" apply false
    id("io.spring.dependency-management") version "1.1.7" apply false
}

allprojects {
    group = "com.orbitdev"
    version = "0.0.1-SNAPSHOT"

    repositories {
        mavenCentral()
    }
}
