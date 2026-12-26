plugins {
    id("kotlin-script")
    id("io.papermc.paperweight.userdev")
    id("xyz.jpenilla.run-paper")
    id("net.minecrell.plugin-yml.paper")
    id("com.gradleup.shadow")
}

repositories {
    mavenLocal()
    maven("https://s01.oss.sonatype.org/content/repositories/snapshots/")
    maven("https://dl.cloudsmith.io/public/matyrobbrt/javanbt/maven/")

    maven("https://central.sonatype.com/repository/maven-snapshots/") {
        content { includeGroup("dev.jorel") }
        mavenContent { snapshotsOnly() }
    }
}

dependencies {
    val gameVersion: String by project
    paperweight.paperDevBundle("$gameVersion.build.+")
}

tasks {
    assemble {
        dependsOn(shadowJar)
    }
    runServer {
        runDirectory.set(rootProject.layout.projectDirectory.dir("run"))
    }
    shadowJar {
        dependencies {
            include { it.moduleGroup == "de.miraculixx" || it.moduleGroup == "dev.jorel" }
        }
    }
}
