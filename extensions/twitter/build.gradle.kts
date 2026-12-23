android {
    defaultConfig {
        minSdk = 26
    }
}

dependencies {
    compileOnly(project(":extensions:shared:library"))
    compileOnly(project(":extensions:twitter:stub"))
    compileOnly(libs.morphe.extensions.library)
    compileOnly(libs.annotation)
    compileOnly(libs.appcompat)
    // The app already ships OkHttp; the extension only needs the interceptor API at compile time.
    compileOnly("com.squareup.okhttp3:okhttp:4.12.0")
}
