plugins {
    `kotlin-dsl`
}

gradlePlugin {
    plugins {
        register("kmpErgoLibrary") {
            id = "com.ergonomics.kmp-library"
            implementationClass = "com.ergonomics.convention.KmpErgoLibraryPlugin"
        }
    }
}
