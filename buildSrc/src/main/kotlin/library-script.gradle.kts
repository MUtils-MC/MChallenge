plugins {
    id("kotlin-script")
    `maven-publish`
    signing
}

java {
    withSourcesJar()
    withJavadocJar()
}

tasks.register("release") {
    group = "publishing"
    dependsOn("publish")
}

publishing {
    repositories {
        maven {
            name = "ossrh"
            credentials(PasswordCredentials::class)
            setUrl("https://s01.oss.sonatype.org/service/local/staging/deploy/maven2")
        }
    }

    publications.create<MavenPublication>("maven") {
        from(components["java"])
        pom {
            url.set("https://mutils.net")
            developers {
                developer {
                    id.set("miraculixx")
                    name.set("Miraculixx")
                    email.set("miraculixxyt@gmail.com")
                }
            }
            licenses {
                license {
                    name.set("GNU Affero General Public License v3.0")
                    url.set("https://www.gnu.org/licenses/agpl-3.0.en.html")
                }
            }
            scm {
                connection.set("scm:git:git://github.com/MUtils-MC/MChallenge.git")
                url.set("https://github.com/MUtils-MC/MChallenge")
            }
        }
    }
}

signing {
    useGpgCmd()
    sign(publishing.publications)
}
