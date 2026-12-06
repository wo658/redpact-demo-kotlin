import groovy.json.JsonOutput
import groovy.json.JsonSlurper


plugins {
    kotlin("jvm") version "2.5.0"
    kotlin("plugin.spring") version "2.5.0"
    id("org.springframework.boot") version "4.2.0"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "com.example"
version = "0.0.1"

repositories {
    mavenCentral()
}

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll("-Xjsr305=strict")
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.jetbrains.kotlin:kotlin-reflect")

    implementation("org.apache.kafka:kafka-clients")

    implementation("org.flywaydb:flyway-core")
    runtimeOnly("org.flywaydb:flyway-mysql")

    implementation("io.lettuce:lettuce-core")
    runtimeOnly("com.mysql:mysql-connector-j")
    testImplementation(kotlin("test"))
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform { excludeTags("cloud", "mysql", "redis", "auth", "opensearch", "all-infra") }
}

tasks.register<Test>("cloudSmoke") {
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform { includeTags("cloud") }
    outputs.upToDateWhen { false }
    outputs.doNotCacheIf("Requires a live external response") { true }
}

for (service in listOf("mysql", "redis")) {
    tasks.register<Test>("${service}Smoke") {
        testClassesDirs = sourceSets.test.get().output.classesDirs
        classpath = sourceSets.test.get().runtimeClasspath
        useJUnitPlatform { includeTags(service) }
        outputs.upToDateWhen { false }
        outputs.doNotCacheIf("Requires a live service") { true }
    }
}

for ((taskName, tag) in mapOf("authSmoke" to "auth", "opensearchSmoke" to "opensearch", "allInfraTest" to "all-infra")) {
    tasks.register<Test>(taskName) {
        testClassesDirs = sourceSets.test.get().output.classesDirs
        classpath = sourceSets.test.get().runtimeClasspath
        useJUnitPlatform { includeTags(tag) }
        doNotTrackState("The check exercises a running service")
    }
}

tasks.register("projectProposal") {
    description = "Print a Redpact project proposal for the primary checkout."
    val commonDir = providers.exec {
        commandLine("git", "rev-parse", "--path-format=absolute", "--git-common-dir")
    }.standardOutput.asText
    val redpact = providers.environmentVariable("REDPACT_BIN").orElse("redpact")
    val scan = commonDir.flatMap { path ->
        providers.exec {
            commandLine(redpact.get(), "project", "scan", File(path.trim()).parent)
        }.standardOutput.asText
    }
    val catalog = layout.projectDirectory.file("infra/services.json")
    doLast {
        val json = JsonSlurper()
        val result = json.parseText(scan.get()) as Map<*, *>
        val draft = result["draft"] as Map<*, *>
        val services = (draft["services"] as Map<*, *>) + (json.parse(catalog.asFile) as Map<*, *>)
        val repoRoot = (draft["repos"] as Map<*, *>).values.single()
        val repos = mapOf("redpact-demo-kotlin" to repoRoot)
        println(JsonOutput.prettyPrint(JsonOutput.toJson(draft + mapOf("repos" to repos, "services" to services))))
    }
}

testing.suites.register<JvmTestSuite>("kafkaTest") {
    useJUnitJupiter()
    dependencies {
        implementation(project())

        implementation(platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES))
        implementation("org.apache.kafka:kafka-clients")
        implementation("org.jetbrains.kotlin:kotlin-test-junit5")
    }
    targets.all {
        testTask.configure {
            outputs.upToDateWhen { false }
            outputs.doNotCacheIf("Verifies the broker leased for this run") { true }
        }
    }
}
